package lrk.lib.mod_core.lint

import lrk.lib.mod_core.model.ProjectPath
import lrk.lib.mod_core.resource.ResourceNamespace
import lrk.lib.mod_core.resource.ResourceReferenceParser

enum class ProjectResourceKind { IMAGE, AUDIO }

enum class ResourceLookup { FOUND, MISSING, SKIPPED }

/**
 * Project-relative lookup index for image and audio references.
 *
 * Image lookup mirrors the engine's texture loader exactly:
 *
 * 1. `ROOT:` is resolved against the project root only.
 * 2. A plain name is resolved against the directory of the unit file only.
 * 3. `SHARED:`/`CORE:` are game assets and are skipped; `CUSTOM:` names an
 *    effect template rather than a file.
 * 4. `AUTO`, `AUTO:*`, `AUTO_ANIMATED` and `NONE` mean "let the game choose"
 *    and are skipped.
 *
 * There is deliberately no project-root fallback, no `images/<basename>`
 * fallback, no extension guessing and no unique-basename search for images.
 * Those conveniences made the preview accept paths the game cannot load.
 *
 * Audio keeps the historical permissive lookup: audio is outside the rendering
 * pipeline and the engine resolves bare sound names through its own audio
 * directory, so this index only reports clearly unreachable file references.
 *
 * Path matching is case-insensitive as a convenience: the reference may come
 * from a Windows-authored mod.
 */
class ProjectResourceIndex(paths: Collection<ProjectPath>) {
    private val exactPaths: Set<String> = paths.mapNotNull { normalizePath(it.value) }.toSet()
    private val lowerPaths: Map<String, String> = exactPaths.associateBy { it.lowercase() }
    private val byName: Map<String, List<String>> = exactPaths.groupBy {
        it.substringAfterLast('/').lowercase()
    }

    fun resolve(reference: String, unitPath: ProjectPath, kind: ProjectResourceKind): ResourceLookup {
        var token = reference.trim()
        if (token.isEmpty()) return ResourceLookup.SKIPPED

        if (kind == ProjectResourceKind.AUDIO) {
            token = token.replace(VOLUME_SUFFIX, "").trim()
            if (token.isEmpty()) return ResourceLookup.SKIPPED
        }
        if (looksLikeExpression(token)) return ResourceLookup.SKIPPED

        val resource = ResourceReferenceParser.parse(token) ?: return ResourceLookup.SKIPPED
        val normalized = normalizePath(resource.path) ?: return ResourceLookup.SKIPPED
        return when (kind) {
            ProjectResourceKind.IMAGE -> resolveImage(resource.namespace, normalized, unitPath)
            ProjectResourceKind.AUDIO -> resolveAudio(resource.namespace, normalized, unitPath)
        }
    }

    private fun resolveImage(
        namespace: ResourceNamespace,
        normalized: String,
        unitPath: ProjectPath,
    ): ResourceLookup {
        val candidate = when (namespace) {
            ResourceNamespace.ROOT -> normalized
            ResourceNamespace.RELATIVE -> {
                val unitDirectory = unitPath.parent?.value.orEmpty()
                if (unitDirectory.isEmpty()) normalized else "$unitDirectory/$normalized"
            }

            ResourceNamespace.SHARED, ResourceNamespace.CORE -> return ResourceLookup.SKIPPED
        }
        return if (matches(candidate)) ResourceLookup.FOUND else ResourceLookup.MISSING
    }

    private fun resolveAudio(
        namespace: ResourceNamespace,
        normalized: String,
        unitPath: ProjectPath,
    ): ResourceLookup {
        val name = normalized.substringAfterLast('/')
        val looksLikeFile = name.contains('.') || normalized.contains('/')
        if (!looksLikeFile) return ResourceLookup.SKIPPED

        val unitDirectory = unitPath.parent?.value.orEmpty()
        val candidates = buildList {
            when (namespace) {
                ResourceNamespace.ROOT -> add(normalized)
                ResourceNamespace.RELATIVE -> {
                    if (unitDirectory.isNotEmpty()) add("$unitDirectory/$normalized")
                    add(normalized)
                }

                ResourceNamespace.SHARED, ResourceNamespace.CORE -> return ResourceLookup.SKIPPED
            }
        }

        candidates.forEach { candidate ->
            if (matches(candidate)) return ResourceLookup.FOUND
        }

        // Try the conventional extension when the reference omits one.
        if (!name.contains('.')) {
            val extensions = listOf("ogg", "wav", "mp3")
            candidates.forEach { candidate ->
                extensions.forEach { extension ->
                    if (matches("$candidate.$extension")) return ResourceLookup.FOUND
                }
            }
        }

        val matchesByName = byName[name.lowercase()].orEmpty()
        if (matchesByName.size == 1) return ResourceLookup.FOUND
        return ResourceLookup.MISSING
    }

    private fun matches(candidate: String): Boolean {
        val normalized = normalizePath(candidate) ?: return false
        if (normalized in exactPaths) return true
        val actual = lowerPaths[normalized.lowercase()] ?: return false
        return actual.isNotEmpty()
    }

    private fun normalizePath(raw: String): String? {
        val value = raw.replace('\\', '/').trim().trimStart('/')
        if (value.isEmpty()) return null
        val parts = mutableListOf<String>()
        value.split('/').forEach { part ->
            when (part) {
                "", "." -> Unit
                ".." -> {
                    if (parts.isEmpty()) return null
                    parts.removeAt(parts.lastIndex)
                }

                else -> parts += part
            }
        }
        return parts.joinToString("/").ifEmpty { null }
    }

    private fun looksLikeExpression(value: String): Boolean {
        if (value.any { it in EXPRESSION_CHARS }) return true
        val lower = value.lowercase()
        return lower.contains("self.") || lower.startsWith("if ") || lower.contains(" if ")
    }

    private companion object {
        val VOLUME_SUFFIX = Regex(""":\s*[+-]?(?:\d+(?:\.\d*)?|\.\d+)$""")
        val EXPRESSION_CHARS = charArrayOf(
            '$', '%', '{', '}', '(', ')', '[', ']', '<', '>', '=', '?', '|', '&', '!', '~', '^',
        )
    }
}
