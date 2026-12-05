package lrk.lib.mod_core.archive

import java.io.BufferedOutputStream
import java.io.Closeable
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import lrk.lib.mod_core.util.FileNameRules

data class ArchiveEntry(
    val path: String,
    val size: Long
)

class ArchiveException(message: String, cause: Throwable? = null) : IOException(message, cause)

/**
 * Random-access reader for either a directory tree or a `.rwmod` zip archive.
 *
 * Entry paths are normalized to relative, forward-slash paths and are always
 * validated before data is opened; `..` escapes and absolute paths are rejected.
 */
interface ModArchiveReader : Closeable {
    val displayName: String
    val entries: List<ArchiveEntry>

    /** Non-fatal issues discovered while opening the source (for example symlinks). */
    val warnings: List<String>

    fun openStream(path: String): InputStream
    fun readBytes(path: String): ByteArray
}

interface ModArchiveWriter : Closeable {
    fun ensureDirectory(path: String)
    fun write(path: String, bytes: ByteArray)
    fun write(path: String, input: InputStream)
}

object ModArchives {
    fun isRwmod(path: Path): Boolean {
        return path.fileName?.toString()?.lowercase(Locale.ROOT)?.endsWith(".rwmod") == true
    }

    fun openReader(path: Path): ModArchiveReader {
        val absolute = path.toAbsolutePath().normalize()
        if (!Files.exists(absolute)) {
            throw ArchiveException("source does not exist: $absolute")
        }
        if (Files.isDirectory(absolute)) {
            return DirectoryArchiveReader(absolute)
        }
        if (!isRwmod(absolute)) {
            throw ArchiveException("source must be a directory or a .rwmod archive: $absolute")
        }
        return ZipArchiveReader(absolute)
    }

    fun openWriter(path: Path): ModArchiveWriter {
        val absolute = path.toAbsolutePath().normalize()
        val parent = absolute.parent
        if (parent == null || !Files.isDirectory(parent)) {
            throw ArchiveException("target parent directory does not exist: $parent")
        }
        return if (isRwmod(absolute)) {
            ZipArchiveWriter(absolute)
        } else {
            if (Files.exists(absolute) && !Files.isDirectory(absolute)) {
                throw ArchiveException("directory target exists and is not a directory: $absolute")
            }
            DirectoryArchiveWriter(absolute)
        }
    }
}

internal class DirectoryArchiveReader(private val root: Path) : ModArchiveReader {
    override val displayName: String = root.toString()
    override val entries: List<ArchiveEntry>
    override val warnings: List<String>

    init {
        val found = mutableListOf<ArchiveEntry>()
        val skipped = mutableListOf<String>()
        Files.walk(root).use { stream ->
            stream.forEach { path ->
                if (path == root) return@forEach
                if (Files.isSymbolicLink(path)) {
                    skipped += root.relativize(path).toString().replace('\\', '/')
                    return@forEach
                }
                if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) return@forEach
                val relative = root.relativize(path).toString().replace('\\', '/')
                val normalized = normalizeArchivePath(relative)
                    ?: throw ArchiveException("unsafe path in source directory: $relative")
                found += ArchiveEntry(normalized, Files.size(path))
            }
        }
        entries = found.sortedBy { it.path }
        warnings = skipped.sorted()
    }

    override fun openStream(path: String): InputStream {
        return Files.newInputStream(resolve(path), StandardOpenOption.READ)
    }

    override fun readBytes(path: String): ByteArray {
        return Files.readAllBytes(resolve(path))
    }

    override fun close() {
        // Directory handles are opened per call.
    }

    private fun resolve(path: String): Path {
        val normalized = normalizeArchivePath(path)
            ?: throw ArchiveException("unsafe archive path: $path")
        val candidate = root.resolve(normalized).normalize()
        if (!candidate.startsWith(root)) {
            throw ArchiveException("path escapes source root: $path")
        }
        return candidate
    }
}

internal class ZipArchiveReader(private val archive: Path) : ModArchiveReader {
    private val zipFile: ZipFile
    private val byPath: Map<String, ZipEntry>
    override val displayName: String = archive.toString()
    override val entries: List<ArchiveEntry>
    override val warnings: List<String> = emptyList()

