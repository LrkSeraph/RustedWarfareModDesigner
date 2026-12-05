package lrk.app.rw.mod.designer.storage

import java.io.File

enum class Platform {
    UNIX_LIKE,
    WINDOWS,
    OSX;

    companion object {
        fun get(): Platform {
            val osName = System.getProperty("os.name").orEmpty().lowercase()
            return when {
                osName.contains("windows") -> WINDOWS
                osName.contains("darwin") || osName.contains("mac os x") -> OSX
                osName.contains("linux") || osName.contains("unix") -> UNIX_LIKE
                else -> throw IllegalStateException("Unknown operating system: $osName")
            }
        }

        const val APP_DATA_DIR_NAME = "RustedWarfareModDesigner"

        private fun homeDir(): File {
            val home = System.getProperty("user.home")?.takeIf { it.isNotBlank() }
                ?: System.getenv("USERPROFILE")?.takeIf { it.isNotBlank() }
                ?: "."
            return File(home)
        }

        fun getPlatformAppDataPath(): String {
            val home = homeDir()
            return when (get()) {
                UNIX_LIKE -> File(home, ".local/share/$APP_DATA_DIR_NAME").path
                WINDOWS -> {
                    // LOCALAPPDATA can be absent in services, CI or stripped
                    // shells. Never turn it into a relative "null\..." path.
                    val localAppData = System.getenv("LOCALAPPDATA")
                        ?.takeIf { it.isNotBlank() }
                        ?.let(::File)
                        ?: File(home, "AppData/Local")
                    File(localAppData, APP_DATA_DIR_NAME).path
                }

                OSX -> File(home, "Library/Application Support/$APP_DATA_DIR_NAME").path
            }
        }

        fun getPlatformAppDataDir(): File {
            val appDataDir = File(getPlatformAppDataPath())
            if (appDataDir.exists()) {
                if (!appDataDir.isDirectory) {
                    appDataDir.delete()
                    appDataDir.mkdirs()
                }
            } else {
                appDataDir.mkdirs()
            }
            return appDataDir
        }

        const val APP_PROJECT_DIR_NAME = "ModProjects"

        fun getPlatformProjectPath(): String {
            val home = homeDir()
            return when (get()) {
                UNIX_LIKE, WINDOWS -> File(home, APP_PROJECT_DIR_NAME).path
                OSX -> File(home, "Library/Application Support/$APP_PROJECT_DIR_NAME").path
            }
        }
    }
}