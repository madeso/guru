package com.madeso.guru.domain

/**
 * The start options a preset fills in on the Track screen; [countdownSeconds] and [encouragement] null keep the
 * current countdown and encouragement setting.
 */
data class StartSelection(
    val type: ActivityType,
    val routeId: Long?,
    val gearIds: Set<Long>,
    val intervalId: Long? = null,
    val goal: ActivityGoal? = null,
    val countdownSeconds: Int? = null,
    val encouragement: Boolean? = null,
    /** How often, when [encouragement] is on; null keeps the current setting. */
    val encouragementDistanceMeters: Int? = null,
    val encouragementMinutes: Int? = null,
)

/** A preset applied to what currently exists, with notes about what had to be left out. */
data class ResolvedPreset(val selection: StartSelection, val warnings: List<String>)

object StartPresets {
    /**
     * [DisplayIcon] ids for the names of the old `PresetIcon` enum. `ACTIVITY` meant the activity type's
     * icon, now an empty icon.
     */
    val LEGACY_ICONS: Map<String, String?> = mapOf(
        "ACTIVITY" to "", "STAR" to "star", "HEART" to "favorite", "HOME" to "home", "WORK" to "work",
        "SCHOOL" to "school", "SUN" to "wb_sunny", "MOON" to "bedtime", "FIRE" to "local_fire_department",
        "TROPHY" to "emoji_events", "TIMER" to "timer", "PARK" to "park", "WATER" to "water_drop",
        "PET" to "pets", "BOLT" to "bolt", "FLAG" to "flag",
    )

    /** The preset's own icon, or null to show the activity type's. */
    fun icon(stored: String?): DisplayIcon? = DisplayIcon.fromStored(stored)

    fun encodeGearIds(ids: Collection<Long>): String = ids.sorted().joinToString(",")

    fun decodeGearIds(value: String): Set<Long> =
        value.split(',').mapNotNull { it.trim().toLongOrNull() }.toSet()

    private const val FIELD = ''

    /**
     * The start screen's last type, route, gear and interval, kept so reopening the app shows them again
     * instead of the defaults. Goals and countdowns have their own settings.
     */
    fun encodeLast(selection: StartSelection): String = listOf(
        selection.type.name,
        selection.routeId?.toString().orEmpty(),
        encodeGearIds(selection.gearIds),
        selection.intervalId?.toString().orEmpty(),
    ).joinToString(FIELD.toString())

    /** Null when nothing was kept or its type no longer exists ([typeOf] returns null). */
    fun decodeLast(text: String?, typeOf: (String) -> ActivityType? = ActivityType::fromName): StartSelection? {
        val fields = text?.split(FIELD)?.takeIf { it.size >= 4 } ?: return null
        val type = typeOf(fields[0]) ?: return null
        return StartSelection(
            type = type,
            routeId = fields[1].toLongOrNull(),
            gearIds = decodeGearIds(fields[2]),
            intervalId = fields[3].toLongOrNull(),
        )
    }

    /**
     * Drops a route or interval that no longer exists and gear that was deleted or retired
     * ([availableGearIds] holds usable gear only), describing each omission. A goal is only kept
     * without an interval, as on the Track screen.
     */
    fun resolve(
        selection: StartSelection,
        existingRouteIds: Set<Long>,
        availableGearIds: Set<Long>,
        existingIntervalIds: Set<Long> = emptySet(),
    ): ResolvedPreset {
        val warnings = mutableListOf<String>()
        val route = selection.routeId?.takeIf { it in existingRouteIds }
        if (selection.routeId != null && route == null) warnings += "Route no longer exists"
        val interval = selection.intervalId?.takeIf { it in existingIntervalIds }
        if (selection.intervalId != null && interval == null) warnings += "Interval no longer exists"
        val gear = selection.gearIds.filter { it in availableGearIds }.toSet()
        val missing = selection.gearIds.size - gear.size
        if (missing > 0) warnings += if (missing == 1) "1 gear item unavailable" else "$missing gear items unavailable"
        val goal = selection.goal?.takeIf { it.isSet && interval == null }
        return ResolvedPreset(selection.copy(routeId = route, gearIds = gear, intervalId = interval, goal = goal), warnings)
    }
}
