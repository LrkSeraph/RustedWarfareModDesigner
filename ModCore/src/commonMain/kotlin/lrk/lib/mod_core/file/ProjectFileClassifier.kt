package lrk.lib.mod_core.file

import lrk.lib.mod_core.model.ProjectPath
import lrk.lib.mod_core.model.isUnitJsonPath

/** Classification of one project file. */
enum class ProjectFileKind {
    UNIT_JSON,
    MOD_INFO,
    README,
    TEXT,
    IMAGE,
    AUDIO,
    BINARY;

    val isText: Boolean
        get() = this == TEXT || this == README || this == MOD_INFO
}

/**
 * The single source of truth for project file classification.
 *
 * The GUI tree, editor selection, importer defaults and packaging policy all use
 * this object instead of maintaining separate extension lists.
 */
object ProjectFileClassifier {
    val TEXT_EXTENSIONS: Set<String> = setOf(
        "txt", "md", "markdown", "template", "ini", "json",
        "yaml", "yml", "xml", "toml", "properties", "csv", "log",
    )

    val IMAGE_EXTENSIONS: Set<String> = setOf("png", "jpg", "jpeg", "webp", "bmp", "gif")

    val AUDIO_EXTENSIONS: Set<String> = setOf("ogg", "wav", "mp3", "flac")

    private val EXCLUDED_DIRECTORIES = setOf(
        "build", "node_modules", "out",
    )

    /** OS metadata files that Explorer/Finder may leave in a project folder. */
    private val EXCLUDED_FILES = setOf(
        "desktop.ini", "thumbs.db", ".ds_store",
    )

    fun classify(path: ProjectPath): ProjectFileKind {
        if (path.isRoot) return ProjectFileKind.BINARY
        val lower = path.value.lowercase()
        if (lower == "mod-info.txt") return ProjectFileKind.MOD_INFO
        if (lower == "readme.md") return ProjectFileKind.README
        if (path.isUnitJsonPath()) return ProjectFileKind.UNIT_JSON
        val extension = path.extension
        return when {
            extension in IMAGE_EXTENSIONS -> ProjectFileKind.IMAGE
            extension in AUDIO_EXTENSIONS -> ProjectFileKind.AUDIO
            extension in TEXT_EXTENSIONS -> ProjectFileKind.TEXT
            else -> ProjectFileKind.BINARY
        }
    }

    fun isText(path: ProjectPath): Boolean = classify(path).isText

    fun isImage(path: ProjectPath): Boolean = classify(path) == ProjectFileKind.IMAGE

    fun isAudio(path: ProjectPath): Boolean = classify(path) == ProjectFileKind.AUDIO

    /**
     * Whether a file should appear in the project index and the file tree.
     *
     * Hidden files, generated IDE/build directories, OS metadata (`desktop.ini`,
     * `Thumbs.db`, `.DS_Store`) and `.removed` backups are excluded consistently
     * for both the tree and packaging.
     */
    fun shouldIndex(path: ProjectPath): Boolean {
        if (path.isRoot) return false
        if (path.name.lowercase() in EXCLUDED_FILES) return false
        val segments = path.value.split('/')
        return segments.none { segment ->
            segment.startsWith(".") ||
                segment.endsWith(".removed", ignoreCase = true) ||
                segment.lowercase() in EXCLUDED_DIRECTORIES
        }
    }

    /** Packaging additionally excludes archives that could be the output itself. */
    fun shouldPackage(path: ProjectPath): Boolean {
        if (!shouldIndex(path)) return false
        return !path.name.endsWith(".rwmod", ignoreCase = true) &&
            !path.name.endsWith(".zip", ignoreCase = true)
    }

    fun isModInfo(path: ProjectPath): Boolean = path.value.equals("mod-info.txt", ignoreCase = true)

    fun isRootReadme(path: ProjectPath): Boolean = path.value.equals("README.md", ignoreCase = true)
}
