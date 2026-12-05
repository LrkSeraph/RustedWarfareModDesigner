package lrk.app.rw.mod.designer.storage

import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.snapshots.SnapshotStateMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import lrk.app.rw.mod.designer.log.Log
import java.io.File

object AppConfig {
    const val CONFIG_FILE = "config.json"
    // Config Keys
    const val KEY_PROJECT_LIST = "projects_list"
    const val KEY_LOG_LEVEL = "log_level"
    const val KEY_LAST_PROJECT = "last_project"

    /** Override for portable/test runs; falls back to the platform app-data directory. */
    val AppDir: File = System.getenv("RWMD_APP_DIR")?.takeIf { it.isNotBlank() }?.let { raw ->
        File(raw).apply { mkdirs() }
    } ?: Platform.getPlatformAppDataDir()
    private val _config: SnapshotStateMap<String, String> = mutableStateMapOf()
    val config: Map<String, String> = _config

    val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
    }

    fun initialize() {
        syncFromDisk()
        if (_config.isEmpty()) initDefaultConfig()
    }

    fun initDefaultConfig() {
        val defaultConfig = mapOf(
            KEY_LOG_LEVEL to "Debug"
        )
        _config.clear()
        _config.putAll(defaultConfig)
        syncToDisk()
        syncFromDisk()
    }

    fun syncToDisk() {
        File(AppDir, CONFIG_FILE).writeText(json.encodeToString(_config.toMap()))
    }

    fun syncFromDisk() {
        File(AppDir, CONFIG_FILE).apply {
            if (!exists()) {
                return@apply
            } else {
                if (isFile) {
                    Log debug "loading app config from $canonicalPath"
                    val loadConfig: Map<String, String> = json.decodeFromString(readText())
                    Log debug "loaded config: $loadConfig"
                    _config.clear()
                    _config.putAll(loadConfig)
                } else {
                    Log error "Config File '$canonicalPath' is not a file"
                    return@apply
                }
            }
        }
    }

    fun updateConfig(key: String, value: String) {
        _config[key] = value
        MainScope().launch(Dispatchers.IO) {
            syncToDisk()
        }
    }

    /** Updates a key and persists it synchronously; used by startup/recent-project state. */
    fun setConfigNow(key: String, value: String) {
        _config[key] = value
        syncToDisk()
    }

    fun removeConfigNow(key: String) {
        _config.remove(key)
        syncToDisk()
    }
}