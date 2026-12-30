package app.olauncher.widgets.model

sealed class WidgetItem {
    /** Stable UUID string, never reused. */
    abstract val id: String
    abstract val heightDp: Int
    abstract fun withHeight(heightDp: Int): WidgetItem
}

data class PanelItem(
    override val id: String,
    override val heightDp: Int,
    val panelType: String,
    val settings: Map<String, String> = emptyMap(),
) : WidgetItem() {
    override fun withHeight(heightDp: Int) = copy(heightDp = heightDp)
}

data class AppWidgetItem(
    override val id: String,
    override val heightDp: Int,
    val appWidgetId: Int,
    /** ComponentName.flattenToString() of the widget provider. */
    val provider: String,
) : WidgetItem() {
    override fun withHeight(heightDp: Int) = copy(heightDp = heightDp)
}
