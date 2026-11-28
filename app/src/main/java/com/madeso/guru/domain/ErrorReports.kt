package com.madeso.guru.domain

import java.time.Instant

/** One recorded error or exception, as shown on the troubleshooting screen and exported. */
data class ErrorReport(
    val id: Long,
    val time: Long,
    /** Where it happened, e.g. "Health Connect export". */
    val source: String,
    val message: String,
    /** Fully qualified exception class, or null for failures without an exception. */
    val exception: String? = null,
    val stackTrace: String? = null,
    /** Extra context such as the activity id. */
    val details: String? = null,
)

/** App and device the errors were recorded on, included in exports to help debugging. */
data class ErrorEnvironment(
    val appId: String,
    val versionName: String,
    val versionCode: Long,
    val manufacturer: String,
    val model: String,
    val sdk: Int,
)

/** Builds error reports and encodes them as JSON without org.json (which is stubbed in unit tests). */
object ErrorReports {
    const val FORMAT = "guru-error-log"
    const val FORMAT_VERSION = 1

    /** Recorded entries beyond this are dropped, oldest first. */
    const val MAX_ENTRIES = 500

    /** Stack traces are cut to this many characters so a crash loop can't fill the database. */
    const val MAX_STACK_TRACE = 16_000

    fun message(throwable: Throwable): String = throwable.message?.takeIf { it.isNotBlank() } ?: throwable.javaClass.simpleName

    fun stackTrace(throwable: Throwable): String = throwable.stackTraceToString().let {
        if (it.length > MAX_STACK_TRACE) it.take(MAX_STACK_TRACE) + "\n… (truncated)" else it
    }

    /** Suggested file name for an export of [reports]. */
    fun fileName(reports: List<ErrorReport>, now: Long): String {
        val date = Instant.ofEpochMilli(now).toString().take(10)
        val single = reports.singleOrNull()
        return if (single != null) "guru-error-${single.id}-$date.json" else "guru-errors-$date.json"
    }

    fun toJson(reports: List<ErrorReport>, environment: ErrorEnvironment, exportedAt: Long): String = buildString {
        append("{\n")
        field(1, "format", FORMAT)
        field(1, "formatVersion", FORMAT_VERSION)
        field(1, "exportedAt", Instant.ofEpochMilli(exportedAt).toString())
        append("  \"app\": {\n")
        field(2, "id", environment.appId)
        field(2, "versionName", environment.versionName)
        field(2, "versionCode", environment.versionCode, last = true)
        append("  },\n")
        append("  \"device\": {\n")
        field(2, "manufacturer", environment.manufacturer)
        field(2, "model", environment.model)
        field(2, "sdk", environment.sdk, last = true)
        append("  },\n")
        append("  \"errors\": [")
        if (reports.isEmpty()) append("]\n") else append("\n")
        reports.forEachIndexed { index, report ->
            append("    {\n")
            field(3, "id", report.id)
            field(3, "time", Instant.ofEpochMilli(report.time).toString())
            field(3, "timeMillis", report.time)
            field(3, "source", report.source)
            field(3, "message", report.message)
            field(3, "exception", report.exception)
            field(3, "details", report.details)
            field(3, "stackTrace", report.stackTrace, last = true)
            append(if (index == reports.lastIndex) "    }\n  ]\n" else "    },\n")
        }
        append("}\n")
    }

    private fun StringBuilder.field(depth: Int, name: String, value: Any?, last: Boolean = false) {
        append("  ".repeat(depth))
        append(quote(name)).append(": ")
        when (value) {
            null -> append("null")
            is Number -> append(value.toString())
            else -> append(quote(value.toString()))
        }
        append(if (last) "\n" else ",\n")
    }

    fun quote(value: String): String = buildString(value.length + 2) {
        append('"')
        for (c in value) {
            when (c) {
                '"' -> append("\\\"")
                '\\' -> append("\\\\")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                '\b' -> append("\\b")
                '\u000C' -> append("\\f")
                else -> if (c < ' ' || c.isLineSeparator()) {
                    append("\\u").append(c.code.toString(16).padStart(4, '0'))
                } else {
                    append(c)
                }
            }
        }
        append('"')
    }

    /** U+2028 and U+2029 are valid in JSON but break JavaScript that embeds it. */
    private fun Char.isLineSeparator() = code == 0x2028 || code == 0x2029
}
