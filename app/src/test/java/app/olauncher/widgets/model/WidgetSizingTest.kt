package app.olauncher.widgets.model

import org.junit.Assert.assertEquals
import org.junit.Test

class WidgetSizingTest {

    private fun size(
        minHeight: Int = 110,
        minResize: Int = 0,
        maxResize: Int = 0,
        targetCells: Int = 0,
        resizes: Boolean = true,
    ) = ProviderSize(minHeight, minResize, maxResize, targetCells, resizes)

    @Test
    fun `default equals min height`() {
        assertEquals(110, WidgetSizing.defaultDp(size(), 800))
    }

    @Test
    fun `target cell height formula`() {
        assertEquals(250, WidgetSizing.defaultDp(size(minHeight = 40, targetCells = 4), 800))
        assertEquals(110, WidgetSizing.defaultDp(size(minHeight = 110, targetCells = 1), 800))
    }

    @Test
    fun `resize min is the smaller of min resize and min height`() {
        assertEquals(60, WidgetSizing.minDp(size(minHeight = 110, minResize = 60)))
        assertEquals(110, WidgetSizing.minDp(size(minHeight = 110, minResize = 200)))
        assertEquals(60, WidgetSizing.minDp(size(minHeight = 0, minResize = 60)))
    }

    @Test
    fun `min height zero gives the item minimum`() {
        assertEquals(WidgetItems.MIN_HEIGHT_DP, WidgetSizing.minDp(size(minHeight = 0)))
        assertEquals(WidgetItems.MIN_HEIGHT_DP, WidgetSizing.defaultDp(size(minHeight = 0), 800))
    }

    @Test
    fun `non resizable min is min height`() {
        assertEquals(110, WidgetSizing.minDp(size(minHeight = 110, minResize = 60, resizes = false)))
    }

    @Test
    fun `max resize caps the max`() {
        assertEquals(300, WidgetSizing.maxDp(size(maxResize = 300), 800))
        assertEquals(800, WidgetSizing.maxDp(size(maxResize = 300, resizes = false), 800))
        assertEquals(110, WidgetSizing.maxDp(size(minHeight = 110, maxResize = 50), 800))
        assertEquals(300, WidgetSizing.defaultDp(size(minHeight = 40, targetCells = 5, maxResize = 300), 800))
    }

    @Test
    fun `viewport caps the max and the default`() {
        assertEquals(500, WidgetSizing.maxDp(size(), 500))
        assertEquals(500, WidgetSizing.maxDp(size(maxResize = 900), 500))
        assertEquals(500, WidgetSizing.defaultDp(size(minHeight = 40, targetCells = 10), 500))
    }

    @Test
    fun `min above viewport returns min`() {
        assertEquals(600, WidgetSizing.defaultDp(size(minHeight = 600, resizes = false), 400))
    }
}
