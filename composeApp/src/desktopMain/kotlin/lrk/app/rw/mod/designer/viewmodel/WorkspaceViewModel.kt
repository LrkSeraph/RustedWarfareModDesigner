package lrk.app.rw.mod.designer.viewmodel

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import lrk.app.rw.mod.designer.data.normalizePathInput
import lrk.app.rw.mod.designer.di.AppServices
import lrk.app.rw.mod.designer.model.DocumentTab
import lrk.app.rw.mod.designer.types.ProjectInfo
import lrk.lib.mod_core.importer.ImportIssueSeverity
import lrk.lib.mod_core.model.ProjectPath
import lrk.lib.mod_core.util.FileNameRules
import java.nio.file.Path

/**
 * Lifecycle adapter around [ProjectSession].
 *
 * The session owns the canonical state and all commands. This ViewModel only adds
 * the Snackbar host, dirty-tab close confirmation and the process-close flush hook.
 */
sealed interface ImportOutcome {
    data class Success(
        val targetPath: String,
        val projectTitle: String,
        val warnings: List<String>,
    ) : ImportOutcome

    data class Failure(
        val message: String,
        val issues: List<String> = emptyList(),
    ) : ImportOutcome
}

class WorkspaceViewModel(
    private val services: AppServices,
    projectPath: String,
) : ViewModel() {
    val projectPath: String = projectPath.normalizePathInput()

    private val path: Path = Path.of(projectPath.normalizePathInput())
    val session = ProjectSession(services.repository, services.recentProjects, path, viewModelScope)
    val state: StateFlow<WorkspaceState> = session.state
    val snackbarHostState = SnackbarHostState()

    var closeTabRequest by mutableStateOf<DocumentTab?>(null)
        private set

    val projectTitle: String
        get() = session.projectTitle

    val unitCount: Int
        get() = session.unitCount

    init {
        WorkspaceSessionRegistry.attach(this)
        viewModelScope.launch {
            session.messages.collect { message ->
                snackbarHostState.showSnackbar(message)
            }
        }
        session.load()
    }

    fun requestCloseTab(tab: DocumentTab) {
        if (tab.dirty) {
            closeTabRequest = tab
        } else {
            session.close(tab.key)
        }
    }

    fun confirmCloseDirtyTab(save: Boolean) {
        val tab = closeTabRequest ?: return
        closeTabRequest = null
        viewModelScope.launch {
            if (save) {
                session.saveKey(tab.key)
                if (session.state.value.isDirty(tab.key)) return@launch
            }
            session.close(tab.key)
        }
    }

    fun cancelCloseDirtyTab() {
        closeTabRequest = null
    }

    suspend fun flushSave() {
        session.flush()
    }

    suspend fun importResources(sources: List<Path>): ResourceImportResult {
        return session.importResources(sources)
    }

    suspend fun importDroppedFiles(
        sources: List<Path>,
        targetDirectory: ProjectPath?,
    ): ResourceImportResult {
        return session.importDroppedFiles(sources, targetDirectory)
    }

    fun suggestedImportTargetParent(): String {
        return path.parent?.toString() ?: path.toString()
    }

    fun suggestedExportPath(): String {
        val title = projectTitle.ifBlank { "mod" }
        val safe = FileNameRules.sanitizeSegment(title, "mod")
        return path.resolve("$safe.rwmod").toString()
    }

    suspend fun importRwmod(source: Path, targetParent: Path, targetName: String): ImportOutcome {
        return try {
            val safeName = targetName.trim().ifBlank {
                source.fileName.toString().substringBeforeLast('.').ifBlank { "imported-mod" }
            }
            val target = targetParent.resolve(safeName)
            val result = services.repository.importRwmod(source, target)
            if (!result.success) {
                ImportOutcome.Failure(
                    message = result.errors.firstOrNull()?.message ?: "导入失败",
                    issues = result.issues.map { "${it.severity.name.lowercase()}: ${it.code} ${it.message}" },
                )
            } else {
                val loaded = services.repository.load(target.toString())
                val title = loaded.project.info.title.takeIf { it.isNotBlank() }
                    ?: target.fileName.toString()
                services.recentProjects.remember(
                    ProjectInfo(
                        name = title,
                        path = target.toString(),
                        description = loaded.project.info.description,
                    ),
                )
                ImportOutcome.Success(
                    targetPath = target.toString(),
                    projectTitle = title,
                    warnings = result.issues
                        .filter { it.severity == ImportIssueSeverity.WARNING }
                        .map { "${it.code}: ${it.message}" },
                )
            }
        } catch (error: Throwable) {
            ImportOutcome.Failure(error.message ?: "导入失败")
        }
    }

    suspend fun exportRwmod(target: Path): Result<Unit> {
        val current = state.value.project
        return try {
            services.repository.exportRwmod(current, path, target)
            Result.success(Unit)
        } catch (error: Throwable) {
            Result.failure(error)
        }
    }

    override fun onCleared() {
        WorkspaceSessionRegistry.detach(this)
        super.onCleared()
    }
}
