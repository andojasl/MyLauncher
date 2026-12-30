package app.olauncher.widgets.panels

import android.content.Context
import android.view.View
import androidx.annotation.StringRes
import app.olauncher.widgets.model.WidgetItems

interface Panel {
    /** Persisted as panelType; never rename. */
    val id: String
    @get:StringRes val title: Int
    val defaultHeightDp: Int
    val minHeightDp: Int get() = WidgetItems.MIN_HEIGHT_DP
    fun createView(context: Context, settings: PanelSettings): View

    /** Optional settings UI, opened from edit mode. onSave persists and rebuilds the panel's view. */
    val hasSettings: Boolean get() = false
    fun showSettings(anchor: View, current: Map<String, String>, onSave: (Map<String, String>) -> Unit) {}

    /** True when removing loses something the user typed; edit mode then asks first. */
    fun confirmRemoval(settings: Map<String, String>): Boolean = false
}

class PanelSettings(initial: Map<String, String>, private val save: (Map<String, String>) -> Unit) {
    var values = initial
        private set

    operator fun get(key: String) = values[key]

    fun put(key: String, value: String) {
        values = values + (key to value)
        save(values)
    }
}
