package app.olauncher.pages

import org.junit.Assert.assertEquals
import org.junit.Test

class PageTest {

    private val withWidgets = Page.visible(PageSettings(widgetsPage = true))
    private val withoutWidgets = Page.visible(PageSettings(widgetsPage = false))

    @Test
    fun widgetsOnShowsWidgetsLeftOfHome() {
        assertEquals(listOf(Page.WIDGETS, Page.HOME), withWidgets)
    }

    @Test
    fun widgetsOffShowsOnlyHome() {
        assertEquals(listOf(Page.HOME), withoutWidgets)
    }

    @Test
    fun homeIsShownExactlyOnceAndIsDefault() {
        assertEquals(1, withWidgets.count { it == Page.HOME })
        assertEquals(1, withoutWidgets.count { it == Page.HOME })
        assertEquals(Page.HOME, Page.DEFAULT)
    }

    @Test
    fun itemIdsAreUniqueAndHomeIdIsStable() {
        assertEquals(Page.entries.size, Page.entries.map { it.itemId }.toSet().size)
        val homeId = { pages: List<Page> -> pages.single { it == Page.HOME }.itemId }
        assertEquals(homeId(withWidgets), homeId(withoutWidgets))
    }
}
