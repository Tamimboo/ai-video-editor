package com.aivideoeditor.agent

/**
 * Tiny JSON parser (objects, arrays, strings, numbers, booleans,
 * null) so the agent core stays pure Kotlin with no new dependency
 * and unit tests run on the JVM (org.json is stubbed there).
 */
object MiniJson {
    fun parse(text: String): Any? {
        val parser = Parser(text)
        val value = parser.value()
        parser.ws()
        require(parser.atEnd()) { "JSON-এর শেষে অতিরিক্ত লেখা আছে" }
        return value
    }

    fun escape(s: String): String = buildString {
        for (c in s) when (c) {
            '"' -> append("\\\"")
            '\\' -> append("\\\\")
            '\n' -> append("\\n")
            '\r' -> append("\\r")
            '\t' -> append("\\t")
            else -> if (c.code < 0x20) append("\\u%04x".format(c.code)) else append(c)
        }
    }

    private class Parser(private val s: String) {
        private var i = 0
        fun atEnd(): Boolean = i >= s.length
        fun ws() { while (i < s.length && s[i].isWhitespace()) i++ }

        fun value(): Any? {
            ws()
            require(i < s.length) { "খালি JSON" }
            return when (s[i]) {
                '{' -> obj()
                '[' -> arr()
                '"' -> str()
                't' -> { expect("true"); true }
                'f' -> { expect("false"); false }
                'n' -> { expect("null"); null }
                else -> num()
            }
        }

        private fun expect(word: String) {
            require(s.startsWith(word, i)) { "ভুল JSON: $word আশা করা হয়েছিল" }
            i += word.length
        }

        private fun obj(): Map<String, Any?> {
            i++; ws()
            val map = linkedMapOf<String, Any?>()
            if (i < s.length && s[i] == '}') { i++; return map }
            while (true) {
                ws()
                val key = str()
                ws(); require(i < s.length && s[i] == ':') { "JSON-এ ':' নেই" }; i++
                map[key] = value()
                ws()
                require(i < s.length) { "JSON অসম্পূর্ণ" }
                if (s[i] == ',') { i++; continue }
                if (s[i] == '}') { i++; return map }
                throw IllegalArgumentException("JSON-এ ',' বা '}' আশা করা হয়েছিল")
            }
        }

        private fun arr(): List<Any?> {
            i++; ws()
            val list = mutableListOf<Any?>()
            if (i < s.length && s[i] == ']') { i++; return list }
            while (true) {
                list.add(value())
                ws()
                require(i < s.length) { "JSON অসম্পূর্ণ" }
                if (s[i] == ',') { i++; continue }
                if (s[i] == ']') { i++; return list }
                throw IllegalArgumentException("JSON-এ ',' বা ']' আশা করা হয়েছিল")
            }
        }

        private fun str(): String {
            require(i < s.length && s[i] == '"') { "JSON-এ string আশা করা হয়েছিল" }
            i++
            val sb = StringBuilder()
            while (i < s.length) {
                val c = s[i++]
                when (c) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        require(i < s.length) { "JSON string অসম্পূর্ণ" }
                        when (val e = s[i++]) {
                            '"' -> sb.append('"')
                            '\\' -> sb.append('\\')
                            '/' -> sb.append('/')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'u' -> {
                                require(i + 4 <= s.length) { "ভুল unicode escape" }
                                sb.append(s.substring(i, i + 4).toInt(16).toChar())
                                i += 4
                            }
                            else -> throw IllegalArgumentException("ভুল escape: \\$e")
                        }
                    }
                    else -> sb.append(c)
                }
            }
            throw IllegalArgumentException("JSON string শেষ হয়নি")
        }

        private fun num(): Double {
            val start = i
            while (i < s.length && s[i] in "-+0123456789.eE") i++
            require(i > start) { "ভুল JSON মান" }
            return s.substring(start, i).toDouble()
        }
    }
}
