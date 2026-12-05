package com.madeso.guru.domain

/** The start countdown's choices: off, the suggestions, or a custom number of seconds. */
object StartCountdowns {
    /** Suggested countdowns in seconds; 0 is off. */
    val OPTIONS = listOf(0, 3, 5, 10, 30, 60)
    const val MAX_SECONDS = 600

    /** The suggestions, plus [selected] when it is a custom value. */
    fun choices(selected: Int?): List<Int> =
        if (selected == null || selected in OPTIONS) OPTIONS else (OPTIONS + selected).sorted()

    /** Whole seconds from 1 to [MAX_SECONDS], or null. */
    fun parse(text: String): Int? = text.trim().toIntOrNull()?.takeIf { it in 1..MAX_SECONDS }

    /** "Off", "5 s", "60 s" or "1:30". */
    fun label(seconds: Int): String = when {
        seconds <= 0 -> "Off"
        seconds <= 60 -> "$seconds s"
        else -> "%d:%02d".format(seconds / 60, seconds % 60)
    }
}
