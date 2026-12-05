package lrk.app.rw.mod.designer.model

import lrk.lib.mod_core.file.ProjectFileClassifier
import lrk.lib.mod_core.model.ModProject
import lrk.lib.mod_core.model.ProjectEntry
import lrk.lib.mod_core.model.ProjectPath

/**
 * Builds the file tree from the immutable project index.
 *
 * The tree is a projection of [ModProject.entries] and
 * [ModProject.emptyDirectories]; it never scans the disk. A unit that failed to
 * parse is shown as an `unloaded` unit so it can be opened as raw text.
 */
object ProjectTreeBuilder {
    fun build(project: ModProject): List<FileNode> {
        val children = mutableMapOf<ProjectPath, MutableList<FileNode>>()

        project.entries.forEach { (path, entry) ->
            val parent = path.parent ?: ProjectPath.ROOT
            val node = when (entry) {
                is ProjectEntry.Unit -> FileNode(
                    name = path.name,
                    path = path,
                    isDirectory = false,
                    kind = ProjectFileClassifier.classify(path),
                )

                is ProjectEntry.UnloadedUnit -> FileNode(
                    name = path.name,
                    path = path,
                    isDirectory = false,
                    kind = ProjectFileClassifier.classify(path),
                    unloaded = true,
                )

                ProjectEntry.File -> FileNode(
                    name = path.name,
                    path = path,
                    isDirectory = false,
                    kind = ProjectFileClassifier.classify(path),
                )
            }
            children.getOrPut(parent) { mutableListOf() } += node
        }

        project.directories
            .sortedByDescending { depth(it) }
            .forEach { directory ->
                val parent = directory.parent ?: ProjectPath.ROOT
                val node = FileNode(
                    name = directory.name,
                    path = directory,
                    isDirectory = true,
                    children = sortNodes(children[directory].orEmpty(), directory),
                )
                children.getOrPut(parent) { mutableListOf() } += node
            }

        return sortNodes(children[ProjectPath.ROOT].orEmpty(), ProjectPath.ROOT)
    }

    private fun sortNodes(nodes: List<FileNode>, parent: ProjectPath): List<FileNode> {
        return nodes.sortedWith(
            compareBy<FileNode> { sortRank(it, parent) }
                .thenBy { it.name.lowercase() },
        )
    }

    private fun sortRank(node: FileNode, parent: ProjectPath): Int {
        if (parent.isRoot) {
            if (node.isDirectory && node.name.equals("units", ignoreCase = true)) return 0
            if (node.isDirectory) return 1
            if (node.name.equals("mod-info.txt", ignoreCase = true)) return 2
            if (node.name.equals("README.md", ignoreCase = true)) return 3
            return 4
        }
        return if (node.isDirectory) 1 else 4
    }

    private fun depth(path: ProjectPath): Int = path.value.count { it == '/' }
}
