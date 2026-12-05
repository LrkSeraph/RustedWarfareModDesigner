package lrk.app.rw.mod.designer.ui.preview

import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.ZipInputStream
import kotlin.io.path.name
import kotlinx.coroutines.Dispatchers
import kotlinx.serialization.json.Json
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import lrk.lib.mod_core.convert.ConversionResult
import lrk.lib.mod_core.convert.UnitsIniToJsonConverter
import lrk.lib.mod_core.model.ProjectPath
import lrk.lib.mod_core.model.UnitAtPath
import lrk.lib.mod_core.model.UnitDocument
import lrk.lib.mod_core.model.UnitSection
import lrk.lib.mod_core.preview.UnitDocumentMerger
import lrk.lib.mod_core.preview.UnitRenderFields
import lrk.lib.mod_core.wire.UnitDecodeResult
import lrk.lib.mod_core.wire.UnitJsonCodec
import org.jetbrains.compose.resources.ExperimentalResourceApi
import rustedwarfaremoddesigner.composeapp.generated.resources.Res

/**
 * Extracts the bundled unit kit once per process.
 *
 * The zip is stored in Compose resources (`files/unit-kit.zip`) and unpacked to
 * a temporary directory because Skia needs random access to individual PNGs.
 */
object UnitKit {
    private val mutex = Mutex()

    @Volatile
    private var extracted: Path? = null

    suspend fun root(): Path {
        extracted?.let { return it }
        return mutex.withLock {
            extracted ?: extract().also { extracted = it }
        }
    }

    @OptIn(ExperimentalResourceApi::class)
    private suspend fun extract(): Path {
        val bytes = Res.readBytes("files/unit-kit.zip")
        val root = Files.createTempDirectory("rwmd-unit-kit-")
        root.toFile().deleteOnExit()
        ZipInputStream(bytes.inputStream()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val name = entry.name.replace('\\', '/')
                if (name.isBlank() || name.startsWith("/") || name.split('/').any { it == ".." }) {
                    zip.closeEntry()
                    continue
                }
                val target = root.resolve(name).normalize()
                if (!target.startsWith(root)) {
                    zip.closeEntry()
                    continue
                }
                if (entry.isDirectory) {
                    Files.createDirectories(target)
                } else {
                    target.parent?.let { Files.createDirectories(it) }
                    Files.copy(zip, target)
                }
                zip.closeEntry()
            }
        }
        return root
    }
}

/**
 * Loads a [UnitVisual] for the editor, including `[core] copyFrom` expansion.
 *
 * Expansion is needed because the kit ships many units as small overrides of a
 * common ini. A failed parent lookup is not fatal: the child still renders if it
 * has its own body image.
 */
object UnitPreviewRepository {
    private val stores = ConcurrentHashMap<Path, UnitAssetStore>()
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private const val MAP_DIR = "maps/big-island"
    private const val MAX_SCENES = 32
    private val scenes = LinkedHashMap<String, UnitVisual>()
    private val scenesLock = Any()

    /**
     * Kit units live under the kit's `units/` directory; their `ROOT:`
     * therefore points there, not at the extraction directory. Edited mods use
     * their project root. Keeping this in one factory prevents the preview from
     * silently falling back to another root later.
     */
    private fun storeFor(root: Path, kit: Path): UnitAssetStore {
        val normalizedKit = kit.toAbsolutePath().normalize()
        val rootBase = if (root == normalizedKit) normalizedKit.resolve("units") else root
        return stores.getOrPut(root) { UnitAssetStore(root, normalizedKit, rootBase) }
    }

    private fun sceneKey(root: Path, path: ProjectPath, fingerprint: String): String =
        root.toString() + "|" + path.value + "|" + fingerprint

    private fun cachedScene(key: String): UnitVisual? = synchronized(scenesLock) {
        scenes[key]
    }

    private fun storeScene(key: String, visual: UnitVisual) = synchronized(scenesLock) {
        scenes[key] = visual
        while (scenes.size > MAX_SCENES) {
            val oldest = scenes.keys.firstOrNull() ?: break
            scenes.remove(oldest)
        }
    }

    suspend fun loadTerrain(projectRoot: Path): TerrainTextures {
        val kit = UnitKit.root()
        val root = projectRoot.toAbsolutePath().normalize()
        val store = storeFor(root, kit)
        return withContext(Dispatchers.IO) {
            TerrainTextures(
                grass = store.loadKitImage("background/longgrass.png"),
                water = store.loadKitImage("background/shallowwater.png"),
            )
        }
    }

    /**
     * Loads the offline map scene from the kit. It is intentionally independent
     * of the edited project: the bundled vanilla map proves what the preview
     * background can look like without shipping a map editor.
     */
    suspend fun loadMap(projectRoot: Path): MapScene? {
        val kit = UnitKit.root()
        val root = projectRoot.toAbsolutePath().normalize()
        val store = storeFor(root, kit)
        return withContext(Dispatchers.IO) {
            runCatching {
                val manifestFile = kit.resolve("$MAP_DIR/map.json")
                if (!Files.isRegularFile(manifestFile)) return@runCatching null
                val manifest = json.decodeFromString<MapManifest>(
                    Files.readString(manifestFile, StandardCharsets.UTF_8),
                )
                val image = store.loadKitImage("$MAP_DIR/terrain.png")
                    ?: return@runCatching null
                val anchors = manifest.anchors.mapNotNull { (rawKind, data) ->
                    val kind = runCatching { MapAnchorKind.valueOf(rawKind.uppercase()) }.getOrNull()
                        ?: return@mapNotNull null
                    kind to MapAnchor(data.x, data.y, data.cameraX, data.cameraY)
                }.toMap()
                if (anchors.isEmpty()) return@runCatching null
                MapScene(
                    mapName = manifest.map.ifBlank { "Big Island (2p)" },
                    source = manifest.source,
                    image = image,
                    tileSize = manifest.tileSize,
                    mapWidth = manifest.mapWidth,
                    mapHeight = manifest.mapHeight,
                    crop = manifest.crop,
                    anchors = anchors,
                )
            }.getOrNull()
        }
    }

