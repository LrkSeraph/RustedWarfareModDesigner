package lrk.app.rw.mod.designer.ui.preview

import androidx.compose.ui.graphics.toComposeImageBitmap
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.ConcurrentHashMap
import kotlin.io.path.isDirectory
import kotlin.io.path.isRegularFile
import kotlin.io.path.name
import lrk.lib.mod_core.model.ProjectPath
import lrk.lib.mod_core.resource.ResourceNamespace
import lrk.lib.mod_core.resource.ResourceReferenceParser
import org.jetbrains.skia.Image as SkiaImage

/**
 * Resolves ini image tokens to actual PNG files.
 *
 * The lookup deliberately mirrors the engine instead of searching for a
 * convenient file:
 *  - a plain token is resolved only against the directory of the referencing
 *    unit ini;
 *  - `ROOT:` only against the mod root ([rootBase]);
 *  - `SHARED:` / `CORE:` only against the read-only unit kit.
 *
 * In particular there is no fallback to the project root, to `images/<name>`,
 * or to the kit for mod-relative references. Those fallbacks made previews
 * succeed for references the game cannot load.
 *
 * [rootBase] exists for previewing kit units, whose `ROOT:` is the kit's
 * `units/` directory rather than the extraction root.
 */
class UnitAssetStore(
    private val projectRoot: Path,
    private val kitRoot: Path,
    private val rootBase: Path = projectRoot,
) : VisualAssetReader {
    private val cache = ConcurrentHashMap<String, VisualTexture>()
    private val failed = ConcurrentHashMap.newKeySet<String>()

    override fun loadImage(raw: String, unitPath: ProjectPath): VisualTexture? {
        val resolved = resolveToken(raw, unitPath) ?: return null
        return load(resolved)
    }

    override fun loadKitImage(path: String): VisualTexture? {
        val file = resolveUnder(kitRoot, path) ?: return null
        return load(file)
    }

    fun loadProjectImage(path: String): VisualTexture? {
        val file = resolveUnder(projectRoot, path) ?: return null
        return load(file)
    }

    private fun resolveToken(rawValue: String, unitPath: ProjectPath): Path? {
        val reference = ResourceReferenceParser.parse(rawValue) ?: return null
        val relative = reference.path
        return when (reference.namespace) {
            ResourceNamespace.RELATIVE -> {
                val unitDir = unitPath.value.substringBeforeLast('/', "")
                val path = if (unitDir.isEmpty()) relative else "$unitDir/$relative"
                resolveUnder(projectRoot, path)
            }

            ResourceNamespace.ROOT -> resolveUnder(rootBase, relative)
            ResourceNamespace.SHARED -> resolveUnder(kitRoot, "units/shared/$relative")
            ResourceNamespace.CORE -> resolveUnder(kitRoot, "units/$relative")
        }
    }

    private fun load(file: Path): VisualTexture? {
        val key = file.toAbsolutePath().normalize().toString()
        cache[key]?.let { return it }
        if (key in failed) return null
        return try {
            val bytes = Files.readAllBytes(file)
            val bitmap = SkiaImage.makeFromEncoded(bytes).toComposeImageBitmap()
            VisualTexture(key, bitmap).also { cache[key] = it }
        } catch (e: Exception) {
            failed += key
            null
        }
    }

    private fun resolveUnder(root: Path, relative: String): Path? {
        val clean = relative.replace('\\', '/').trim().removePrefix("/")
        if (clean.isEmpty()) return null
        val parts = clean.split('/').filter { it.isNotEmpty() && it != "." }
        if (parts.any { it == ".." }) return null
        var current = root
        for (part in parts) {
            val exact = current.resolve(part)
            current = when {
                Files.exists(exact) -> exact
                current.isDirectory() -> {
                    val match = Files.list(current).use { stream ->
                        stream.filter { it.name.equals(part, ignoreCase = true) }.findFirst().orElse(null)
                    }
                    match ?: return null
                }

                else -> return null
            }
        }
        val normalized = current.toAbsolutePath().normalize()
        if (!normalized.startsWith(root.toAbsolutePath().normalize())) return null
        return normalized.takeIf { Files.isRegularFile(it) }
    }
}
