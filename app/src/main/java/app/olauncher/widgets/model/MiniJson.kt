package app.olauncher.widgets.model

/**
 * Minimal JSON reader and writer. org.json is stubbed in JVM unit tests, so the codec uses this.
 * Values are Map<String, Any?>, List<Any?>, String, Long, Double, Boolean or null.
 */
object MiniJson {

    fun parse(text: String): Any? {
        val parser = Parser(text)
        parser.skipWhitespace()
        val value = parser.readValue()
        parser.skipWhitespace()
        require(parser.atEnd()) { "Trailing data at ${parser.pos}" }
        return value
    }

    fun write(value: Any?): String = StringBuilder().also { writeValue(it, value) }.toString()

    private fun writeValue(out: StringBuilder, value: Any?) {
        when (value) {
            null -> out.append("null")
            is String -> writeString(out, value)
            is Boolean, is Int, is Long -> out.append(value.toString())
            is Double -> {
                require(value.isFinite()) { "Non-finite number" }
                out.append(value.toString())
            }
            is Map<*, *> -> {
                out.append('{')
                var first = true
                for ((k, v) in value) {
                    if (!first) out.append(',')
                    first = false
                    writeString(out, k as? String ?: throw IllegalArgumentException("Non-string key"))
                    out.append(':')
                    writeValue(out, v)
                }
                out.append('}')
            }
            is List<*> -> {
                out.append('[')
                value.forEachIndexed { i, v ->
                    if (i > 0) out.append(',')
                    writeValue(out, v)
                }
                out.append(']')
            }
            else -> throw IllegalArgumentException("Unsupported type ${value::class.java.name}")
        }
    }

    private fun writeString(out: StringBuilder, s: String) {
        out.append('"')
        for (ch in s) {
            when {
                ch == '"' -> out.append("\\\"")
                ch == '\\' -> out.append("\\\\")
                ch == '\n' -> out.append("\\n")
                ch == '\r' -> out.append("\\r")
                ch == '\t' -> out.append("\\t")
                ch < ' ' -> out.append("\\u").append(ch.code.toString(16).padStart(4, '0'))
                else -> out.append(ch)
            }
        }
        out.append('"')
    }

    private class Parser(private val s: String) {
        var pos = 0

        fun atEnd() = pos >= s.length

        fun skipWhitespace() {
            while (pos < s.length && s[pos] in " \t\n\r") pos++
        }

        private fun fail(message: String): Nothing = throw IllegalArgumentException("$message at $pos")

        private fun peek(): Char = if (pos < s.length) s[pos] else fail("Unexpected end")

        private fun expect(ch: Char) {
            if (peek() != ch) fail("Expected '$ch'")
            pos++
        }

        fun readValue(): Any? = when (peek()) {
            '{' -> readObject()
            '[' -> readArray()
            '"' -> readString()
            't' -> readLiteral("true", true)
            'f' -> readLiteral("false", false)
            'n' -> readLiteral("null", null)
            else -> readNumber()
        }

        private fun readLiteral(word: String, value: Any?): Any? {
            if (!s.startsWith(word, pos)) fail("Expected $word")
            pos += word.length
            return value
        }

        private fun readObject(): Map<String, Any?> {
            expect('{')
            val map = LinkedHashMap<String, Any?>()
            skipWhitespace()
            if (peek() == '}') {
                pos++
                return map
            }
            while (true) {
                skipWhitespace()
                if (peek() != '"') fail("Expected key")
                val key = readString()
                skipWhitespace()
                expect(':')
                skipWhitespace()
                map[key] = readValue()
                skipWhitespace()
                when (peek()) {
                    ',' -> pos++
                    '}' -> {
                        pos++
                        return map
                    }
                    else -> fail("Expected ',' or '}'")
                }
            }
        }

        private fun readArray(): List<Any?> {
            expect('[')
            val list = ArrayList<Any?>()
            skipWhitespace()
            if (peek() == ']') {
                pos++
                return list
            }
            while (true) {
                skipWhitespace()
                list.add(readValue())
                skipWhitespace()
                when (peek()) {
                    ',' -> pos++
                    ']' -> {
                        pos++
                        return list
                    }
                    else -> fail("Expected ',' or ']'")
                }
            }
        }

        // Surrogate pairs arrive as two \uXXXX escapes; appending both chars rebuilds the code point.
        private fun readString(): String {
            expect('"')
            val out = StringBuilder()
            while (true) {
                val ch = peek()
                pos++
                when {
                    ch == '"' -> return out.toString()
                    ch == '\\' -> {
                        val esc = peek()
                        pos++
                        when (esc) {
                            '"' -> out.append('"')
                            '\\' -> out.append('\\')
                            '/' -> out.append('/')
                            'b' -> out.append('\b')
                            'f' -> out.append('\u000C')
                            'n' -> out.append('\n')
                            'r' -> out.append('\r')
                            't' -> out.append('\t')
                            'u' -> {
                                if (pos + 4 > s.length) fail("Short unicode escape")
                                val hex = s.substring(pos, pos + 4)
                                if (!hex.all { it.isAsciiDigit() || it.lowercaseChar() in 'a'..'f' }) fail("Bad unicode escape")
                                out.append(hex.toInt(16).toChar())
                                pos += 4
                            }
                            else -> fail("Bad escape")
                        }
                    }
                    ch < ' ' -> fail("Control character in string")
                    else -> out.append(ch)
                }
            }
        }

        private fun readNumber(): Any {
            val start = pos
            if (pos < s.length && s[pos] == '-') pos++
            when {
                pos < s.length && s[pos] == '0' -> pos++
                pos < s.length && s[pos] in '1'..'9' -> while (pos < s.length && s[pos].isAsciiDigit()) pos++
                else -> fail("Bad number")
            }
            var decimal = false
            if (pos < s.length && s[pos] == '.') {
                decimal = true
                pos++
                digits()
            }
            if (pos < s.length && (s[pos] == 'e' || s[pos] == 'E')) {
                decimal = true
                pos++
                if (pos < s.length && (s[pos] == '+' || s[pos] == '-')) pos++
                digits()
            }
            val text = s.substring(start, pos)
            return if (decimal) text.toDouble() else text.toLongOrNull() ?: text.toDouble()
        }

        private fun digits() {
            val start = pos
            while (pos < s.length && s[pos].isAsciiDigit()) pos++
            if (pos == start) fail("Expected digit")
        }

        private fun Char.isAsciiDigit() = this in '0'..'9'
    }
}
