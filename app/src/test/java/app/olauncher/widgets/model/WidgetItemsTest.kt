package app.olauncher.widgets.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetItemsTest {

    private val a = PanelItem("a", 160, "quick_note", mapOf("text" to "one"))
    private val b = PanelItem("b", 72, "date_battery")
    private val c = AppWidgetItem("c", 200, 12, "com.x/.Y")
    private val list = listOf(a, b, c)
    private val snapshot = list.toList()

    private fun ids(items: List<WidgetItem>) = items.map { it.id }

    @Test
    fun `add appends`() {
        val d = PanelItem("d", 160, "quick_note")
        assertEquals(listOf("a", "b", "c", "d"), ids(WidgetItems.add(list, d)))
        assertEquals(snapshot, list)
    }

    @Test
    fun `add at index`() {
        val d = PanelItem("d", 160, "quick_note")
        assertEquals(listOf("d", "a", "b", "c"), ids(WidgetItems.add(list, d, 0)))
        assertEquals(listOf("a", "d", "b", "c"), ids(WidgetItems.add(list, d, 1)))
        assertEquals(listOf("a", "b", "c", "d"), ids(WidgetItems.add(list, d, 99)))
        assertEquals(listOf("d", "a", "b", "c"), ids(WidgetItems.add(list, d, -3)))
        assertEquals(snapshot, list)
    }

    @Test
    fun `add with duplicate id is ignored`() {
        val duplicate = PanelItem("a", 48, "date_battery")
        assertEquals(list, WidgetItems.add(list, duplicate))
        assertEquals(snapshot, list)
    }

    @Test
    fun `remove existing`() {
        assertEquals(listOf("a", "c"), ids(WidgetItems.remove(list, "b")))
        assertEquals(snapshot, list)
    }

    @Test
    fun `remove unknown is a no-op`() {
        assertEquals(list, WidgetItems.remove(list, "zzz"))
        assertEquals(snapshot, list)
    }

    @Test
    fun `moveUp on first and moveDown on last are no-ops`() {
        assertEquals(list, WidgetItems.moveUp(list, "a"))
        assertEquals(list, WidgetItems.moveDown(list, "c"))
        assertEquals(list, WidgetItems.moveUp(list, "zzz"))
        assertEquals(list, WidgetItems.moveDown(list, "zzz"))
        assertEquals(snapshot, list)
    }

    @Test
    fun `middle move swaps with neighbour`() {
        assertEquals(listOf("b", "a", "c"), ids(WidgetItems.moveUp(list, "b")))
        assertEquals(listOf("a", "c", "b"), ids(WidgetItems.moveDown(list, "b")))
        assertEquals(snapshot, list)
    }

    @Test
    fun `canMove reflects position`() {
        assertFalse(WidgetItems.canMoveUp(list, "a"))
        assertTrue(WidgetItems.canMoveDown(list, "a"))
        assertTrue(WidgetItems.canMoveUp(list, "c"))
        assertFalse(WidgetItems.canMoveDown(list, "c"))
        assertFalse(WidgetItems.canMoveUp(list, "zzz"))
        assertFalse(WidgetItems.canMoveDown(list, "zzz"))
    }

    @Test
    fun `resize is clamped at min and max`() {
        val grown = WidgetItems.resize(list, "a", 48)
        assertEquals(208, grown.first().heightDp)
        val shrunk = WidgetItems.resize(list, "a", -1000)
        assertEquals(WidgetItems.MIN_HEIGHT_DP, shrunk.first().heightDp)
        val huge = WidgetItems.resize(list, "a", 100000)
        assertEquals(WidgetItems.MAX_HEIGHT_DP, huge.first().heightDp)
        val capped = WidgetItems.resize(list, "a", 1000, minDp = 48, maxDp = 300)
        assertEquals(300, capped.first().heightDp)
        assertEquals(snapshot, list)
    }

    @Test
    fun `min greater than max gives min`() {
        assertEquals(100, WidgetItems.clampHeight(500, 100, 50))
        assertEquals(100, WidgetItems.clampHeight(10, 100, 50))
        val resized = WidgetItems.resize(list, "a", 0, minDp = 300, maxDp = 200)
        assertEquals(300, resized.first().heightDp)
    }

    @Test
    fun `canGrow and canShrink`() {
        assertTrue(WidgetItems.canGrow(100, 200))
        assertFalse(WidgetItems.canGrow(200, 200))
        assertTrue(WidgetItems.canShrink(100, 48))
        assertFalse(WidgetItems.canShrink(48, 48))
    }

    @Test
    fun `resize unknown id is a no-op`() {
        assertEquals(list, WidgetItems.resize(list, "zzz", 48))
        assertEquals(snapshot, list)
    }

    @Test
    fun `updateSettings only changes target panel and ignores AppWidgetItem`() {
        val settings = mapOf("battery" to "off")
        val updated = WidgetItems.updateSettings(list, "b", settings)
        assertEquals(settings, (updated[1] as PanelItem).settings)
        assertEquals(a, updated[0])
        assertEquals(c, updated[2])
        assertEquals(list, WidgetItems.updateSettings(list, "c", settings))
        assertEquals(list, WidgetItems.updateSettings(list, "zzz", settings))
        assertEquals(snapshot, list)
    }
}
