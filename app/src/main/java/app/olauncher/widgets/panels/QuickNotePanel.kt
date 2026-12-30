package app.olauncher.widgets.panels

import android.content.Context
import android.os.Build
import android.text.InputType
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import androidx.appcompat.widget.AppCompatEditText
import androidx.core.widget.TextViewCompat
import androidx.core.widget.doAfterTextChanged
import app.olauncher.R
import app.olauncher.helper.dpToPx
import app.olauncher.widgets.WidgetItemStore

object QuickNotePanel : Panel {
    private const val KEY_TEXT = "text"

    override val id = "quick_note"
    override val title = R.string.panel_quick_note
    override val defaultHeightDp = 160
    override val minHeightDp = 48

    override fun createView(context: Context, settings: PanelSettings): View =
        NoteEditText(context).apply {
            setText(settings[KEY_TEXT] ?: "")
            doAfterTextChanged { settings.put(KEY_TEXT, it.toString()) }
        }

    override fun confirmRemoval(settings: Map<String, String>): Boolean = !settings[KEY_TEXT].isNullOrBlank()

    private class NoteEditText(context: Context) : AppCompatEditText(context) {
        init {
            TextViewCompat.setTextAppearance(this, R.style.TextSmall)
            background = null
            setPadding(24.dpToPx(), 8.dpToPx(), 24.dpToPx(), 8.dpToPx())
            gravity = Gravity.TOP or Gravity.START
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            setHint(R.string.panel_quick_note_hint)
            // The store holds the text; restoring saved state would fight it.
            isSaveEnabled = false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
        }

        // Keeps the page scroll from stealing the drag while a focused note can scroll itself.
        override fun dispatchTouchEvent(event: MotionEvent): Boolean {
            if (event.actionMasked == MotionEvent.ACTION_DOWN && hasFocus() &&
                (canScrollVertically(1) || canScrollVertically(-1))
            ) parent?.requestDisallowInterceptTouchEvent(true)
            return super.dispatchTouchEvent(event)
        }

        override fun onDetachedFromWindow() {
            WidgetItemStore.get(context).flush()
            super.onDetachedFromWindow()
        }
    }
}
