package com.madeso.guru.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ErrorReportsTest {
    private val environment = ErrorEnvironment("com.madeso.guru", "1.0", 1, "Acme", "Phone", 36)

    @Test
    fun quoteEscapesSpecialCharacters() {
        assertEquals("\"a\\\"b\\\\c\\nd\\te\\u0001\"", ErrorReports.quote("a\"b\\c\nd\te\u0001"))
    }

    @Test
    fun jsonContainsEnvironmentAndErrors() {
        val report = ErrorReport(
            id = 7,
            time = 0,
            source = "Health Connect export",
            message = "Failed \"badly\"",
            exception = "java.lang.IllegalStateException",
            stackTrace = "line1\nline2",
            details = null,
        )
        val json = ErrorReports.toJson(listOf(report), environment, exportedAt = 1_000)
        assertTrue(json.contains("\"format\": \"guru-error-log\""))
        assertTrue(json.contains("\"exportedAt\": \"1970-01-01T00:00:01Z\""))
        assertTrue(json.contains("\"model\": \"Phone\""))
        assertTrue(json.contains("\"sdk\": 36"))
        assertTrue(json.contains("\"id\": 7,"))
        assertTrue(json.contains("\"time\": \"1970-01-01T00:00:00Z\""))
        assertTrue(json.contains("\"message\": \"Failed \\\"badly\\\"\""))
        assertTrue(json.contains("\"details\": null,"))
        assertTrue(json.contains("\"stackTrace\": \"line1\\nline2\"\n"))
        assertTrue(json.trimEnd().endsWith("}\n  ]\n}"))
    }

    @Test
    fun emptyListIsValid() {
        val json = ErrorReports.toJson(emptyList(), environment, exportedAt = 0)
        assertTrue(json.contains("\"errors\": []\n}"))
    }

    @Test
    fun messageFallsBackToClassName() {
        assertEquals("IllegalStateException", ErrorReports.message(IllegalStateException()))
        assertEquals("boom", ErrorReports.message(RuntimeException("boom")))
    }

    @Test
    fun longStackTracesAreTruncated() {
        val deep = RuntimeException("x".repeat(ErrorReports.MAX_STACK_TRACE * 2))
        assertTrue(ErrorReports.stackTrace(deep).length < ErrorReports.MAX_STACK_TRACE + 50)
    }

    @Test
    fun fileNameDependsOnCount() {
        val report = ErrorReport(3, 0, "s", "m")
        assertEquals("guru-error-3-1970-01-01.json", ErrorReports.fileName(listOf(report), 0))
        assertEquals("guru-errors-1970-01-01.json", ErrorReports.fileName(listOf(report, report.copy(id = 4)), 0))
    }
}