    suspend fun loadBuilderTarget(): UnitVisual {
        val kit = UnitKit.root()
        val store = storeFor(kit.toAbsolutePath().normalize(), kit)
        return withContext(Dispatchers.IO) {
            // The vanilla Builder art is not part of the kit; use the smallest
            // hover chassis as the training dummy.
            val relative = "units/scout/scout.ini"
            val file = kit.resolve(relative)
            val text = Files.readString(file, StandardCharsets.UTF_8)
            val document = when (val converted = UnitsIniToJsonConverter.convert(text)) {
                is ConversionResult.Success -> converted.value.document
                is ConversionResult.Failure -> error("cannot parse builder target: ${converted.issues}")
            }
            UnitVisualBuilder(store).build(document, ProjectPath.require(relative))
        }
    }

    suspend fun load(projectRoot: Path, unit: UnitAtPath): UnitVisual {
        val kit = UnitKit.root()
        val root = projectRoot.toAbsolutePath().normalize()
        val store = storeFor(root, kit)
        val fingerprint = UnitRenderFields.fingerprint(unit.document)
        val key = sceneKey(root, unit.path, fingerprint)
        cachedScene(key)?.let { return it }
        return withContext(Dispatchers.IO) {
            val document = mergeCopyFrom(
                document = unit.document,
                unitPath = unit.path,
                projectRoot = root,
                kitRoot = kit,
            )
            val visual = UnitVisualBuilder(store).build(document, unit.path)
            storeScene(key, visual)
            visual
        }
    }

    private fun mergeCopyFrom(
        document: UnitDocument,
        unitPath: ProjectPath,
        projectRoot: Path,
        kitRoot: Path,
        depth: Int = 0,
        visited: MutableSet<String> = mutableSetOf(),
    ): UnitDocument {
        if (depth > 8) return document
        val raw = document.section("core")?.renderString("copyFrom") ?: return document
        val tokens = raw.split(',').map { it.trim() }.filter {
            it.endsWith(".ini", true) || it.endsWith(".template", true)
        }
        if (tokens.isEmpty()) return document
        var merged = document
        tokens.forEach { token ->
            val parent = loadParent(token, unitPath, projectRoot, kitRoot, depth, visited) ?: return@forEach
            merged = UnitDocumentMerger.merge(parent, merged)
        }
        return merged
    }

    private fun loadParent(
        token: String,
        unitPath: ProjectPath,
        projectRoot: Path,
        kitRoot: Path,
        depth: Int,
        visited: MutableSet<String>,
    ): UnitDocument? {
        val key = token.lowercase()
        if (!visited.add(key)) return null
        val unitDir = unitPath.value.substringBeforeLast('/', "")
        var relative = token
        var kitOnly = false
        when {
            token.startsWith("CORE:", true) -> {
                relative = "units/" + token.substring(5).trim()
                kitOnly = true
            }

            token.startsWith("ROOT:", true) -> relative = token.substring(5).trim()
            token.startsWith("SHARED:", true) -> {
                relative = "units/shared/" + token.substring(7).trim()
                kitOnly = true
            }

            else -> relative = if (unitDir.isEmpty()) token else "$unitDir/$token"
        }
        val projectCandidate = if (!kitOnly) {
            listOfNotNull(
                safeChild(projectRoot, relative),
                safeChild(projectRoot, relative.replace(Regex("\\.ini$", RegexOption.IGNORE_CASE), ".json")),
            ).firstOrNull { Files.isRegularFile(it) }
        } else {
            null
        }
        val kitCandidate = listOf(
            safeChild(kitRoot, relative),
            safeChild(kitRoot, "units/$relative"),
        ).firstOrNull { Files.isRegularFile(it) }
        val file = projectCandidate ?: kitCandidate ?: return null
        val loaded = readDocument(file) ?: return null
        return mergeCopyFrom(loaded, unitPath, projectRoot, kitRoot, depth + 1, visited)
    }

    private fun readDocument(file: Path): UnitDocument? {
        return try {
            val text = Files.readString(file, StandardCharsets.UTF_8)
            if (file.name.endsWith(".json", true)) {
                (UnitJsonCodec.decode(text) as? UnitDecodeResult.Success)?.unit?.document
            } else {
                when (val converted = UnitsIniToJsonConverter.convert(text)) {
                    is ConversionResult.Success -> converted.value.document
                    is ConversionResult.Failure -> null
                }
            }
        } catch (e: Exception) {
            null
        }
    }

    private fun safeChild(root: Path, relative: String): Path? {
        val clean = relative.replace('\\', '/').removePrefix("/")
        if (clean.isBlank() || clean.split('/').any { it == ".." }) return null
        val target = root.resolve(clean).normalize()
        return target.takeIf { it.startsWith(root.toAbsolutePath().normalize()) }
    }

}

internal fun UnitSection.renderString(key: String): String? =
    property(key)?.value?.trim()?.takeIf { it.isNotEmpty() }
