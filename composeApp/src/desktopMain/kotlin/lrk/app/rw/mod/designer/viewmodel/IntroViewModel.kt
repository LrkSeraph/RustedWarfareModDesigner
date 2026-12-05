package lrk.app.rw.mod.designer.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import lrk.app.rw.mod.designer.data.normalizePathInput
import lrk.app.rw.mod.designer.di.AppServices
import lrk.app.rw.mod.designer.model.NewProjectRequest
import lrk.app.rw.mod.designer.types.ProjectInfo
import java.io.File

class IntroViewModel(
    private val services: AppServices,
) : ViewModel() {
    val recentProjects = mutableStateListOf<ProjectInfo>()

    var errorMessage by mutableStateOf<String?>(null)
        private set
    var busy by mutableStateOf(false)
        private set

    init {
        refresh()
    }

    fun refresh() {
        recentProjects.clear()
        recentProjects += services.recentProjects.projects()
    }

    fun projectExists(project: ProjectInfo): Boolean {
        val dir = File(project.path.normalizePathInput())
        return dir.isDirectory
    }

    fun removeProject(project: ProjectInfo) {
        services.recentProjects.remove(project.path)
        refresh()
    }

    fun openProject(path: String, onOpened: (String) -> Unit) {
        if (busy) return
        val normalized = path.normalizePathInput()
        if (normalized.isEmpty()) {
            errorMessage = "工程路径不能为空"
            return
        }
        viewModelScope.launch {
            busy = true
            errorMessage = null
            try {
                val validation = services.repository.validate(normalized)
                if (!validation.usable) {
                    errorMessage = validation.reason ?: "无法打开工程"
                    return@launch
                }
                val title = services.repository.projectDisplayName(normalized)
                services.recentProjects.remember(
                    ProjectInfo(name = title, path = normalized, description = ""),
                )
                refresh()
                onOpened(normalized)
            } catch (error: Throwable) {
                errorMessage = error.message ?: "无法打开工程"
            } finally {
                busy = false
            }
        }
    }

    fun createProject(request: NewProjectRequest, onCreated: (String) -> Unit) {
        if (busy) return
        viewModelScope.launch {
            busy = true
            errorMessage = null
            try {
                val loaded = services.repository.createProject(request)
                val createdPath = loaded.root.toString()
                services.recentProjects.remember(
                    ProjectInfo(
                        name = loaded.project.info.title,
                        path = createdPath,
                        description = loaded.project.info.description,
                    ),
                )
                refresh()
                onCreated(createdPath)
            } catch (error: Throwable) {
                errorMessage = error.message ?: "创建工程失败"
            } finally {
                busy = false
            }
        }
    }

    fun clearError() {
        errorMessage = null
    }

    fun showError(message: String) {
        errorMessage = message
    }
}
