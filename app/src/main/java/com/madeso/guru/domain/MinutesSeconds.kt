package com.madeso.guru.domain

/**
 * Converts between the "m:ss" text the interval drafts store and the separate minute and second boxes of
 * `ui/common/MinutesSecondsField`.
 */
object MinutesSeconds {
    /** Minutes and seconds of [text] ("m:ss", "h:mm:ss" folded into minutes, or plain minutes); blanks when empty. */
    fun split(text: String): Pair<String, String> {
        val parts = text.trim().split(':')
        if (text.isBlank()) return "" to ""
        return when (parts.size) {
            1 -> parts[0] to ""
            2 -> parts[0].trimStart('0').ifEmpty { if (parts[0].isEmpty()) "" else "0" } to parts[1]
            else -> {
                val h = parts[0].toLongOrNull()
                val m = parts[1].toLongOrNull()
                (if (h != null && m != null) (h * 60 + m).toString() else parts[0] + parts[1]) to parts[2]
            }
        }
    }

    /** "m:ss" for the boxes; an empty box counts as 0, and both empty gives "". */
    fun join(minutes: String, seconds: String): String {
        if (minutes.isEmpty() && seconds.isEmpty()) return ""
        return "${minutes.ifEmpty { "0" }}:${seconds.ifEmpty { "0" }.padStart(2, '0')}"
    }

    /** Whether a seconds box holds 0..59 (or nothing). */
    fun secondsValid(seconds: String): Boolean = seconds.isEmpty() || (seconds.toIntOrNull() ?: 60) in 0..59
}
