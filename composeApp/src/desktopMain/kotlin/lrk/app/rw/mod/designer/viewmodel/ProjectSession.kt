package lrk.app.rw.mod.designer.viewmodel

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import lrk.app.rw.mod.designer.data.ProjectRepository
import lrk.app.rw.mod.designer.data.RecentProjectStore
import lrk.app.rw.mod.designer.model.DocumentKey
import lrk.app.rw.mod.designer.model.DocumentTab
import lrk.app.rw.mod.designer.model.FileNode
import lrk.app.rw.mod.designer.model.ProjectTreeBuilder
import lrk.app.rw.mod.designer.types.ProjectInfo
import lrk.lib.mod_core.convert.ConversionResult
import lrk.lib.mod_core.convert.UnitsIniToJsonConverter
import lrk.lib.mod_core.edit.ProjectCommand
import lrk.lib.mod_core.edit.ProjectEditor
import lrk.lib.mod_core.file.ProjectFileClassifier
import lrk.lib.mod_core.file.ProjectFileKind
import lrk.lib.mod_core.wire.UnitJsonFactory
import lrk.lib.mod_core.model.ModInfo
import lrk.lib.mod_core.model.ModProject
import lrk.lib.mod_core.model.ProjectEntry
import lrk.lib.mod_core.model.ProjectLayout
import lrk.lib.mod_core.model.ProjectPath
import lrk.lib.mod_core.model.UnitDocument
import lrk.lib.mod_core.model.UnitId
import lrk.lib.mod_core.util.FileNameRules
import lrk.lib.mod_core.model.isUnitJsonPath
import lrk.lib.mod_core.util.Uuids
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path

/**
 * Owns the canonical [WorkspaceState] for one project and applies commands.
 *
 * All state changes happen on the main dispatcher through [scope]. Filesystem
 * effects are delegated to [AppServices.repository]; the model is only replaced
 * after a disk operation succeeded (or, for edits, immediately and then saved
 * incrementally).
 */
