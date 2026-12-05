package lrk.app.rw.mod.designer.types

import kotlinx.serialization.Serializable

@Serializable
data class ProjectInfo(val name: String, val path: String, val description: String) {

    companion object {
        val EMPTY_PROJECT_INFO = ProjectInfo("", "", "")
    }

    fun isEmpty(): Boolean {
        return name.trim().isEmpty() || path.trim().isEmpty()
    }

    fun isNotEmpty(): Boolean = !isEmpty()
}
