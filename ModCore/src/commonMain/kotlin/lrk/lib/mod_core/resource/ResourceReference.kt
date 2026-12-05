package lrk.lib.mod_core.resource

/**
 * How the engine anchors an image/audio reference.
 *
 * The engine only supports these four anchors; it never searches the project
 * for a matching basename. `SHARED:` and `CORE:` point into the game's asset
 * root, while [RELATIVE] is resolved against the directory of the ini that
 * contains the reference.
 */
enum class ResourceNamespace { RELATIVE, ROOT, SHARED, CORE }

/**
 * A parsed resource token, with the prefix removed and `\` normalized to `/`.
 *
 * [path] is still relative; callers resolve it against their own filesystem
 * root. Absolute paths and `..` segments are rejected in [ResourceReferenceParser].
 */
data class ResourceReference(
    val namespace: ResourceNamespace,
    val path: String,
)

/**
 * Parses one resource token exactly the way the engine does.
 *
 * Supported forms:
 *  - `foo.png`                  -> [ResourceNamespace.RELATIVE]
 *  - `ROOT:images/foo.png`      -> [ResourceNamespace.ROOT]
 *  - `SHARED:foo.png`           -> [ResourceNamespace.SHARED]
 *  - `CORE:foo.png`             -> [ResourceNamespace.CORE]
 *  - `SHADOW:` is a wrapper and is stripped before the anchored form is read.
 *
 * `NONE`, `AUTO`, `AUTO:...`, `AUTO_ANIMATED` and `CUSTOM:` do not name an
 * image file. Returning `null` for them keeps callers from inventing a file
 * path or reporting a false missing-resource error.
 */
object ResourceReferenceParser {
    private val DRIVE_LETTER = Regex("^[A-Za-z]:.*")

    fun parse(rawValue: String): ResourceReference? {
        var raw = rawValue.trim().trim('"')
        if (raw.isEmpty()) return null
        if (raw.startsWith("SHADOW:", ignoreCase = true)) {
            raw = raw.substring(7).trim()
        }
        if (raw.isEmpty()) return null
        if (raw.equals("NONE", ignoreCase = true) ||
            raw.equals("AUTO", ignoreCase = true) ||
            raw.equals("AUTO_ANIMATED", ignoreCase = true) ||
            raw.startsWith("AUTO:", ignoreCase = true) ||
            raw.startsWith("CUSTOM:", ignoreCase = true)
        ) {
            return null
        }

        val namespace = when {
            raw.startsWith("SHARED:", ignoreCase = true) -> ResourceNamespace.SHARED
            raw.startsWith("CORE:", ignoreCase = true) -> ResourceNamespace.CORE
            raw.startsWith("ROOT:", ignoreCase = true) -> ResourceNamespace.ROOT
            else -> ResourceNamespace.RELATIVE
        }
        val path = when (namespace) {
            ResourceNamespace.RELATIVE -> raw
            ResourceNamespace.ROOT -> raw.substring(5)
            ResourceNamespace.SHARED -> raw.substring(7)
            ResourceNamespace.CORE -> raw.substring(5)
        }.replace('\\', '/').trim()

        if (path.isEmpty() || path.startsWith('/') || DRIVE_LETTER.matches(path)) return null
        if (path.split('/').any { it == ".." }) return null
        return ResourceReference(namespace, path)
    }
}