class ProjectSession(
    private val repository: ProjectRepository,
    private val recentProjects: RecentProjectStore?,
    val root: Path,
    private val scope: CoroutineScope,
) {

    private val _state = MutableStateFlow(WorkspaceState(root = root))
    val state: StateFlow<WorkspaceState> = _state.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 32)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private var saveJob: Job? = null
    private val saveMutex = Mutex()

    val projectTitle: String
        get() = _state.value.project.info.title.takeIf { it.isNotBlank() }
            ?: root.fileName?.toString()
            ?: root.toString()

    val unitCount: Int
        get() = _state.value.project.units.size

    fun load() {
        scope.launch {
            _state.update { it.copy(loading = true, loadError = null) }
            try {
                val loaded = repository.load(root.toString())
                val fatal = loaded.issues.firstOrNull {
                    it.code == lrk.lib.mod_core.model.ProjectIssueCodes.ROOT_MISSING
                }
                if (fatal != null) {
                    _state.update {
                        it.copy(
                            loading = false,
                            loadError = fatal.message,
                            issues = loaded.issues,
                        )
                    }
                    return@launch
                }

                val previous = _state.value
                val open = previous.open.filter { key -> keyExists(loaded.project, key) }
                val active = previous.active?.takeIf { it in open } ?: open.lastOrNull()
                // A refresh has no dirty documents (checked by refresh()), so every
                // open text document is re-read from disk instead of keeping a stale buffer.
                val text = emptyMap<ProjectPath, String>()
                val revisions = previous.revisions.filterKeys { it in open }
                val expanded = previous.expandedPaths + ProjectLayout.UNITS_PATH

                _state.value = WorkspaceState(
                    root = root,
                    project = loaded.project,
                    open = open,
                    active = active,
                    selectedPath = previous.selectedPath?.takeIf { loaded.project.contains(it) },
                    expandedPaths = expanded,
                    textBuffers = text,
                    revisions = revisions,
                    loading = false,
                    issues = loaded.issues,
                )

                recentProjects?.remember(
                    ProjectInfo(
                        name = projectTitle,
                        path = root.toString(),
                        description = loaded.project.info.description,
                    ),
                )
                open.filterIsInstance<DocumentKey.File>()
                    .filter { shouldBufferText(it.path) }
                    .forEach { ensureText(it.path) }
                loaded.issues.take(3).forEach { issue ->
                    showMessage("${issue.code}: ${issue.message}")
                }
            } catch (error: Throwable) {
                _state.update {
                    it.copy(
                        loading = false,
                        loadError = error.message ?: error::class.simpleName ?: "unknown error",
                    )
                }
            }
        }
    }

    fun refresh() {
        if (_state.value.dirtyKeys.isNotEmpty()) {
            showMessage("有未保存的修改，请先保存再刷新")
            return
        }
        load()
    }

    // ---------------------------------------------------------------------
    // Documents
    // ---------------------------------------------------------------------

    fun openDocument(path: ProjectPath) {
        val state = _state.value
        select(path)
        expandParents(path)
        when (ProjectFileClassifier.classify(path)) {
            ProjectFileKind.UNIT_JSON -> {
                val unit = state.project.unitAt(path)
                if (unit != null) {
                    open(DocumentKey.Unit(unit.id))
                } else if (state.project.entry(path) is ProjectEntry.UnloadedUnit) {
                    showMessage("单位文件未加载，已按原始文本打开")
                    open(FileKey(path))
                } else {
                    showMessage("单位文件未在工程中加载：${path.value}")
                }
            }

            ProjectFileKind.MOD_INFO -> open(FileKey(path))
            ProjectFileKind.README,
            ProjectFileKind.TEXT,
            -> open(FileKey(path))

            ProjectFileKind.IMAGE,
            ProjectFileKind.AUDIO,
            ProjectFileKind.BINARY,
            -> open(FileKey(path))
        }
    }

    fun open(key: DocumentKey) {
        val state = _state.value
        if (key !in state.open) {
            _state.update { current -> current.copy(open = current.open + key) }
        }
        setActive(key)
    }

    fun setActive(key: DocumentKey) {
        val state = _state.value
        if (key !in state.open) return
        val selected = when (key) {
            is DocumentKey.Unit -> state.project.unit(key.id)?.path
            is DocumentKey.File -> key.path
        }
        _state.update { it.copy(active = key, selectedPath = selected ?: it.selectedPath) }
        if (key is DocumentKey.File && shouldBufferText(key.path)) {
            ensureText(key.path)
        }
    }

    fun select(path: ProjectPath?) {
        _state.update { it.copy(selectedPath = path) }
    }

    fun close(key: DocumentKey) {
        val state = _state.value
        val index = state.open.indexOf(key)
        if (index < 0) return
        val open = state.open.toMutableList().also { it.removeAt(index) }
        val active = when {
            state.active != key -> state.active
            else -> open.getOrNull(index) ?: open.lastOrNull()
        }
        val textPath = (key as? DocumentKey.File)?.path
        _state.update {
            it.copy(
                open = open,
                active = active,
                textBuffers = if (textPath == null) it.textBuffers else it.textBuffers - textPath,
                revisions = it.revisions - key,
            )
        }
    }

    fun toggleExpanded(path: ProjectPath) {
        _state.update { state ->
            val expanded = if (path in state.expandedPaths) {
                state.expandedPaths - path
            } else {
                state.expandedPaths + path
            }
            state.copy(expandedPaths = expanded)
        }
    }

    fun expand(path: ProjectPath) {
        if (path.isRoot) return
        _state.update { it.copy(expandedPaths = it.expandedPaths + path) }
    }

    private fun expandParents(path: ProjectPath) {
        val parents = generateSequence(path.parent) { it.parent }
            .filterNot { it.isRoot }
            .toList()
        _state.update { it.copy(expandedPaths = it.expandedPaths + parents) }
    }

    private fun shouldBufferText(path: ProjectPath): Boolean {
        if (ProjectFileClassifier.isModInfo(path)) return false
        if (ProjectFileClassifier.isText(path)) return true
        return _state.value.project.entry(path) is ProjectEntry.UnloadedUnit
    }

    private val textLoads = mutableSetOf<ProjectPath>()

    private fun ensureText(path: ProjectPath) {
        if (_state.value.textBuffers.containsKey(path) || path in textLoads) return
        textLoads += path
        scope.launch {
            try {
                val text = repository.readText(root, path)
                _state.update { state ->
                    if (state.open.none { it == FileKey(path) }) {
                        state
                    } else {
                        state.copy(textBuffers = state.textBuffers + (path to text))
                    }
                }
            } catch (error: Throwable) {
                showMessage("无法读取 ${path.value}：${error.message}")
            } finally {
                textLoads -= path
            }
        }
    }

    // ---------------------------------------------------------------------
    // Edits
    // ---------------------------------------------------------------------

    fun editUnit(unitId: UnitId, transform: (UnitDocument) -> UnitDocument) {
        val at = _state.value.project.unit(unitId) ?: return
        val document = transform(at.document)
        if (document == at.document) return
        if (apply(ProjectCommand.ReplaceUnitDocument(unitId, document))) {
            bump(DocumentKey.Unit(unitId))
            scheduleSave()
        }
    }

    fun editModInfo(transform: (ModInfo) -> ModInfo) {
        val state = _state.value
        val info = transform(state.project.info)
        if (info == state.project.info) return
        if (apply(ProjectCommand.ReplaceInfo(info))) {
            bump(modInfoKey(state))
            scheduleSave()
        }
    }

    fun editText(path: ProjectPath, text: String) {
        val current = _state.value.textBuffers[path] ?: return
        if (current == text) return
        _state.update { it.copy(textBuffers = it.textBuffers + (path to text)) }
        bump(FileKey(path))
        scheduleSave()
    }

    private fun apply(command: ProjectCommand): Boolean {
        val result = ProjectEditor.apply(_state.value.project, command)
        result.issue?.let { showMessage("${it.code}: ${it.message}") }
        if (!result.changed) return false
        _state.update { it.copy(project = result.project) }
        return true
    }

    private fun bump(key: DocumentKey) {
        _state.update { state ->
            val revision = state.revisionOf(key)
            state.copy(
                revisions = state.revisions + (key to revision.copy(current = revision.current + 1)),
            )
        }
    }

    private fun markSaved(key: DocumentKey, revision: Long) {
        _state.update { state ->
            val current = state.revisions[key] ?: return@update state
            val saved = maxOf(current.saved, revision)
            state.copy(revisions = state.revisions + (key to current.copy(saved = saved)))
        }
    }

    // ---------------------------------------------------------------------
    // Save
    // ---------------------------------------------------------------------

    fun scheduleSave() {
        if (_state.value.dirtyKeys.isEmpty()) return
        saveJob?.cancel()
        saveJob = scope.launch {
            delay(700)
            performSave(_state.value.dirtyKeys)
        }
    }

    fun saveNow() {
        saveJob?.cancel()
        val dirty = _state.value.dirtyKeys
        if (dirty.isEmpty()) return
        saveJob = scope.launch { performSave(dirty) }
    }

    suspend fun flush() {
        saveJob?.cancel()
        performSave(_state.value.dirtyKeys)
    }

    suspend fun saveKey(key: DocumentKey) {
        if (!_state.value.isDirty(key)) return
        performSave(setOf(key))
    }

    private suspend fun performSave(keys: Set<DocumentKey>) {
        if (keys.isEmpty()) return
        saveMutex.withLock {
            val unitKeys = keys.filterIsInstance<DocumentKey.Unit>().map { it.id }.toSet()
            if (unitKeys.isNotEmpty()) {
                _state.update { state ->
                    val normalized = state.project.copy(
                        entries = state.project.entries.mapValues { (_, entry) ->
                            if (entry is ProjectEntry.Unit && entry.id in unitKeys) {
                                entry.copy(document = entry.document.withoutBlankProperties())
                            } else {
                                entry
                            }
                        },
                    )
                    if (normalized == state.project) state else state.copy(project = normalized)
                }
            }
            val snapshot = _state.value
            val dirty = keys.filter { snapshot.isDirty(it) }
            if (dirty.isEmpty()) return
            _state.update { it.copy(save = SaveState.Saving) }
            var failure: String? = null
            for (key in dirty) {
                val revision = snapshot.revisionOf(key).current
                try {
                    when (key) {
                        is DocumentKey.Unit -> {
                            val unit = snapshot.project.unit(key.id)
                            if (unit != null) {
                                repository.writeUnit(root, unit.path, unit.unit)
                            }
                        }

                        is DocumentKey.File -> {
                            val path = key.path
                            when {
                                ProjectFileClassifier.isModInfo(path) -> {
                                    repository.writeModInfo(root, snapshot.project.info)
                                }

                                ProjectFileClassifier.isText(path) -> {
                                    val text = snapshot.textBuffers[path]
                                    if (text != null) repository.writeText(root, path, text)
                                }
                            }
                        }
                    }
                    markSaved(key, revision)
                } catch (error: Throwable) {
                    failure = error.message ?: error::class.simpleName ?: "save failed"
                    break
                }
            }
            val failed = failure
            if (failed == null) {
                _state.update { it.copy(save = SaveState.Saved(System.currentTimeMillis())) }
            } else {
                _state.update { it.copy(save = SaveState.Failed(failed)) }
                showMessage("保存失败：$failed")
            }
        }
    }

    // ---------------------------------------------------------------------
    // File operations
    // ---------------------------------------------------------------------

    fun addUnit(parentDirectory: ProjectPath, name: String) {
        val state = _state.value
        val rawName = if (name.endsWith(".json", ignoreCase = true)) name.dropLast(5) else name
        val clean = sanitizeName(rawName) ?: run {
            showMessage("单位名称不合法")
            return
        }
        val path = uniqueUnitPath(state.project, parentDirectory, clean)
        val unit = UnitJsonFactory.minimal(
            name = clean,
            mass = "0",
            radius = "8",
            price = "100",
            maxHp = "100",
            uuid = Uuids.random(),
        )
        if (!apply(ProjectCommand.AddUnit(path, unit.id, unit.document))) return
        bump(DocumentKey.Unit(unit.id))
        expand(parentDirectory)
        saveNow()
        open(DocumentKey.Unit(unit.id))
    }

    fun createFolder(parentDirectory: ProjectPath, name: String) {
        val clean = sanitizeName(name) ?: run {
            showMessage("文件夹名称不合法")
            return
        }
        val path = parentDirectory.child(clean) ?: run {
            showMessage("文件夹路径不合法")
            return
        }
        if (_state.value.project.contains(path)) {
            showMessage("路径已存在：${path.value}")
            return
        }
        scope.launch {
            try {
                repository.createDirectory(root, path)
                apply(ProjectCommand.AddEmptyDirectory(path))
                expand(parentDirectory)
                select(path)
            } catch (error: Throwable) {
                showMessage("新建文件夹失败：${error.message}")
            }
        }
    }

    fun renamePath(path: ProjectPath, newName: String, isDirectory: Boolean) {
        if (!isDirectory && path.isUnitJsonPath() && !newName.endsWith(".json", ignoreCase = true)) {
            return doRename(path, "$newName.json")
        }
        doRename(path, newName)
    }

    private fun doRename(path: ProjectPath, rawName: String) {
        val clean = sanitizeName(rawName) ?: run {
            showMessage("名称不合法")
            return
        }
        val parent = path.parent ?: ProjectPath.ROOT
        val target = parent.child(clean) ?: run {
            showMessage("目标路径不合法")
            return
        }
        if (target == path) return

        val edit = ProjectEditor.apply(_state.value.project, ProjectCommand.RenamePath(path, target))
        edit.issue?.let {
            showMessage("${it.code}: ${it.message}")
            return
        }
        if (!edit.changed) return

        scope.launch {
            try {
                repository.move(root, path, target)
            } catch (error: Throwable) {
                showMessage("重命名失败：${error.message}")
                return@launch
            }
            migratePaths(path, target, edit.project)
        }
    }

    private fun migratePaths(from: ProjectPath, to: ProjectPath, project: ModProject) {
        fun map(path: ProjectPath): ProjectPath {
            return when {
                path == from -> to
                path.startsWith(from) -> ProjectPath.parse(to.value + path.value.removePrefix(from.value)) ?: path
                else -> path
            }
        }

        _state.update { state ->
            state.copy(
                project = project,
                open = state.open.map { key ->
                    if (key is DocumentKey.File) FileKey(map(key.path)) else key
                },
                active = state.active?.let { key ->
                    if (key is DocumentKey.File) FileKey(map(key.path)) else key
                },
                selectedPath = state.selectedPath?.let(::map),
                expandedPaths = state.expandedPaths.map { map(it) }.toSet(),
                textBuffers = state.textBuffers.mapKeys { (path, _) -> map(path) },
                revisions = state.revisions.mapKeys { (key, _) ->
                    if (key is DocumentKey.File) FileKey(map(key.path)) else key
                },
            )
        }
    }

    fun deletePath(path: ProjectPath) {
        scope.launch {
            try {
                repository.backup(root, path)
            } catch (error: Throwable) {
                showMessage("删除失败：${error.message}")
                return@launch
            }

            val state = _state.value
            val removedUnits = state.project.units
                .filter { it.path.startsWith(path) }
                .map { it.id }
                .toSet()
            val edit = ProjectEditor.apply(state.project, ProjectCommand.RemovePath(path))
            if (!edit.changed) return@launch

            val removedRevisions = state.revisions.keys.filter { key ->
                when (key) {
                    is DocumentKey.Unit -> key.id in removedUnits
                    is DocumentKey.File -> key.path.startsWith(path)
                }
            }.toSet()
            val open = state.open.filterNot { key ->
                when (key) {
                    is DocumentKey.Unit -> key.id in removedUnits
                    is DocumentKey.File -> key.path.startsWith(path)
                }
            }
            val active = state.active?.takeIf { it in open } ?: open.lastOrNull()
            _state.update {
                it.copy(
                    project = edit.project,
                    open = open,
                    active = active,
                    selectedPath = it.selectedPath?.takeIf { selected -> !selected.startsWith(path) },
                    expandedPaths = it.expandedPaths.filterNot { expanded -> expanded.startsWith(path) }.toSet(),
                    textBuffers = it.textBuffers.filterKeys { textPath -> !textPath.startsWith(path) },
                    revisions = it.revisions - removedRevisions,
                )
            }
            showMessage("已移动到 .removed 备份")
        }
    }

    // ---------------------------------------------------------------------
    // Resource drops
    // ---------------------------------------------------------------------

    /**
     * Copies dropped images/audio into the project's flat `images/` or `audio/`
     * directory and updates the in-memory index immediately.
     *
     * This is the editor-wide drop behaviour; the file tree uses
     * [importDroppedFiles] instead so it can honour a hovered directory and
     * convert legacy `.ini` units.
     *
     * The caller runs this from a coroutine and maps [ResourceImportResult] to
     * localized Snackbar messages; this layer never invents user-facing prose.
     */
    suspend fun importResources(sources: List<Path>): ResourceImportResult {
        val added = mutableListOf<ProjectPath>()
        val rejected = mutableListOf<RejectedResource>()

        sources.forEach { source ->
            val rawName = source.fileName?.toString().orEmpty()
            if (!Files.isRegularFile(source) || rawName.isBlank()) {
                rejected += RejectedResource(rawName, ResourceRejectReason.UNSUPPORTED)
                return@forEach
            }
            val safeName = sanitizeName(rawName)
            if (safeName == null) {
                rejected += RejectedResource(rawName, ResourceRejectReason.INVALID_NAME)
                return@forEach
            }
            val kind = runCatching {
                ProjectFileClassifier.classify(ProjectPath.require(safeName))
            }.getOrNull()
            if (kind != ProjectFileKind.IMAGE && kind != ProjectFileKind.AUDIO) {
                rejected += RejectedResource(rawName, ResourceRejectReason.UNSUPPORTED)
                return@forEach
            }

            val directory = if (kind == ProjectFileKind.IMAGE) {
                ProjectLayout.IMAGES_DIR
            } else {
                ProjectLayout.AUDIO_DIR
            }
            copyAsset(
                source = source,
                rawName = rawName,
                safeName = safeName,
                directory = ProjectPath.require(directory),
                rejected = rejected,
            )?.let { added += it }
        }

        return ResourceImportResult(added = added, rejected = rejected)
    }

    /**
     * Imports files dropped onto the file tree.
     *
     * [targetDirectory] is the hovered directory (`null` means empty tree space,
     * which auto-routes units/images/audio into their standard directories).
     * Legacy `.ini` units are converted to the JSON IR before a new
     * `ProjectEntry.Unit` is written, indexed and selected. Images and audio are
     * copied unchanged into the resolved directory.
     */
    suspend fun importDroppedFiles(
        sources: List<Path>,
        targetDirectory: ProjectPath? = null,
    ): ResourceImportResult {
        val added = mutableListOf<ProjectPath>()
        val converted = mutableListOf<ProjectPath>()
        val rejected = mutableListOf<RejectedResource>()

        sources.forEach { source ->
            val rawName = source.fileName?.toString().orEmpty()
            if (!Files.isRegularFile(source) || rawName.isBlank()) {
                rejected += RejectedResource(rawName, ResourceRejectReason.UNSUPPORTED)
                return@forEach
            }
            val kind = FileDropPolicy.kindOf(source) ?: run {
                rejected += RejectedResource(rawName, ResourceRejectReason.UNSUPPORTED)
                return@forEach
            }
            val safeName = sanitizeName(rawName)
            if (safeName == null) {
                rejected += RejectedResource(rawName, ResourceRejectReason.INVALID_NAME)
                return@forEach
            }
            val directory = FileDropPolicy.destinationFor(kind, targetDirectory)
            if (directory == null) {
                rejected += RejectedResource(rawName, ResourceRejectReason.WRONG_DIRECTORY)
                return@forEach
            }

            when (kind) {
                DroppedFileKind.UNIT_INI -> importUnitIni(
                    source = source,
                    rawName = rawName,
                    safeName = safeName,
                    directory = directory,
                    rejected = rejected,
                )?.let { converted += it }

                DroppedFileKind.IMAGE,
                DroppedFileKind.AUDIO,
                -> copyAsset(
                    source = source,
                    rawName = rawName,
                    safeName = safeName,
                    directory = directory,
                    rejected = rejected,
                )?.let { added += it }
            }
        }

        return ResourceImportResult(
            added = added,
            converted = converted,
            rejected = rejected,
        )
    }

    private suspend fun copyAsset(
        source: Path,
        rawName: String,
        safeName: String,
        directory: ProjectPath,
        rejected: MutableList<RejectedResource>,
    ): ProjectPath? {
        val target = uniqueResourcePath(_state.value.project, directory.value, safeName)
        try {
            repository.copyFile(source, root, target)
        } catch (error: Throwable) {
            rejected += RejectedResource(
                rawName,
                ResourceRejectReason.COPY_FAILED,
                error.message,
            )
            return null
        }

        _state.update { state ->
            state.copy(
                project = state.project.withEntry(target, ProjectEntry.File),
                selectedPath = target,
                expandedPaths = state.expandedPaths + directory,
            )
        }
        return target
    }

    private suspend fun importUnitIni(
        source: Path,
        rawName: String,
        safeName: String,
        directory: ProjectPath,
        rejected: MutableList<RejectedResource>,
    ): ProjectPath? {
        val text = try {
            Files.readString(source, StandardCharsets.UTF_8)
        } catch (error: Throwable) {
            rejected += RejectedResource(
                rawName,
                ResourceRejectReason.CONVERSION_FAILED,
                error.message ?: "cannot read file",
            )
            return null
        }

        val decoded = when (val conversion = UnitsIniToJsonConverter.convert(text)) {
            is ConversionResult.Failure -> {
                val detail = conversion.issues.joinToString("; ") { issue ->
                    val line = issue.line?.let { " (line $it)" }.orEmpty()
                    "${issue.code}: ${issue.message}$line"
                }
                rejected += RejectedResource(
                    rawName,
                    ResourceRejectReason.CONVERSION_FAILED,
                    detail,
                )
                return null
            }

            is ConversionResult.Success -> conversion.value
        }

        val stem = safeName.substringBeforeLast('.', safeName).ifBlank { "unit" }
        val target = uniqueUnitPath(_state.value.project, directory, stem)
        val unitId = if (_state.value.project.unitById.containsKey(decoded.id)) {
            UnitId(Uuids.random())
        } else {
            decoded.id
        }
        val unit = ProjectEntry.Unit(unitId, decoded.document)
        try {
            repository.writeUnit(root, target, unit)
        } catch (error: Throwable) {
            rejected += RejectedResource(
                rawName,
                ResourceRejectReason.COPY_FAILED,
                error.message,
            )
            return null
        }

        if (!apply(ProjectCommand.AddUnit(target, unitId, decoded.document))) return null
        expand(directory)
        select(target)
        return target
    }

    private fun uniqueResourcePath(
        project: ModProject,
        directory: String,
        name: String,
    ): ProjectPath {
        val dot = name.lastIndexOf('.')
        val stem = if (dot > 0) name.substring(0, dot) else name
        val extension = if (dot > 0) name.substring(dot) else ""
        var index = 1
        while (true) {
            val candidateName = if (index == 1) name else "$stem-$index$extension"
            val candidate = ProjectPath.require("$directory/$candidateName")
            val exists = project.entries.keys.any { it.value.equals(candidate.value, ignoreCase = true) } ||
                project.emptyDirectories.any { it.value.equals(candidate.value, ignoreCase = true) }
            if (!exists) return candidate
            index++
        }
    }

    // ---------------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------------

    fun showMessage(message: String) {
        _messages.tryEmit(message)
    }

    private fun keyExists(project: ModProject, key: DocumentKey): Boolean {
        return when (key) {
            is DocumentKey.Unit -> project.unitById.containsKey(key.id)
            is DocumentKey.File -> project.entries.containsKey(key.path)
        }
    }

    private fun modInfoKey(state: WorkspaceState): DocumentKey {
        val path = state.project.entries.keys.firstOrNull { ProjectFileClassifier.isModInfo(it) }
            ?: ProjectLayout.MOD_INFO_PATH
        return FileKey(path)
    }

    private fun sanitizeName(raw: String): String? {
        val value = raw.trim()
        if (!FileNameRules.isPortableSegment(value)) return null
        // Project-internal convention: hidden files are not indexed, so do not
        // let the editor create one either.
        if (value.startsWith(".")) return null
        if (value.endsWith(".removed", ignoreCase = true)) return null
        return value
    }

    private fun uniqueUnitPath(project: ModProject, parent: ProjectPath, stem: String): ProjectPath {
        var candidate = parent.child("$stem.json") ?: parent.child("unit.json")!!
        var index = 2
        while (project.contains(candidate) || project.entries.keys.any {
                it.value.equals(candidate.value, ignoreCase = true)
            }
        ) {
            candidate = parent.child("$stem-$index.json") ?: candidate
            index++
        }
        return candidate
    }
}

