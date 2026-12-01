package app.celium.music.android

import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import app.celium.music.data.FilePorter
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Backup files through the system file picker (Storage Access Framework; no storage permission). Create in onCreate. */
class ActivityFilePorter(private val activity: ComponentActivity) : FilePorter {
    private var pendingSave: CompletableDeferred<Uri?>? = null
    private var pendingOpen: CompletableDeferred<Uri?>? = null
    private val create = activity.registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { pendingSave?.complete(it) }
    private val pick = activity.registerForActivityResult(ActivityResultContracts.OpenDocument()) { pendingOpen?.complete(it) }

    override suspend fun save(suggestedName: String, text: String): String? {
        val result = CompletableDeferred<Uri?>().also { pendingSave = it }
        withContext(Dispatchers.Main) { create.launch(suggestedName) }
        val uri = result.await() ?: return null
        withContext(Dispatchers.IO) { activity.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray()) } ?: error("Can't write there") }
        return suggestedName
    }

    override suspend fun open(): String? {
        val result = CompletableDeferred<Uri?>().also { pendingOpen = it }
        withContext(Dispatchers.Main) { pick.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }
        val uri = result.await() ?: return null
        return withContext(Dispatchers.IO) { activity.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() } }
    }
}
