package com.madeso.guru.domain

/**
 * A small JSON writer and parser, since org.json is stubbed in unit tests. Values are Kotlin types:
 * [Map] (string keys, insertion ordered), [List], [String], [Number], [Boolean] and null. Integers parse as
 * [Long], other numbers as [Double].
 */
object Json {
    class ParseException(message: String) : Exception(message)

    /**
     * Writes [value] indented by two spaces. Objects and arrays holding only plain values (such as a GPS
     * point) stay on one line, so long lists remain readable without growing much.
     */
    fun write(value: Any?): String = buildString {
        writeValue(value, 0)
        append('\n')
    }

    private fun StringBuilder.writeValue(value: Any?, depth: Int) {
        when (value) {
            null -> append("null")
            is String -> append(ErrorReports.quote(value))
            is Boolean -> append(value.toString())
            is Double -> append(if (value.isFinite()) number(value) else "null")
            // Float's own shortest form, so 3.1f isn't written as 3.0999999046325684.
            is Float -> append(if (!value.isFinite()) "null" else if (value == Math.rint(value.toDouble()).toFloat()) number(value.toDouble()) else value.toString())
            is Number -> append(value.toLong().toString())
            is Map<*, *> -> writeObject(value, depth)
            is Iterable<*> -> writeArray(value.toList(), depth)
            else -> append(ErrorReports.quote(value.toString()))
        }
    }

    /** Whole numbers are written without a fraction; others keep Kotlin's shortest round-trip form. */
    private fun number(value: Double): String =
        if (value == Math.rint(value) && kotlin.math.abs(value) < 1e15) value.toLong().toString() else value.toString()

    private fun isFlat(value: Any?) = value !is Map<*, *> && value !is Iterable<*>

    private fun StringBuilder.writeObject(map: Map<*, *>, depth: Int) {
        if (map.isEmpty()) {
            append("{}")
            return
        }
        if (map.values.all(::isFlat)) {
            append('{')
            map.entries.forEachIndexed { i, (k, v) ->
                if (i > 0) append(", ")
                append(ErrorReports.quote(k.toString())).append(": ")
                writeValue(v, depth)
            }
            append('}')
            return
        }
        append("{\n")
        map.entries.forEachIndexed { i, (k, v) ->
            append("  ".repeat(depth + 1)).append(ErrorReports.quote(k.toString())).append(": ")
            writeValue(v, depth + 1)
            append(if (i == map.size - 1) "\n" else ",\n")
        }
        append("  ".repeat(depth)).append('}')
    }

    private fun StringBuilder.writeArray(list: List<*>, depth: Int) {
        if (list.isEmpty()) {
            append("[]")
            return
        }
        if (list.all(::isFlat)) {
            append('[')
            list.forEachIndexed { i, v ->
                if (i > 0) append(", ")
                writeValue(v, depth)
            }
            append(']')
            return
        }
        append("[\n")
        list.forEachIndexed { i, v ->
            append("  ".repeat(depth + 1))
            writeValue(v, depth + 1)
            append(if (i == list.size - 1) "\n" else ",\n")
        }
        append("  ".repeat(depth)).append(']')
    }

    /** Parses one JSON value; throws [ParseException] on malformed input or trailing text. */
    fun parse(text: String): Any? {
        val parser = Parser(text)
        parser.skipWhitespace()
        val value = parser.value(0)
        parser.skipWhitespace()
        if (!parser.atEnd()) parser.fail("Unexpected text after the JSON value")
        return value
    }

    private class Parser(private val text: String) {
        private var pos = 0

        fun atEnd() = pos >= text.length

        fun fail(message: String): Nothing = throw ParseException("$message at position $pos")

        fun skipWhitespace() {
            // A leading byte order mark is allowed, e.g. from files saved by other editors.
            while (pos < text.length && (text[pos].isWhitespace() || text[pos] == '\uFEFF')) pos++
        }

        fun value(depth: Int): Any? {
            if (depth > MAX_DEPTH) fail("Too deeply nested")
            if (atEnd()) fail("Unexpected end")
            return when (val c = text[pos]) {
                '{' -> obj(depth)
                '[' -> array(depth)
                '"' -> string()
                't' -> literal("true", true)
                'f' -> literal("false", false)
                'n' -> literal("null", null)
                else -> if (c == '-' || c.isDigit()) number() else fail("Unexpected '$c'")
            }
        }

        private fun literal(word: String, result: Any?): Any? {
            if (!text.startsWith(word, pos)) fail("Expected $word")
            pos += word.length
            return result
        }

        private fun expect(c: Char) {
            skipWhitespace()
            if (atEnd() || text[pos] != c) fail("Expected '$c'")
            pos++
        }

        private fun obj(depth: Int): Map<String, Any?> {
            pos++
            val result = LinkedHashMap<String, Any?>()
            skipWhitespace()
            if (!atEnd() && text[pos] == '}') {
                pos++
                return result
            }
            while (true) {
                skipWhitespace()
                if (atEnd() || text[pos] != '"') fail("Expected a property name")
                val key = string()
                expect(':')
                skipWhitespace()
                result[key] = value(depth + 1)
                skipWhitespace()
                if (atEnd()) fail("Unexpected end")
                when (text[pos++]) {
                    ',' -> continue
                    '}' -> return result
                    else -> { pos--; fail("Expected ',' or '}'") }
                }
            }
        }

        private fun array(depth: Int): List<Any?> {
            pos++
            val result = ArrayList<Any?>()
            skipWhitespace()
            if (!atEnd() && text[pos] == ']') {
                pos++
                return result
            }
            while (true) {
                skipWhitespace()
                result += value(depth + 1)
                skipWhitespace()
                if (atEnd()) fail("Unexpected end")
                when (text[pos++]) {
                    ',' -> continue
                    ']' -> return result
                    else -> { pos--; fail("Expected ',' or ']'") }
                }
            }
        }

        private fun string(): String {
            pos++
            val sb = StringBuilder()
            while (true) {
                if (atEnd()) fail("Unterminated string")
                when (val c = text[pos++]) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (atEnd()) fail("Unterminated string")
                        when (val e = text[pos++]) {
                            '"' -> sb.append('"')
                            '\\' -> sb.append('\\')
                            '/' -> sb.append('/')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (pos + 4 > text.length) fail("Bad unicode escape")
                                val code = text.substring(pos, pos + 4).toIntOrNull(16) ?: fail("Bad unicode escape")
                                sb.append(code.toChar())
                                pos += 4
                            }
                            else -> fail("Bad escape '\\$e'")
                        }
                    }
                    else -> if (c < ' ') fail("Control character in string") else sb.append(c)
                }
            }
        }

        private fun number(): Number {
            val start = pos
            if (text[pos] == '-') pos++
            while (pos < text.length && text[pos].isDigit()) pos++
            var whole = true
            if (pos < text.length && text[pos] == '.') {
                whole = false
                pos++
                while (pos < text.length && text[pos].isDigit()) pos++
            }
            if (pos < text.length && (text[pos] == 'e' || text[pos] == 'E')) {
                whole = false
                pos++
                if (pos < text.length && (text[pos] == '+' || text[pos] == '-')) pos++
                while (pos < text.length && text[pos].isDigit()) pos++
            }
            val raw = text.substring(start, pos)
            return (if (whole) raw.toLongOrNull() ?: raw.toDoubleOrNull() else raw.toDoubleOrNull()) ?: fail("Bad number '$raw'")
        }
    }

    private const val MAX_DEPTH = 64
}
