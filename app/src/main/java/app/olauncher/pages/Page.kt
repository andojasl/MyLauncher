package app.olauncher.pages

import androidx.fragment.app.Fragment
import app.olauncher.ui.HomeFragment
import app.olauncher.widgets.WidgetsFragment

data class PageSettings(val widgetsPage: Boolean)

// Declaration order is the on-screen order, left to right. A new page is one new entry.
enum class Page(val isShown: (PageSettings) -> Boolean, val newFragment: () -> Fragment) {
    WIDGETS({ it.widgetsPage }, ::WidgetsFragment),
    HOME({ true }, ::HomeFragment);

    // Restored fragments are matched to pages by this id, not by position.
    val itemId: Long get() = ordinal.toLong()

    companion object {
        val DEFAULT = HOME
        fun visible(settings: PageSettings): List<Page> = entries.filter { it.isShown(settings) }
    }
}
