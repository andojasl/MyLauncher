package app.olauncher.widgets.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Test

class MiniJsonTest {

    @Test
    fun `parses nesting`() {
        val parsed = MiniJson.parse("""{"a":[1,{"b":[]},{}],"c":{"d":"e"}}""")
        val expected = mapOf(
            "a" to listOf(1L, mapOf("b" to emptyList<Any?>()), emptyMap<String, Any?>()),
            "c" to mapOf("d" to "e"),
        )
        assertEquals(expected, parsed)
    }

    @Test
    fun `parses integer and decimal numbers`() {
        assertEquals(listOf(0L, -12L, 12345678901L, 1.5, -0.25, 1e3, 2.5E-2), MiniJson.parse("[0,-12,12345678901,1.5,-0.25,1e3,2.5E-2]"))
    }

    @Test
    fun `parses true false and null`() {
        assertEquals(listOf(true, false, null), MiniJson.parse(" [ true , false , null ] "))
        assertNull(MiniJson.parse("null"))
    }

    @Test
    fun `parses escapes including surrogate pair`() {
        assertEquals("a\"b\\c/d\n\r\t\b\u000C", MiniJson.parse(""""a\"b\\c\/d\n\r\t\b\f""""))
        assertEquals("\u00e9", MiniJson.parse("\"\\u00e9\""))
        assertEquals("\uD83D\uDE00", MiniJson.parse("\"\\ud83d\\uDE00\""))
    }

    @Test
    fun `write escapes and round trips`() {
        val value = mapOf("s" to "q\"b\\n\nr\rt\t\u0001 é \uD83D\uDE00", "l" to listOf(1L, 2.5, true, null))
        val text = MiniJson.write(value)
        assertEquals("""{"s":"q\"b\\n\nr\rt\t\u0001 é ${"\uD83D\uDE00"}","l":[1,2.5,true,null]}""", text)
        assertEquals(value, MiniJson.parse(text))
    }

    @Test
    fun `malformed input throws`() {
        val bad = listOf(
            "", "{", "}", "[1,]", "{\"a\":}", "{\"a\" 1}", "{a:1}", "\"open", "tru", "nul", "01", "1.", "-",
            "[1] x", "{} {}", "\"\\x\"", "\"\\u12\"", "\"a\nb\"", "[1 2]", "{\"a\":1,}",
        )
        for (text in bad) {
            try {
                MiniJson.parse(text)
                fail("expected failure for <$text>")
            } catch (_: IllegalArgumentException) {
            }
        }
    }
}
