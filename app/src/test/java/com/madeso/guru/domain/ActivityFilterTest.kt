package com.madeso.guru.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class ActivityFilterTest {
    private data class A(val id: Long, val type: ActivityType, val day: LocalDate, val gear: Set<Long> = emptySet())

    private val today = LocalDate.of(2026, 11, 28)
    private val items = listOf(
        A(1, ActivityType.RUN, today, setOf(10)),
        A(2, ActivityType.CYCLE, today.minusDays(3), setOf(20)),
        A(3, ActivityType.RUN, today.minusDays(20)),
        A(4, ActivityType.WALK, LocalDate.of(2025, 12, 31), setOf(10, 20)),
    )

    private fun ids(filter: ActivityFilter) = ActivityFilters.apply(
        items,
        filter,
        ZoneOffset.UTC,
        today,
        type = { it.type },
        startTime = { it.day.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli() },
        gearIds = { it.gear },
    ).map { it.id }

    @Test
    fun noFilterKeepsEverything() {
        assertFalse(ActivityFilter().isActive)
        assertEquals(listOf(1L, 2L, 3L, 4L), ids(ActivityFilter()))
    }

    @Test
    fun types() {
        assertEquals(listOf(1L, 3L), ids(ActivityFilter(types = TriFilter(include = setOf(ActivityType.RUN)))))
    }

    @Test
    fun periods() {
        assertEquals(listOf(1L, 2L), ids(ActivityFilter(period = FilterPeriod.LAST_7_DAYS)))
        assertEquals(listOf(1L, 2L, 3L), ids(ActivityFilter(period = FilterPeriod.LAST_30_DAYS)))
        assertEquals(listOf(1L, 2L, 3L), ids(ActivityFilter(period = FilterPeriod.THIS_YEAR)))
    }

    @Test
    fun customDatesAreInclusiveAndMayBeOpen() {
        val filter = ActivityFilter(period = FilterPeriod.CUSTOM, from = today.minusDays(20), to = today.minusDays(3))
        assertEquals(listOf(2L, 3L), ids(filter))
        assertEquals(listOf(4L), ids(ActivityFilter(period = FilterPeriod.CUSTOM, to = LocalDate.of(2026, 1, 1))))
    }

    @Test
    fun gearMatchesAnyChosen() {
        assertEquals(listOf(1L, 4L), ids(ActivityFilter(gearIds = TriFilter(include = setOf(10)))))
        assertEquals(listOf(1L, 2L, 4L), ids(ActivityFilter(gearIds = TriFilter(include = setOf(10, 20)))))
    }

    @Test
    fun filtersCombine() {
        val filter = ActivityFilter(types = TriFilter(include = setOf(ActivityType.RUN)), period = FilterPeriod.LAST_7_DAYS, gearIds = TriFilter(include = setOf(10)))
        assertEquals(listOf(1L), ids(filter))
        assertEquals(3, filter.activeCount)
    }

    @Test
    fun healthStatusOf() {
        assertEquals(HealthStatus.NOT_SHARED, HealthStatus.of(null, null, hasPoints = true, routeRequested = false))
        assertEquals(HealthStatus.SHARED, HealthStatus.of("EXPORTED", "SYNCED", hasPoints = true, routeRequested = false))
        assertEquals(HealthStatus.SYNC_FAILED, HealthStatus.of("EXPORTED", "FAILED", hasPoints = true, routeRequested = false))
        assertEquals(HealthStatus.IMPORTED_WITH_ROUTE, HealthStatus.of("IMPORTED", "SYNCED", hasPoints = true, routeRequested = false))
        assertEquals(HealthStatus.ROUTE_NOT_REQUESTED, HealthStatus.of("IMPORTED", "SYNCED", hasPoints = false, routeRequested = false))
        assertEquals(HealthStatus.ROUTE_NOT_SHARED, HealthStatus.of("IMPORTED", "SYNCED", hasPoints = false, routeRequested = true))
    }

    @Test
    fun healthStatusFilterMatchesAnyChosen() {
        val statuses = mapOf(1L to HealthStatus.SHARED, 2L to HealthStatus.ROUTE_NOT_REQUESTED, 3L to HealthStatus.NOT_SHARED)
        fun ids(chosen: Set<HealthStatus>) = ActivityFilters.apply(
            items,
            ActivityFilter(healthStatuses = TriFilter(include = chosen)),
            ZoneOffset.UTC,
            today,
            type = { it.type },
            startTime = { it.day.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli() },
            gearIds = { it.gear },
            healthStatus = { statuses[it.id] ?: HealthStatus.NOT_SHARED },
        ).map { it.id }
        assertEquals(listOf(2L), ids(setOf(HealthStatus.ROUTE_NOT_REQUESTED)))
        assertEquals(listOf(1L, 3L, 4L), ids(setOf(HealthStatus.SHARED, HealthStatus.NOT_SHARED)))
    }

    @Test
    fun sourceFilter() {
        val sources = mapOf(2L to "Samsung Health", 4L to "Fitbit")
        fun ids(chosen: Set<String>) = ActivityFilters.apply(
            items,
            ActivityFilter(sources = TriFilter(include = chosen)),
            ZoneOffset.UTC,
            today,
            type = { it.type },
            startTime = { it.day.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli() },
            gearIds = { it.gear },
            source = { sources[it.id] ?: ActivityFilters.GURU_SOURCE },
        ).map { it.id }
        assertEquals(listOf(2L), ids(setOf("Samsung Health")))
        assertEquals(listOf(1L, 3L), ids(setOf(ActivityFilters.GURU_SOURCE)))
        assertEquals(listOf(2L, 4L), ids(setOf("Samsung Health", "Fitbit")))
        assertEquals(1, ActivityFilter(sources = TriFilter(include = setOf("Fitbit"))).activeCount)
        assertEquals("From Fitbit", ActivityFilters.sourceLabel("Fitbit"))
    }

    @Test
    fun triStateCycles() {
        val filter = TriFilter<ActivityType>()
        val included = filter.cycle(ActivityType.RUN)
        assertEquals(TriState.INCLUDE, included.state(ActivityType.RUN))
        val excluded = included.cycle(ActivityType.RUN)
        assertEquals(TriState.EXCLUDE, excluded.state(ActivityType.RUN))
        assertEquals(TriFilter<ActivityType>(), excluded.cycle(ActivityType.RUN))
    }

    @Test
    fun excludeDropsMatches() {
        assertEquals(listOf(2L, 4L), ids(ActivityFilter(types = TriFilter(exclude = setOf(ActivityType.RUN)))))
        // Activities using gear 20 are dropped, whatever else they used.
        assertEquals(listOf(1L, 3L), ids(ActivityFilter(gearIds = TriFilter(exclude = setOf(20L)))))
        // Include and exclude combine: runs and walks, but not with gear 10.
        val filter = ActivityFilter(
            types = TriFilter(include = setOf(ActivityType.RUN, ActivityType.WALK)),
            gearIds = TriFilter(exclude = setOf(10L)),
        )
        assertEquals(listOf(3L), ids(filter))
        assertEquals(2, filter.activeCount)
    }
}
