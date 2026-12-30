package app.olauncher.widgets.panels

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.view.Gravity
import android.view.View
import androidx.appcompat.widget.AppCompatTextView
import androidx.core.content.getSystemService
import androidx.core.widget.TextViewCompat
import app.olauncher.R
import app.olauncher.helper.dpToPx
import app.olauncher.helper.showPopupMenu
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object DateBatteryPanel : Panel {
    private const val KEY_BATTERY = "battery"
    private const val ON = "on"
    private const val OFF = "off"

    override val id = "date_battery"
    override val title = R.string.panel_date_battery
    override val defaultHeightDp = 72
    override val hasSettings = true

    override fun createView(context: Context, settings: PanelSettings): View =
        DateBatteryView(context, showBattery = settings[KEY_BATTERY] != OFF)

    override fun showSettings(anchor: View, current: Map<String, String>, onSave: (Map<String, String>) -> Unit) {
        val showing = current[KEY_BATTERY] != OFF
        anchor.showPopupMenu(
            configure = { menu ->
                menu.add(if (showing) R.string.panel_hide_battery else R.string.panel_show_battery)
            },
            onItemClick = { onSave(current + (KEY_BATTERY to if (showing) OFF else ON)) },
        )
    }

    private class DateBatteryView(context: Context, private val showBattery: Boolean) : AppCompatTextView(context) {
        private val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = refresh()
        }

        init {
            TextViewCompat.setTextAppearance(this, R.style.TextLarge)
            setPadding(24.dpToPx(), 0, 24.dpToPx(), 0)
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            isSingleLine = true
        }

        // Same date and battery text as HomeFragment.populateDateTime.
        fun refresh() {
            var text = SimpleDateFormat("EEE, d MMM", Locale.getDefault()).format(Date())
            if (showBattery) {
                val level = context.getSystemService<BatteryManager>()
                    ?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: 0
                if (level > 0) text = context.getString(R.string.day_battery, text, level)
            }
            setText(text.replace(".,", ","))
        }

        override fun onAttachedToWindow() {
            super.onAttachedToWindow()
            refresh()
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_TIME_TICK)
                addAction(Intent.ACTION_TIME_CHANGED)
                addAction(Intent.ACTION_TIMEZONE_CHANGED)
                addAction(Intent.ACTION_BATTERY_CHANGED)
            }
            context.registerReceiver(receiver, filter)
        }

        override fun onDetachedFromWindow() {
            context.unregisterReceiver(receiver)
            super.onDetachedFromWindow()
        }

        override fun onVisibilityAggregated(isVisible: Boolean) {
            super.onVisibilityAggregated(isVisible)
            if (isVisible) refresh()
        }
    }
}
