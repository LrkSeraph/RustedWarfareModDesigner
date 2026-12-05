package lrk.lib.mod_core.wire

import lrk.lib.mod_core.ModVersion
import lrk.lib.mod_core.model.IniEntry
import lrk.lib.mod_core.model.ModInfo

/**
 * Reader/writer for `mod-info.txt`.
 *
 * `mod-info.txt` remains INI because the game consumes it directly. Known keys
 * are mapped to [ModInfo]; unknown keys are preserved in [ModInfo.extras] and
 * written back to their section. Comments and blank lines are intentionally not
 * preserved (same behavior as the previous implementation).
 */
object ModInfoCodec {
    class ModInfoParseException(message: String) : Exception(message)

    fun decode(text: String): ModInfo {
        var title = ""
        var description = ""
        var minVersion = ModVersion.All
        var tags = emptyList<String>()
        var thumbnail = ""
        var musicInfo: ModInfo.MusicInfo? = null
        var id = ""
        var requiredMods = emptyList<String>()
        var requiredModsMessage = ""
        val extras = mutableListOf<IniEntry>()

        var currentSection = ""
        var hasMusicSection = false

        text.removePrefix("\uFEFF")
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") && !it.startsWith(";") }
            .forEach { line ->
                if (line.startsWith("[")) {
                    if (!line.endsWith("]")) {
                        throw ModInfoParseException("Invalid section header: $line")
                    }
                    currentSection = line.substring(1, line.length - 1).trim()
                    if (currentSection.equals("music", ignoreCase = true)) {
                        hasMusicSection = true
                        if (musicInfo == null) {
                            musicInfo = ModInfo.MusicInfo()
                        }
                    }
                    return@forEach
                }

                if (currentSection.isEmpty()) {
                    throw ModInfoParseException("Property does not belong to any section: $line")
                }
                val property = splitProperty(line)
                    ?: throw ModInfoParseException("Invalid property line: $line")
                val key = property.first
                val value = property.second

                when (currentSection.lowercase()) {
                    "mod" -> when (key) {
                        "title" -> title = value
                        "description" -> description = value
                        "minVersion" -> minVersion =
                            ModVersion.entries.firstOrNull { it.serializeName == value } ?: ModVersion.All

                        "tags" -> tags = splitList(value)
                        "thumbnail" -> thumbnail = value
                        "id" -> id = value
                        "requiredMods" -> requiredMods = splitList(value)
                        "requiredModsMessage" -> requiredModsMessage = value
                        else -> extras += IniEntry(currentSection, key, value)
                    }

                    "music" -> {
                        val music = musicInfo ?: ModInfo.MusicInfo().also { musicInfo = it }
                        when (key) {
                            "sourceFolder" -> musicInfo = music.copy(sourceFolder = value)
                            "whenUsingUnitsFromThisMod_playExclusively" -> {
                                musicInfo = music.copy(
                                    playMusic = value.toBooleanStrictOrNull() ?: false,
                                )
                            }

                            else -> extras += IniEntry(currentSection, key, value)
                        }
                    }

                    else -> extras += IniEntry(currentSection, key, value)
                }
            }

        if (hasMusicSection && musicInfo == null) {
            musicInfo = ModInfo.MusicInfo()
        }

        return ModInfo(
            title = title,
            description = description,
            minVersion = minVersion,
            tags = tags,
            thumbnail = thumbnail,
            music = musicInfo,
            id = id,
            requiredMods = requiredMods,
            requiredModsMessage = requiredModsMessage,
            extras = extras,
        )
    }

    fun encode(info: ModInfo): String {
        val output = StringBuilder()
        output.appendLine("[mod]")
        output.appendLine("title: ${info.title}")
        output.appendLine("description: ${info.description}")
        if (info.tags.isNotEmpty()) output.appendLine("tags: ${info.tags.joinToString()}")
        if (info.minVersion.serializeName.isNotEmpty()) {
            output.appendLine("minVersion: ${info.minVersion.serializeName}")
        }
        if (info.thumbnail.isNotEmpty()) output.appendLine("thumbnail: ${info.thumbnail}")
        if (info.id.isNotEmpty()) output.appendLine("id: ${info.id}")
        if (info.requiredMods.isNotEmpty()) {
            output.appendLine("requiredMods: ${info.requiredMods.joinToString()}")
        }
        if (info.requiredModsMessage.isNotEmpty()) {
            output.appendLine("requiredModsMessage: ${info.requiredModsMessage}")
        }
        appendExtras(output, info.extras, "mod", KNOWN_MOD_KEYS)

        info.music?.let { music ->
            output.appendLine()
            output.appendLine("[music]")
            output.appendLine("sourceFolder: ${music.sourceFolder}")
            output.appendLine("whenUsingUnitsFromThisMod_playExclusively: ${music.playMusic}")
            appendExtras(output, info.extras, "music", KNOWN_MUSIC_KEYS)
        }

        val unknownSections = info.extras
            .filter { !it.section.equals("mod", ignoreCase = true) && !it.section.equals("music", ignoreCase = true) }
            .groupBy { it.section }
        unknownSections.forEach { (section, entries) ->
            output.appendLine()
            output.appendLine("[$section]")
            entries.forEach { entry ->
                output.appendLine("${entry.key}: ${entry.value}")
            }
        }

        return output.toString()
    }

    private fun appendExtras(
        output: StringBuilder,
        extras: List<IniEntry>,
        section: String,
        knownKeys: Set<String>,
    ) {
        extras
            .filter { it.section.equals(section, ignoreCase = true) && it.key !in knownKeys }
            .forEach { entry ->
                output.appendLine("${entry.key}: ${entry.value}")
            }
    }

    private fun splitProperty(line: String): Pair<String, String>? {
        val colon = line.indexOf(':')
        val equals = line.indexOf('=')
        val delimiter = when {
            colon < 0 -> equals
            equals < 0 -> colon
            else -> minOf(colon, equals)
        }
        if (delimiter < 0) return null
        return line.substring(0, delimiter).trim() to line.substring(delimiter + 1).trim()
    }

    private fun splitList(value: String): List<String> {
        if (value.isBlank()) return emptyList()
        return value.split(',').map { it.trim() }.filter { it.isNotEmpty() }
    }

    private val KNOWN_MOD_KEYS = setOf(
        "title", "description", "minVersion", "tags", "thumbnail", "id",
        "requiredMods", "requiredModsMessage",
    )
    private val KNOWN_MUSIC_KEYS = setOf(
        "sourceFolder", "whenUsingUnitsFromThisMod_playExclusively",
    )
}
