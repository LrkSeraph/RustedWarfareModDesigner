package lrk.lib.mod_core.model

import lrk.lib.mod_core.util.FileNameRules

/**
 * A project-relative path using `/` separators.
 *
 * The path always includes the project directory prefix, for example
 * `units/a/tank.json` or `images/body.png`. It is never absolute and never
 * escapes the project root.
 *
 * [ROOT] is the project root itself. File entries in [ModProject] always have a
 * non-root path; directory prefixes are derived from entry paths.
 *
 * Segments follow [FileNameRules]: illegal Windows characters, trailing dots or
 * spaces, and Win32 device names are rejected so a project opened on Linux can
 * still be stored on Windows.
 */
@JvmInline
value class ProjectPath private constructor(val value: String) : Comparable<ProjectPath> {
    val isRoot: Boolean
        get() = value.isEmpty()

    val name: String
        get() = if (isRoot) "" else value.substringAfterLast('/')

    val extension: String
        get() = name.substringAfterLast('.', "").lowercase()

    val parent: ProjectPath?
        get() = when {
            isRoot -> null
            '/' !in value -> ROOT
            else -> ProjectPath(value.substringBeforeLast('/'))
        }

    /** True when this path is [prefix] itself or lives below it. */
    fun startsWith(prefix: ProjectPath): Boolean {
        if (prefix.isRoot) return true
        return value == prefix.value || value.startsWith(prefix.value + "/")
    }

    /** Joins one safe segment. Returns null for a segment containing `/` or `..`. */
    fun child(segment: String): ProjectPath? {
        if (segment.isEmpty() || segment == "." || segment == "..") return null
        if (segment.contains('/') || segment.contains('\\')) return null
        return parse(if (isRoot) segment else "$value/$segment")
    }

    override fun compareTo(other: ProjectPath): Int = value.compareTo(other.value)

    override fun toString(): String = value

    companion object {
        val ROOT: ProjectPath = ProjectPath("")

        private val DRIVE_LETTER = Regex("^[A-Za-z]:.*")

        /**
         * Normalizes [raw] into a project path, or returns null when it is
         * absolute, escapes the root, or contains characters that cannot be
         * represented portably.
         *
         * `.` segments are dropped and `..` pops one segment; `a/../b` becomes
         * `b`, while `../b` is rejected.
         */
        fun parse(raw: String): ProjectPath? {
            val value = raw.replace('\\', '/').trim()
            if (value.contains('\u0000') || value.startsWith("/") || DRIVE_LETTER.matches(value)) {
                return null
            }
            val parts = ArrayDeque<String>()
            value.split('/').forEach { part ->
                when (part) {
                    "", "." -> Unit
                    ".." -> {
                        if (parts.isEmpty()) return null
                        parts.removeLast()
                    }

                    else -> {
                        if (!FileNameRules.isPortableSegment(part)) return null
                        parts.addLast(part)
                    }
                }
            }
            if (parts.isEmpty()) return ROOT
            return ProjectPath(parts.joinToString("/"))
        }

        /** Like [parse], but throws [IllegalArgumentException] for an invalid path. */
        fun require(raw: String): ProjectPath {
            return parse(raw) ?: throw IllegalArgumentException("unsafe project path: $raw")
        }
    }
}

/** A unit path below `units/` with a `.json` extension. */
fun ProjectPath.isUnitJsonPath(): Boolean {
    return !isRoot &&
        value.startsWith("units/") &&
        name.endsWith(".json", ignoreCase = true) &&
        name.length > ".json".length
}
