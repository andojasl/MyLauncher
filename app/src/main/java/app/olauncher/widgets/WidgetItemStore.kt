package app.olauncher.widgets

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.core.util.AtomicFile
import app.olauncher.widgets.model.WidgetItem
import app.olauncher.widgets.model.WidgetItems
import app.olauncher.widgets.model.WidgetItemsCodec
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.util.concurrent.Executors

/**
 * Widgets page items, one instance per process. Memory is the source of truth; every change is
 * written to filesDir/widget_items.json on a background thread. Call from the main thread only.
 */
class WidgetItemStore private constructor(context: Context) {

    private val filesDir = context.filesDir
    private val file = AtomicFile(File(filesDir, FILE_NAME))
    private val writer = Executors.newSingleThreadExecutor()
    private val handler = Handler(Looper.getMainLooper())
    private val pendingSave = Runnable { save() }

    /** True when the file existed but could not be read, so items started empty. */
    var loadFailed = false
        private set

    var items: List<WidgetItem> = load()
        private set

    var listener: (() -> Unit)? = null

    fun update(transform: (List<WidgetItem>) -> List<WidgetItem>) {
        items = transform(items)
        listener?.invoke()
        flush()
    }

    /** For typing: no listener call, and the save waits until changes stop for a moment. */
    fun updateSettingsQuietly(id: String, settings: Map<String, String>) {
        items = WidgetItems.updateSettings(items, id, settings)
        handler.removeCallbacks(pendingSave)
        handler.postDelayed(pendingSave, QUIET_SAVE_DELAY_MS)
    }

    fun flush() {
        handler.removeCallbacks(pendingSave)
        save()
    }

    private fun save() {
        val snapshot = items
        writer.execute {
            val text = WidgetItemsCodec.encode(snapshot)
            val stream = try {
                file.startWrite()
            } catch (e: IOException) {
                Log.w(TAG, "Could not open $FILE_NAME for writing", e)
                return@execute
            }
            try {
                stream.write(text.toByteArray(Charsets.UTF_8))
                file.finishWrite(stream)
            } catch (e: IOException) {
                file.failWrite(stream)
                Log.w(TAG, "Could not write $FILE_NAME", e)
            }
        }
    }

    private fun load(): List<WidgetItem> {
        // readFully also recovers from an interrupted write, so it decides whether the file exists.
        val bytes = try {
            file.readFully()
        } catch (_: FileNotFoundException) {
            return emptyList()
        } catch (e: IOException) {
            Log.w(TAG, "Could not read $FILE_NAME", e)
            null
        }
        val decoded = bytes?.let { WidgetItemsCodec.decode(it.toString(Charsets.UTF_8)) }
        if (decoded != null) return decoded
        loadFailed = true
        Log.w(TAG, "$FILE_NAME is unreadable, keeping a copy as $CORRUPT_FILE_NAME and starting empty")
        try {
            File(filesDir, CORRUPT_FILE_NAME).writeBytes(bytes ?: file.baseFile.readBytes())
        } catch (e: IOException) {
            Log.w(TAG, "Could not keep a copy of $FILE_NAME", e)
        }
        return emptyList()
    }

    companion object {
        private const val TAG = "WidgetItemStore"
        private const val FILE_NAME = "widget_items.json"
        private const val CORRUPT_FILE_NAME = "widget_items.corrupt.json"
        private const val QUIET_SAVE_DELAY_MS = 500L

        @Volatile
        private var instance: WidgetItemStore? = null

        fun get(context: Context): WidgetItemStore =
            instance ?: synchronized(this) {
                instance ?: WidgetItemStore(context.applicationContext).also { instance = it }
            }
    }
}