private fun FileKey(path: ProjectPath): DocumentKey = DocumentKey.File(path)

/** Derived tab list; never stored separately from [WorkspaceState]. */
fun WorkspaceState.tabs(): List<DocumentTab> {
    return open.map { key ->
        DocumentTab(
            key = key,
            title = documentTitle(key),
            kind = documentKind(key),
            dirty = isDirty(key),
        )
    }
}

fun WorkspaceState.activeTab(): DocumentTab? = tabs().firstOrNull { it.key == active }

fun WorkspaceState.tree(): List<FileNode> = ProjectTreeBuilder.build(project)

private fun WorkspaceState.documentTitle(key: DocumentKey): String {
    return when (key) {
        is DocumentKey.Unit -> project.unit(key.id)?.displayName ?: key.id.value
        is DocumentKey.File -> key.path.name
    }
}

private fun WorkspaceState.documentKind(key: DocumentKey): ProjectFileKind {
    return when (key) {
        is DocumentKey.Unit -> ProjectFileKind.UNIT_JSON
        is DocumentKey.File -> ProjectFileClassifier.classify(key.path)
    }
}

fun WorkspaceState.unitFor(key: DocumentKey.Unit): ProjectEntry.Unit? {
    return project.unit(key.id)?.unit
}

fun WorkspaceState.unitPath(key: DocumentKey.Unit): ProjectPath? = project.unitById[key.id]?.path
