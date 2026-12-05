package lrk.lib.mod_core.model

import lrk.lib.mod_core.ModVersion
import lrk.lib.mod_core.TargetVersion

/**
 * Immutable `mod-info.txt` content.
 *
 * Unknown keys are preserved in [extras] so editing a project does not silently
 * drop fields added by a newer game version. Comments and blank lines are still
 * discarded, which is documented behavior of the codec.
 */
data class ModInfo(
    val title: String = "",
    val description: String = "",
    val minVersion: ModVersion = ModVersion.All,
    val tags: List<String> = emptyList(),
    val thumbnail: String = "",
    val music: MusicInfo? = null,
    val id: String = "",
    val requiredMods: List<String> = emptyList(),
    val requiredModsMessage: String = "",
    val extras: List<IniEntry> = emptyList(),
) {
    /** Mainline target used by the editor and lint; the wire value stays exact. */
    val targetVersion: TargetVersion
        get() = TargetVersion.from(minVersion)

    fun isEmpty(): Boolean {
        return title.isEmpty() && description.isEmpty() && minVersion == ModVersion.All &&
            tags.isEmpty() && thumbnail.isEmpty() && music == null && id.isEmpty() &&
            requiredMods.isEmpty() && requiredModsMessage.isEmpty() && extras.isEmpty()
    }

    fun isNotEmpty(): Boolean = !isEmpty()

    data class MusicInfo(
        val sourceFolder: String = "",
        val playMusic: Boolean = false,
    )

    companion object {
        val EMPTY: ModInfo get() = ModInfo()
    }
}

/** One preserved line from a `mod-info.txt` section. */
data class IniEntry(
    val section: String,
    val key: String,
    val value: String,
)
