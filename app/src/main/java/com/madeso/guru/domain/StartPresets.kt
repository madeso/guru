package com.madeso.guru.domain

/**
 * Icons a start preset can show. Persisted by [name]; [ACTIVITY] means "use the activity type's icon".
 */
enum class PresetIcon(val label: String) {
    ACTIVITY("Activity"),
    STAR("Star"),
    HEART("Heart"),
    HOME("Home"),
    WORK("Work"),
    SCHOOL("School"),
    SUN("Sun"),
    MOON("Moon"),
    FIRE("Fire"),
    TROPHY("Trophy"),
    TIMER("Timer"),
    PARK("Park"),
    WATER("Water"),
    PET("Pet"),
    BOLT("Bolt"),
    FLAG("Flag"),
    ;

    companion object {
        fun fromName(name: String?): PresetIcon = entries.firstOrNull { it.name == name } ?: ACTIVITY
    }
}

/** The start options a preset fills in on the Track screen. */
data class StartSelection(val type: ActivityType, val routeId: Long?, val gearIds: Set<Long>)

/** A preset applied to what currently exists, with notes about what had to be left out. */
data class ResolvedPreset(val selection: StartSelection, val warnings: List<String>)

object StartPresets {
    fun encodeGearIds(ids: Collection<Long>): String = ids.sorted().joinToString(",")

    fun decodeGearIds(value: String): Set<Long> =
        value.split(',').mapNotNull { it.trim().toLongOrNull() }.toSet()

    /**
     * Drops a route that no longer exists and gear that was deleted or retired ([availableGearIds]
     * holds usable gear only), describing each omission.
     */
    fun resolve(
        type: ActivityType,
        routeId: Long?,
        gearIds: Set<Long>,
        existingRouteIds: Set<Long>,
        availableGearIds: Set<Long>,
    ): ResolvedPreset {
        val warnings = mutableListOf<String>()
        val route = routeId?.takeIf { it in existingRouteIds }
        if (routeId != null && route == null) warnings += "Route no longer exists"
        val gear = gearIds.filter { it in availableGearIds }.toSet()
        val missing = gearIds.size - gear.size
        if (missing > 0) warnings += if (missing == 1) "1 gear item unavailable" else "$missing gear items unavailable"
        return ResolvedPreset(StartSelection(type, route, gear), warnings)
    }
}
