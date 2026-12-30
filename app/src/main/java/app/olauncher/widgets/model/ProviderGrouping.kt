package app.olauncher.widgets.model

import java.text.Collator

object ProviderFilter {
    // Same values as AppWidgetProviderInfo's constants, kept here so this stays plain JVM code.
    const val CATEGORY_HOME_SCREEN = 1
    const val FEATURE_HIDE_FROM_PICKER = 2
    private const val API_P = 28

    fun isPickable(category: Int, features: Int, packageName: String, ownPackage: String, sdk: Int): Boolean {
        if (category and CATEGORY_HOME_SCREEN == 0) return false
        if (sdk >= API_P && features and FEATURE_HIDE_FROM_PICKER != 0) return false
        return packageName != ownPackage
    }
}

data class ProviderEntry<T>(val packageName: String, val appLabel: String, val widgetLabel: String, val value: T)

data class ProviderGroup<T>(val packageName: String, val appLabel: String, val entries: List<ProviderEntry<T>>)

object ProviderGrouping {

    fun <T> group(entries: List<ProviderEntry<T>>, collator: Collator = Collator.getInstance()): List<ProviderGroup<T>> =
        entries.groupBy { it.packageName }
            .map { (pkg, list) ->
                ProviderGroup(pkg, list.first().appLabel, list.sortedWith { a, b -> collator.compare(a.widgetLabel, b.widgetLabel) })
            }
            .sortedWith { a, b ->
                collator.compare(a.appLabel, b.appLabel).takeIf { it != 0 } ?: a.packageName.compareTo(b.packageName)
            }
}
