package app.olauncher.widgets.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProviderGroupingTest {

    private val home = ProviderFilter.CATEGORY_HOME_SCREEN
    private val keyguard = 2
    private val own = "app.mylauncher"

    @Test
    fun `home screen widget is pickable`() {
        assertTrue(ProviderFilter.isPickable(home, 0, "com.x", own, 36))
        assertTrue(ProviderFilter.isPickable(home or keyguard, 0, "com.x", own, 36))
    }

    @Test
    fun `keyguard only widget is filtered`() {
        assertFalse(ProviderFilter.isPickable(keyguard, 0, "com.x", own, 36))
    }

    @Test
    fun `hidden from picker is filtered from API 28`() {
        val hidden = ProviderFilter.FEATURE_HIDE_FROM_PICKER
        assertFalse(ProviderFilter.isPickable(home, hidden, "com.x", own, 28))
        assertTrue(ProviderFilter.isPickable(home, hidden, "com.x", own, 27))
    }

    @Test
    fun `own package is filtered`() {
        assertFalse(ProviderFilter.isPickable(home, 0, own, own, 36))
    }

    @Test
    fun `groups by package and sorts case insensitively`() {
        val entries = listOf(
            ProviderEntry("com.clock", "clock", "Stopwatch", 1),
            ProviderEntry("com.battery", "Battery", "battery", 2),
            ProviderEntry("com.clock", "clock", "analog", 3),
            ProviderEntry("com.clock", "clock", "Digital", 4),
            ProviderEntry("com.zebra", "Zebra", "Z", 5),
        )
        val groups = ProviderGrouping.group(entries)
        assertEquals(listOf("Battery", "clock", "Zebra"), groups.map { it.appLabel })
        assertEquals(listOf("com.battery", "com.clock", "com.zebra"), groups.map { it.packageName })
        assertEquals(listOf(3, 4, 1), groups[1].entries.map { it.value })
    }

    @Test
    fun `apps with the same label stay separate`() {
        val entries = listOf(
            ProviderEntry("com.b", "Notes", "W", 1),
            ProviderEntry("com.a", "Notes", "W", 2),
        )
        assertEquals(listOf("com.a", "com.b"), ProviderGrouping.group(entries).map { it.packageName })
    }
}
