package lrk.lib.mod_core

/**
 * Mainline game versions exposed as the project target.
 *
 * `mod-info.txt` can carry a patch version (`v1.13.3`, `v1.15p9`), but the
 * product only asks the user for a mainline target. Patch versions remain in
 * [ModVersion] for lossless import/export and are quoted by the lint message
 * when a property was introduced after the selected target line.
 */
enum class TargetVersion(
    val label: String,
    private val major: Int,
    private val minor: Int,
    val minVersion: ModVersion,
) {
    V1_13("1.13", 1, 13, ModVersion.V_1_13),
    V1_14("1.14", 1, 14, ModVersion.V_1_14),
    V1_15("1.15", 1, 15, ModVersion.V_1_15),
    V1_16("1.16", 1, 16, ModVersion.V_1_16),
    ;

    /**
     * Dependency metadata (`requiredMods` / `requiredModsMessage`) was added in
     * 1.16; older targets hide those fields instead of writing unsupported keys.
     */
    val supportsDependencies: Boolean
        get() = this == V1_16

    /**
     * Whether a property with [addedIn] is available on this target line.
     *
     * Patch numbers are deliberately ignored for compatibility: selecting 1.15
     * accepts a property introduced in 1.15p9. The raw version is still shown by
     * the diagnostic when the property belongs to a newer mainline.
     */
    fun supports(addedIn: String?): Boolean {
        if (addedIn.isNullOrBlank()) return true
        val match = VERSION_PREFIX.find(addedIn.trim()) ?: return true
        val addedMajor = match.groupValues[1].toIntOrNull() ?: return true
        val addedMinor = match.groupValues[2].toIntOrNull() ?: return true
        return addedMajor < major || (addedMajor == major && addedMinor <= minor)
    }

    companion object {
        val DEFAULT: TargetVersion = V1_16

        /** Maps a possibly patch-qualified `minVersion` to its mainline target. */
        fun from(minVersion: ModVersion): TargetVersion = when (minVersion) {
            ModVersion.V_1_13, ModVersion.V_1_13_3 -> V1_13
            ModVersion.V_1_14, ModVersion.V_1_14_P6 -> V1_14
            ModVersion.V_1_15, ModVersion.V_1_15_P9,
            ModVersion.V_1_15_P10, ModVersion.V_1_15_P11,
            -> V1_15

            ModVersion.V_1_16 -> V1_16
            // "All" has no target line; treat it as the newest editor target.
            ModVersion.All, ModVersion.NO_LIMIT -> DEFAULT
        }

        private val VERSION_PREFIX = Regex("""^(\d+)\.(\d+)""")
    }
}