    init {
        zipFile = try {
            ZipFile(archive.toFile())
        } catch (e: IOException) {
            throw ArchiveException("cannot open .rwmod archive: $archive", e)
        }
        try {
            val map = LinkedHashMap<String, ZipEntry>()
            zipFile.entries().asSequence().forEach { entry ->
                if (entry.isDirectory) return@forEach
                val normalized = normalizeArchivePath(entry.name)
                    ?: throw ArchiveException("unsafe entry in .rwmod archive: ${entry.name}")
                if (map.put(normalized, entry) != null) {
                    throw ArchiveException("duplicate entry in .rwmod archive: $normalized")
                }
            }
            byPath = map
            entries = map.map { (path, entry) -> ArchiveEntry(path, entry.size) }.sortedBy { it.path }
        } catch (e: Exception) {
            zipFile.close()
            throw e
        }
    }

    override fun openStream(path: String): InputStream {
        val normalized = normalizeArchivePath(path)
            ?: throw ArchiveException("unsafe archive path: $path")
        val entry = byPath[normalized]
            ?: throw ArchiveException("entry not found in .rwmod archive: $normalized")
        return zipFile.getInputStream(entry)
    }

    override fun readBytes(path: String): ByteArray {
        return openStream(path).use { it.readBytes() }
    }

    override fun close() {
        zipFile.close()
    }
}

internal class DirectoryArchiveWriter(private val root: Path) : ModArchiveWriter {
    init {
        Files.createDirectories(root)
    }

    override fun write(path: String, bytes: ByteArray) {
        val destination = resolve(path)
        Files.createDirectories(destination.parent)
        Files.write(destination, bytes)
    }

    override fun write(path: String, input: InputStream) {
        val destination = resolve(path)
        Files.createDirectories(destination.parent)
        Files.copy(input, destination, StandardCopyOption.REPLACE_EXISTING)
    }

    override fun ensureDirectory(path: String) {
        Files.createDirectories(resolve(path))
    }

    override fun close() {
        // Nothing to flush.
    }

    private fun resolve(path: String): Path {
        val normalized = normalizeArchivePath(path)
            ?: throw ArchiveException("unsafe archive path: $path")
        val candidate = root.resolve(normalized).normalize()
        if (!candidate.startsWith(root)) {
            throw ArchiveException("path escapes target root: $path")
        }
        return candidate
    }
}

internal class ZipArchiveWriter(private val archive: Path) : ModArchiveWriter {
    private val output = ZipOutputStream(BufferedOutputStream(Files.newOutputStream(archive)))
    private val written = mutableSetOf<String>()
    private var closed = false

    override fun ensureDirectory(path: String) {
        if (closed) throw ArchiveException("writer is already closed")
        val normalized = normalizeArchivePath(path)
            ?: throw ArchiveException("unsafe archive path: $path")
        if (written.add("$normalized/")) {
            output.putNextEntry(ZipEntry("$normalized/"))
            output.closeEntry()
        }
    }

    override fun write(path: String, bytes: ByteArray) {
        val entry = newEntry(path)
        output.putNextEntry(entry)
        output.write(bytes)
        output.closeEntry()
    }

    override fun write(path: String, input: InputStream) {
        val entry = newEntry(path)
        output.putNextEntry(entry)
        input.copyTo(output)
        output.closeEntry()
    }

    override fun close() {
        if (closed) return
        closed = true
        output.finish()
        output.close()
    }

    private fun newEntry(path: String): ZipEntry {
        if (closed) throw ArchiveException("writer is already closed")
        val normalized = normalizeArchivePath(path)
            ?: throw ArchiveException("unsafe archive path: $path")
        if (!written.add(normalized)) {
            throw ArchiveException("duplicate archive entry: $normalized")
        }
        return ZipEntry(normalized)
    }
}

/**
 * Normalizes an archive path. Returns null for empty, absolute, drive-letter,
 * root-escaping, or Windows-unsafe segments (reserved names, trailing dots or
 * spaces). `a/../b` is accepted as `b`; `../b` is rejected.
 */
fun normalizeArchivePath(raw: String): String? {
    val value = raw.replace('\\', '/')
    if (value.isEmpty() || value.contains('\u0000') || value.startsWith("/") || DRIVE_LETTER.matches(value)) return null
    val parts = ArrayDeque<String>()
    value.split('/').forEach { part ->
        when (part) {
            "", "." -> Unit
            ".." -> {
                if (parts.isEmpty()) return null
                parts.removeLast()
            }

            else -> {
                if (!FileNameRules.isPortableSegment(part)) return null
                parts.addLast(part)
            }
        }
    }
    if (parts.isEmpty()) return null
    return parts.joinToString("/")
}

private val DRIVE_LETTER = Regex("^[A-Za-z]:.*")
