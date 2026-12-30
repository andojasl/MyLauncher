package app.olauncher.widgets.hosted

import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.TypedValue
import android.view.LayoutInflater
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.view.isEmpty
import androidx.core.view.isVisible
import androidx.core.widget.TextViewCompat
import app.olauncher.R
import app.olauncher.databinding.ItemWidgetProviderBinding
import app.olauncher.helper.createDialog
import app.olauncher.helper.dpToPx
import app.olauncher.helper.getColorFromAttr
import app.olauncher.widgets.model.ProviderEntry
import app.olauncher.widgets.model.ProviderFilter
import app.olauncher.widgets.model.ProviderGroup
import app.olauncher.widgets.model.ProviderGrouping

/** Dialog listing installed widget providers by app; tapping an app shows its widgets. */
object WidgetPicker {

    fun show(context: Context, onPick: (AppWidgetProviderInfo) -> Unit) {
        val groups = load(context)
        lateinit var dismiss: () -> Unit
        val dialog = context.createDialog(
            title = R.string.widgets_add_widget,
            action = R.string.close,
            content = { container ->
                val list = LinearLayout(container.context).apply {
                    orientation = LinearLayout.VERTICAL
                    if (groups.isEmpty()) {
                        addView(TextView(context).apply {
                            TextViewCompat.setTextAppearance(this, R.style.TextSmall)
                            setPadding(0, 20.dpToPx(), 0, 12.dpToPx())
                            setText(R.string.widgets_no_providers)
                        })
                    }
                    val expanded = mutableListOf<LinearLayout>()
                    groups.forEach { group ->
                        val widgets = LinearLayout(context).apply {
                            orientation = LinearLayout.VERTICAL
                            isVisible = false
                        }
                        addView(appRow(context, group.appLabel) {
                            val open = !widgets.isVisible
                            expanded.forEach { it.isVisible = false }
                            expanded.clear()
                            if (open) {
                                if (widgets.isEmpty()) fillWidgets(widgets, group) { info ->
                                    dismiss()
                                    onPick(info)
                                }
                                widgets.isVisible = true
                                expanded += widgets
                            }
                        })
                        addView(widgets)
                    }
                }
                CappedScrollView(container.context, (context.resources.displayMetrics.heightPixels * 0.7f).toInt()).apply {
                    addView(list)
                }
            },
        )
        dismiss = dialog::dismiss
        dialog.showRespectingStatusBar()
    }

    private fun load(context: Context): List<ProviderGroup<AppWidgetProviderInfo>> {
        val pm = context.packageManager
        val sdk = Build.VERSION.SDK_INT
        val providers = runCatching { WidgetHost.get(context).manager.installedProviders }.getOrDefault(emptyList())
        val pickable = providers.filter { info ->
            val features = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.widgetFeatures else 0
            ProviderFilter.isPickable(info.widgetCategory, features, info.provider.packageName, context.packageName, sdk)
        }
        val appLabels = HashMap<String, String>()
        val entries = pickable.map { info ->
            val pkg = info.provider.packageName
            ProviderEntry(
                packageName = pkg,
                appLabel = appLabels.getOrPut(pkg) { appLabel(info, pm) },
                widgetLabel = info.loadLabel(pm).orEmpty(),
                value = info,
            )
        }
        return ProviderGrouping.group(entries)
    }

    private fun appLabel(info: AppWidgetProviderInfo, pm: PackageManager): String {
        val app = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) info.activityInfo.applicationInfo
        else runCatching { pm.getApplicationInfo(info.provider.packageName, 0) }.getOrNull()
        return app?.loadLabel(pm)?.toString() ?: info.provider.packageName
    }

    private fun appRow(context: Context, label: String, onClick: () -> Unit) = TextView(context).apply {
        TextViewCompat.setTextAppearance(this, R.style.TextLarge)
        setTextColor(context.getColorFromAttr(R.attr.primaryColor))
        setPadding(0, 12.dpToPx(), 0, 12.dpToPx())
        minHeight = 48.dpToPx()
        setBackgroundResource(context.getAttrResource(android.R.attr.selectableItemBackground))
        text = label
        setOnClickListener { onClick() }
    }

    private fun fillWidgets(
        parent: LinearLayout,
        group: ProviderGroup<AppWidgetProviderInfo>,
        onPick: (AppWidgetProviderInfo) -> Unit,
    ) {
        val context = parent.context
        val density = context.resources.displayMetrics.densityDpi
        val inflater = LayoutInflater.from(context)
        group.entries.forEach { entry ->
            val info = entry.value
            val b = ItemWidgetProviderBinding.inflate(inflater, parent, false)
            b.label.text = entry.widgetLabel
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val description = info.loadDescription(context)
                b.description.text = description
                b.description.isVisible = description != null
            }
            val preview = runCatching { info.loadPreviewImage(context, density) }.getOrNull()
            if (preview != null) {
                b.preview.setImageDrawable(preview)
            } else {
                b.preview.layoutParams = b.preview.layoutParams.apply {
                    width = 48.dpToPx()
                    height = 48.dpToPx()
                }
                b.preview.setImageDrawable(runCatching { info.loadIcon(context, density) }.getOrNull())
            }
            b.root.setOnClickListener { onPick(info) }
            parent.addView(b.root)
        }
    }

    /**
     * With the status bar hidden, a dialog as tall as the screen takes touches one status bar
     * height below where it draws them. Keeping the list shorter keeps the dialog off that limit.
     */
    private class CappedScrollView(context: Context, private val maxHeightPx: Int) : ScrollView(context) {
        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val size = MeasureSpec.getSize(heightMeasureSpec)
            val cap = if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.UNSPECIFIED) maxHeightPx else minOf(size, maxHeightPx)
            super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(cap, MeasureSpec.AT_MOST))
        }
    }

    private fun Context.getAttrResource(attr: Int): Int {
        val value = TypedValue()
        theme.resolveAttribute(attr, value, true)
        return value.resourceId
    }
}
