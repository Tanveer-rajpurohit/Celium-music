package app.celium.music.desktop

import app.celium.music.data.FilePorter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.awt.FileDialog
import java.io.File
import javax.swing.SwingUtilities

/** Backup files through the system Save / Open dialog. */
class DialogFilePorter : FilePorter {
    private fun ask(title: String, mode: Int, name: String? = null): File? {
        var chosen: File? = null
        SwingUtilities.invokeAndWait {
            val d = FileDialog(null as java.awt.Frame?, title, mode)
            name?.let { d.file = it }
            d.isVisible = true
            chosen = d.file?.let { File(d.directory, it) }
        }
        return chosen
    }

    override suspend fun save(suggestedName: String, text: String): String? = withContext(Dispatchers.IO) {
        val f = ask("Save Sona backup", FileDialog.SAVE, suggestedName) ?: return@withContext null
        f.writeText(text)
        f.absolutePath
    }

    override suspend fun open(): String? = withContext(Dispatchers.IO) { ask("Open Sona backup", FileDialog.LOAD)?.readText() }
}
