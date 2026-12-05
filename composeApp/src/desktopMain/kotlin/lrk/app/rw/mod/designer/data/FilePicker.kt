package lrk.app.rw.mod.designer.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.swing.Swing
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.file.Path
import javax.swing.JFileChooser
import javax.swing.filechooser.FileNameExtensionFilter

/**
 * Platform file chooser boundary.
 *
 * The ViewModels never call Swing directly, so a future Android/iOS target can
 * provide its own implementation.
 */
interface FilePicker {
    suspend fun pickDirectory(title: String, initialPath: String? = null): Path?

    suspend fun pickFile(
        title: String,
        extensions: Set<String>,
        initialPath: String? = null,
    ): Path?

    suspend fun pickSaveFile(
        title: String,
        defaultFileName: String,
        extension: String,
        initialPath: String? = null,
    ): Path?
}

/** Desktop implementation using a Swing `JFileChooser` on the EDT. */
class SwingFilePicker : FilePicker {
    override suspend fun pickDirectory(title: String, initialPath: String?): Path? =
        withContext(Dispatchers.Swing) {
            val chooser = chooser(title, initialPath).apply {
                fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
                isAcceptAllFileFilterUsed = false
            }
            chooser.showOpenDialog(null)
                .takeIf { it == JFileChooser.APPROVE_OPTION }
                ?.let { chooser.selectedFile?.toPath() }
        }

    override suspend fun pickFile(
        title: String,
        extensions: Set<String>,
        initialPath: String?,
    ): Path? = withContext(Dispatchers.Swing) {
        val chooser = chooser(title, initialPath).apply {
            fileSelectionMode = JFileChooser.FILES_ONLY
            if (extensions.isNotEmpty()) {
                fileFilter = FileNameExtensionFilter(extensions.joinToString(", "), *extensions.toTypedArray())
            }
        }
        chooser.showOpenDialog(null)
            .takeIf { it == JFileChooser.APPROVE_OPTION }
            ?.let { chooser.selectedFile?.toPath() }
    }

    override suspend fun pickSaveFile(
        title: String,
        defaultFileName: String,
        extension: String,
        initialPath: String?,
    ): Path? = withContext(Dispatchers.Swing) {
        val chooser = chooser(title, initialPath).apply {
            fileSelectionMode = JFileChooser.FILES_ONLY
            selectedFile = File(initialPath ?: ".", defaultFileName)
        }
        chooser.showSaveDialog(null)
            .takeIf { it == JFileChooser.APPROVE_OPTION }
            ?.let { chooser.selectedFile?.toPath() }
            ?.let { path ->
                if (path.fileName.toString().endsWith(".$extension", ignoreCase = true)) {
                    path
                } else {
                    path.resolveSibling("${path.fileName}.$extension")
                }
            }
    }

    private fun chooser(title: String, initialPath: String?): JFileChooser {
        val chooser = JFileChooser()
        chooser.dialogTitle = title
        initialPath?.takeIf { it.isNotBlank() }?.let { initial ->
            val file = File(initial)
            chooser.currentDirectory = if (file.isDirectory) file else file.parentFile ?: File(".")
        }
        return chooser
    }
}
