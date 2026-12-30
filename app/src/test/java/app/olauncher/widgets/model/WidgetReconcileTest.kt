package app.olauncher.widgets.model

import app.olauncher.widgets.model.WidgetReconcile.Decision
import org.junit.Assert.assertEquals
import org.junit.Test

class WidgetReconcileTest {

    private val p = "com.x/.Widget"

    private fun decide(
        itemProvider: String = p,
        allocated: Boolean? = true,
        infoProvider: String? = p,
        packageInstalled: Boolean = true,
    ) = WidgetReconcile.decide(itemProvider, allocated, infoProvider, packageInstalled)

    @Test
    fun `not allocated is removed`() {
        assertEquals(Decision.REMOVE, decide(allocated = false))
    }

    @Test
    fun `matching provider is kept, also below API 26`() {
        assertEquals(Decision.KEEP, decide())
        assertEquals(Decision.KEEP, decide(allocated = null))
    }

    @Test
    fun `blank item provider adopts the bound one`() {
        assertEquals(Decision.ADOPT_PROVIDER, decide(itemProvider = ""))
    }

    @Test
    fun `different provider is removed`() {
        assertEquals(Decision.REMOVE, decide(infoProvider = "com.y/.Other"))
    }

    @Test
    fun `no info and package uninstalled is removed`() {
        assertEquals(Decision.REMOVE, decide(infoProvider = null, packageInstalled = false))
    }

    @Test
    fun `no info but package installed is unavailable`() {
        assertEquals(Decision.UNAVAILABLE, decide(infoProvider = null))
        assertEquals(Decision.UNAVAILABLE, decide(infoProvider = null, allocated = null))
    }

    @Test
    fun `package installed does not save an id that is no longer allocated`() {
        assertEquals(Decision.REMOVE, decide(infoProvider = null, allocated = false))
    }

    @Test
    fun `reconcile keeps panels and order, adopts and collects ids`() {
        val note = PanelItem("n", 160, "quick_note")
        val keep = AppWidgetItem("k", 100, 1, p)
        val adopt = AppWidgetItem("a", 100, 2, "")
        val gone = AppWidgetItem("g", 100, 3, p)
        val unavailable = AppWidgetItem("u", 100, 4, p)
        val uninstalled = AppWidgetItem("x", 100, 5, p)
        val date = PanelItem("d", 72, "date_battery")
        val facts = mapOf(
            "k" to WidgetReconcile.Facts(true, p, true),
            "a" to WidgetReconcile.Facts(true, p, true),
            "g" to WidgetReconcile.Facts(false, null, true),
            "u" to WidgetReconcile.Facts(true, null, true),
            "x" to WidgetReconcile.Facts(true, null, false),
        )
        val result = WidgetReconcile.reconcile(listOf(note, keep, adopt, gone, unavailable, uninstalled, date), facts)
        assertEquals(listOf(note, keep, adopt.copy(provider = p), unavailable, date), result.items)
        assertEquals(listOf(3, 5), result.idsToDelete)
    }

    @Test
    fun `reconcile keeps items without facts`() {
        val item = AppWidgetItem("k", 100, 1, p)
        val result = WidgetReconcile.reconcile(listOf(item), emptyMap())
        assertEquals(listOf(item), result.items)
        assertEquals(emptyList<Int>(), result.idsToDelete)
    }

    @Test
    fun `orphan ids exclude referenced and pending ids`() {
        val items = listOf(PanelItem("n", 160, "quick_note"), AppWidgetItem("k", 100, 1, p), AppWidgetItem("m", 100, 4, p))
        assertEquals(listOf(2, 5), WidgetReconcile.orphanIds(listOf(1, 2, 3, 4, 5), items, pendingId = 3))
        assertEquals(listOf(2, 3, 5), WidgetReconcile.orphanIds(listOf(1, 2, 3, 4, 5), items, pendingId = null))
    }
}
