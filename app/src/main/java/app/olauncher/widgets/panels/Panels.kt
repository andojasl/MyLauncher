package app.olauncher.widgets.panels

object Panels {
    // One line per panel; order = order in the Add menu.
    val all: List<Panel> = listOf(QuickNotePanel, DateBatteryPanel, SpendingPanel)

    fun find(id: String): Panel? = all.firstOrNull { it.id == id }
}
