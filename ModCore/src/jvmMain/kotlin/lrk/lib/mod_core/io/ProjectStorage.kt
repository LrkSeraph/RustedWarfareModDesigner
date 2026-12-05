package lrk.lib.mod_core.io

import lrk.lib.mod_core.model.ProjectIssue
import lrk.lib.mod_core.model.ProjectPath
import java.io.IOException
import java.nio.charset.StandardCharsets
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption
import java.util.UUID

/** Thrown when a project cannot be written or packaged without losing data. */
class ProjectPersistenceException(
    message: String,
    val issues: List<ProjectIssue> = emptyList(),
) : IOException(message)

/**
 * Filesystem helpers for one project root.
 *
 * Every path argument is a validated [ProjectPath]; [resolve] additionally checks
 * that the resolved path stays below the root, so a malformed path can never
 * escape the project.
 */
object ProjectStorage {
    fun resolve(root: Path, path: ProjectPath): Path {
        val absoluteRoot = root.toAbsolutePath().normalize()
        val target = absoluteRoot.resolve(path.value).normalize()
        if (!target.startsWith(absoluteRoot)) {
            throw ProjectPersistenceException("path escapes project root: ${path.value}")
        }
        return target
    }

    fun exists(root: Path, path: ProjectPath): Boolean {
        return Files.exists(resolve(root, path))
    }

    fun readText(root: Path, path: ProjectPath): String {
        return Files.readString(resolve(root, path), StandardCharsets.UTF_8)
    }

    fun readBytes(root: Path, path: ProjectPath): ByteArray {
        return Files.readAllBytes(resolve(root, path))
    }

    fun writeText(root: Path, path: ProjectPath, content: String) {
        writeBytes(root, path, content.toByteArray(StandardCharsets.UTF_8))
    }

    fun writeBytes(root: Path, path: ProjectPath, bytes: ByteArray) {
        val target = resolve(root, path)
        target.parent?.let { Files.createDirectories(it) }
        writeAtomic(target, bytes)
    }

    /** Writes [bytes] to [target] through a same-directory temporary file. */
    fun writeAtomic(target: Path, bytes: ByteArray) {
        val parent = target.parent
            ?: throw ProjectPersistenceException("target has no parent: $target")
        Files.createDirectories(parent)
        val temp = parent.resolve(".${target.fileName}.tmp-${UUID.randomUUID()}")
        try {
            Files.write(
                temp,
                bytes,
                StandardOpenOption.CREATE_NEW,
                StandardOpenOption.WRITE,
            )
            moveReplacing(temp, target)
        } finally {
            Files.deleteIfExists(temp)
        }
    }

    fun createDirectory(root: Path, path: ProjectPath) {
        Files.createDirectories(resolve(root, path))
    }

    fun move(root: Path, from: ProjectPath, to: ProjectPath) {
        val source = resolve(root, from)
        val target = resolve(root, to)
        if (!Files.exists(source)) {
            throw ProjectPersistenceException("source does not exist: ${from.value}")
        }
        if (Files.exists(target)) {
            if (!isCaseOnlyRename(source, target)) {
                throw ProjectPersistenceException("target already exists: ${to.value}")
            }
            moveCaseOnly(source, target)
            return
        }
        target.parent?.let { Files.createDirectories(it) }
        movePath(source, target)
    }

    /**
     * Windows treats `Foo` and `foo` as the same path, so a case-only rename
     * looks like "target already exists". Move through a temporary sibling to
     * let the filesystem record the new spelling.
     */
    private fun moveCaseOnly(source: Path, target: Path) {
        val parent = source.parent
            ?: throw ProjectPersistenceException("source has no parent: $source")
        val temp = parent.resolve(".${source.fileName}.rename-${UUID.randomUUID()}")
        try {
            movePath(source, temp)
            try {
                moveReplacing(temp, target)
            } catch (error: Exception) {
                // Best effort: leave the project usable under its old name.
                try {
                    movePath(temp, source)
                } catch (_: Exception) {
                    // Keep the original failure.
                }
                throw error
            }
        } finally {
            Files.deleteIfExists(temp)
        }
    }

    private fun isCaseOnlyRename(source: Path, target: Path): Boolean {
        val sourceText = source.toAbsolutePath().normalize().toString()
        val targetText = target.toAbsolutePath().normalize().toString()
        if (sourceText == targetText) return false
        if (!sourceText.equals(targetText, ignoreCase = true)) return false
        return try {
            Files.isSameFile(source, target)
        } catch (_: Exception) {
            false
        }
    }

    private fun movePath(source: Path, target: Path) {
        try {
            Files.move(source, target, StandardCopyOption.ATOMIC_MOVE)
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(source, target)
        }
    }

    /**
     * Moves a file or directory to a sibling `.removed` name instead of deleting
     * it permanently. Returns the backup path.
     */
    fun backup(root: Path, path: ProjectPath): ProjectPath {
        val source = resolve(root, path)
        if (!Files.exists(source)) {
            throw ProjectPersistenceException("source does not exist: ${path.value}")
        }
        val parent = path.parent
        val name = path.name
        var candidateName = "$name.removed"
        var index = 2
        while (true) {
            val candidate = if (parent == null || parent.isRoot) candidateName else "${parent.value}/$candidateName"
            if (!Files.exists(resolve(root, ProjectPath.require(candidate)))) {
                val backup = ProjectPath.require(candidate)
                move(root, path, backup)
                return backup
            }
            candidateName = "$name.removed.$index"
            index++
        }
    }

    fun ensureProjectLayout(root: Path) {
        Files.createDirectories(root)
        listOf("units", "images", "audio").forEach { name ->
            Files.createDirectories(root.resolve(name))
        }
    }

    private fun moveReplacing(source: Path, target: Path) {
        try {
            Files.move(
                source,
                target,
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE,
            )
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING)
        }
    }
}
