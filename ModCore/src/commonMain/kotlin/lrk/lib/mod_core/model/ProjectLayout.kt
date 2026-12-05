package lrk.lib.mod_core.model

/** Well-known paths inside a project root. */
object ProjectLayout {
    const val MOD_INFO_FILE_NAME: String = "mod-info.txt"
    const val README_FILE_NAME: String = "README.md"
    const val UNITS_DIR: String = "units"
    const val IMAGES_DIR: String = "images"
    const val AUDIO_DIR: String = "audio"

    val MOD_INFO_PATH: ProjectPath = ProjectPath.require(MOD_INFO_FILE_NAME)
    val UNITS_PATH: ProjectPath = ProjectPath.require(UNITS_DIR)
}
