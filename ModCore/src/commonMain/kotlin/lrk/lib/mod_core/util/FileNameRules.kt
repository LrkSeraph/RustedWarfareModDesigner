package lrk.lib.mod_core.util

/**
 * Portable file-name rules shared by the project model and the JVM IO layer.
 *
 * The project is authored on every desktop OS but stored on a filesystem that
 * may be Windows. Keeping these rules in `commonMain` means the editor rejects
 * names that Windows cannot represent before the JVM ever tries to create them:
 *
 * - characters that are illegal on Windows (`< > : " / \ | ? *`);
 * - names that end in `.` or space (Win32 silently strips them);
 * - Win32 device names (`CON`, `PRN`, `AUX`, `NUL`, `COM1`…`COM9`, `LPT1`…`LPT9`),
 *   even when they carry an extension (`CON.json` is still reserved).
 */
object FileNameRules {
    private val ILLEGAL = Regex("[<>:\"/\\\\|?*\\u0000-\\u001F]")

    private val WINDOWS_RESERVED_NAMES = buildSet {
        addAll(listOf("CON", "PRN", "AUX", "NUL", "CONIN$", "CONOUT$", "CLOCK$"))
        for (index in 1..9) {
            add("COM$index")
            add("LPT$index")
        }
    }

    /** Whether [segment] can be stored as one path segment on Windows and Unix. */
    fun isPortableSegment(segment: String): Boolean {
        if (segment.isEmpty() || segment == "." || segment == "..") return false
        if (ILLEGAL.containsMatchIn(segment)) return false
        if (segment.endsWith('.') || segment.endsWith(' ')) return false
        return !hasReservedWindowsName(segment)
    }

    /** True for `CON`, `CON.txt`, `aux.json`, `COM1.dat`, etc. */
    fun hasReservedWindowsName(segment: String): Boolean {
        val stem = segment.trim().trimStart('.').substringBefore('.').uppercase()
        return stem in WINDOWS_RESERVED_NAMES
    }

    /**
     * Replaces illegal characters and prevents trailing dots/spaces and device
     * names. Used when importing arbitrary source names, where rejecting the
     * file is not an option.
     */
    fun sanitizeSegment(raw: String, fallback: String): String {
        var result = raw.trim().replace(ILLEGAL, "_").trimEnd('.', ' ')
        if (result.isEmpty() || result == "." || result == "..") result = fallback
        if (hasReservedWindowsName(result)) result = "_$result"
        return result
    }

    /**
     * Sanitizes a file name while preserving its final extension. Imported
     * source paths may use either separator; both are accepted.
     */
    fun sanitizeFileName(raw: String, fallback: String = "asset"): String {
        val name = raw.substringAfterLast('/').substringAfterLast('\\')
        val dot = name.lastIndexOf('.')
        val stem = if (dot > 0) name.substring(0, dot) else name
        val extension = if (dot > 0) name.substring(dot + 1) else ""
        val safeStem = sanitizeSegment(stem, fallback)
        if (extension.isEmpty()) return safeStem
        val safeExtension = extension.replace(ILLEGAL, "_").trimEnd('.', ' ')
        if (safeExtension.isEmpty()) return safeStem
        return "$safeStem.$safeExtension"
    }
}
