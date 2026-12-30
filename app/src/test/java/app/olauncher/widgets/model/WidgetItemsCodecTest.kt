package app.olauncher.widgets.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetItemsCodecTest {

    @Test
    fun `mixed list round trips`() {
        val items = listOf(
            PanelItem("n1", 160, "quick_note", mapOf("text" to "say \"hi\" \\ back\nline\ttab café 😀")),
            PanelItem("d1", 72, "date_battery"),
            AppWidgetItem("w1", 200, 12, "com.x/.Y"),
        )
        val text = WidgetItemsCodec.encode(items)
        assertTrue(text.contains("\"version\":1"))
        assertEquals(items, WidgetItemsCodec.decode(text))
    }

    @Test
    fun `unreadable files decode to null`() {
        for (text in listOf("", "{", "[]", """{"items":5}""", """{"version":1}""", """{"items":[]} trailing""", "5")) {
            assertNull("for <$text>", WidgetItemsCodec.decode(text))
        }
    }

    @Test
    fun `bad entries are skipped and the rest kept`() {
        val text = """
            {"version":1,"items":[
              5,
              {"kind":"panel","panelType":"quick_note"},
              {"id":"","kind":"panel","panelType":"quick_note"},
              {"id":"p1","kind":"panel","heightDp":100,"panelType":"quick_note","settings":{"text":"first","n":3,"o":{},"b":true}},
              {"id":"p1","kind":"panel","heightDp":120,"panelType":"date_battery"},
              {"id":"k1","kind":"gizmo"},
              {"id":"k2","heightDp":100,"panelType":"quick_note"},
              {"id":"p2","kind":"panel"},
              {"id":"w1","kind":"app_widget","provider":"a/.B"},
              {"id":"w2","kind":"app_widget","appWidgetId":"7","provider":"a/.B"},
              {"id":"w3","kind":"app_widget","appWidgetId":1.5,"provider":"a/.B"},
              {"id":"p3","kind":"panel","panelType":"date_battery"},
              {"id":"p4","kind":"panel","heightDp":"tall","panelType":"date_battery"},
              {"id":"p5","kind":"panel","heightDp":-5,"panelType":"date_battery"},
              {"id":"p6","kind":"panel","heightDp":99999,"panelType":"date_battery"},
              {"id":"w4","kind":"app_widget","heightDp":200,"appWidgetId":9}
            ]}
        """.trimIndent()
        val expected = listOf(
            PanelItem("p1", 100, "quick_note", mapOf("text" to "first")),
            PanelItem("p3", WidgetItems.DEFAULT_HEIGHT_DP, "date_battery"),
            PanelItem("p4", WidgetItems.DEFAULT_HEIGHT_DP, "date_battery"),
            PanelItem("p5", WidgetItems.MIN_HEIGHT_DP, "date_battery"),
            PanelItem("p6", WidgetItems.MAX_HEIGHT_DP, "date_battery"),
            AppWidgetItem("w4", 200, 9, ""),
        )
        assertEquals(expected, WidgetItemsCodec.decode(text))
    }

    @Test
    fun `unknown panel type survives decode encode decode`() {
        val text = """{"version":1,"items":[{"id":"u1","kind":"panel","heightDp":90,"panelType":"future_thing","settings":{"x":"1","y":"two"}}]}"""
        val first = WidgetItemsCodec.decode(text)
        val expected = listOf(PanelItem("u1", 90, "future_thing", mapOf("x" to "1", "y" to "two")))
        assertEquals(expected, first)
        assertEquals(expected, WidgetItemsCodec.decode(WidgetItemsCodec.encode(first!!)))
    }

    @Test
    fun `missing version and higher version decode`() {
        val noVersion = """{"items":[{"id":"a","kind":"panel","heightDp":90,"panelType":"quick_note"}]}"""
        assertEquals(listOf(PanelItem("a", 90, "quick_note")), WidgetItemsCodec.decode(noVersion))
        val v2 = """
            {"version":2,"layout":"grid","items":[
              {"id":"a","kind":"panel","heightDp":90,"panelType":"quick_note","color":"red","settings":{"text":"t"}},
              {"id":"w","kind":"app_widget","heightDp":120,"appWidgetId":3,"provider":"p/.Q","span":[2,2]}
            ]}
        """.trimIndent()
        val expected = listOf(
            PanelItem("a", 90, "quick_note", mapOf("text" to "t")),
            AppWidgetItem("w", 120, 3, "p/.Q"),
        )
        assertEquals(expected, WidgetItemsCodec.decode(v2))
    }
}
