package lrk.app.rw.mod.designer.data

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import lrk.app.rw.mod.designer.log.Log
import lrk.app.rw.mod.designer.storage.AppConfig
import lrk.app.rw.mod.designer.types.ProjectInfo
import java.nio.file.Path

/**
 * Persists the most recently opened project and the recent-project list.
 *
 * Only lightweight [ProjectInfo] metadata is stored; the project itself is
 * always re-read from disk so the editor never trusts stale content.
 */
class RecentProjectStore(
    private val appConfig: AppConfig = AppConfig,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
    }

    fun projects(): List<ProjectInfo> {
        val raw = appConfig.config[AppConfig.KEY_PROJECT_LIST]?.trim().orEmpty()
        if (raw.isEmpty()) return emptyList()
        return runCatching {
            json.decodeFromString<List<ProjectInfo>>(raw)
        }.onFailure { error ->
            Log.error("cannot decode recent project list: ${error.message}")
        }.getOrDefault(emptyList())
    }

    fun lastProjectPath(): String? {
        val raw = appConfig.config[AppConfig.KEY_LAST_PROJECT]?.trim()?.takeIf { it.isNotEmpty() }
            ?: return null
        return normalizePath(raw)
    }

    fun remember(projectInfo: ProjectInfo) {
        val normalized = projectInfo.copy(path = normalizePath(projectInfo.path))
        val updated = buildList {
            add(normalized)
            projects().forEach { existing ->
                if (!samePath(existing.path, normalized.path)) add(existing)
            }
        }
        appConfig.setConfigNow(AppConfig.KEY_PROJECT_LIST, json.encodeToString(updated))
        appConfig.setConfigNow(AppConfig.KEY_LAST_PROJECT, normalized.path)
    }

    /** Records the last project without changing the recent-project ordering/name. */
    fun markLast(path: String) {
        appConfig.setConfigNow(AppConfig.KEY_LAST_PROJECT, normalizePath(path))
    }

    fun remove(path: String) {
        val updated = projects().filterNot { samePath(it.path, path) }
        appConfig.setConfigNow(AppConfig.KEY_PROJECT_LIST, json.encodeToString(updated))
        if (lastProjectPath()?.let { samePath(it, path) } == true) {
            appConfig.removeConfigNow(AppConfig.KEY_LAST_PROJECT)
        }
    }

    /**
     * Windows accepts both `C:/mod` and `C:\mod`, and may return a different
     * drive-letter case. Store one canonical absolute spelling so the recent
     * list does not accumulate duplicates when the same project is opened via
     * a picker, a drop or a typed path.
     */
    private fun normalizePath(raw: String): String {
        val value = raw.normalizePathInput()
        if (value.isEmpty()) return value
        return runCatching { Path.of(value).toAbsolutePath().normalize().toString() }
            .getOrDefault(value)
    }

    private fun samePath(first: String, second: String): Boolean {
        if (first.normalizePathInput().equals(second.normalizePathInput(), ignoreCase = true)) {
            return true
        }
        return runCatching {
            Path.of(first.normalizePathInput()).toAbsolutePath().normalize() ==
                Path.of(second.normalizePathInput()).toAbsolutePath().normalize()
        }.getOrDefault(false)
    }
}
