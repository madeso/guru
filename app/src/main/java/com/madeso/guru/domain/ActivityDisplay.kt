package com.madeso.guru.domain

import java.time.LocalTime

/** Part of the day an activity started in, for titles like "Morning run". */
enum class TimeOfDay(val label: String) {
    MORNING("Morning"),
    MIDDAY("Midday"),
    AFTERNOON("Afternoon"),
    EVENING("Evening"),
    NIGHT("Night"),
    ;

    companion object {
        fun of(time: LocalTime): TimeOfDay = when (time.hour) {
            in 5..10 -> MORNING
            in 11..13 -> MIDDAY
            in 14..17 -> AFTERNOON
            in 18..21 -> EVENING
            else -> NIGHT
        }
    }
}

/** What an activity row shows in one of its info slots. Persisted by [name]. */
enum class RowField(val label: String) {
    NONE("Nothing"),
    DISTANCE("Distance"),
    DURATION("Duration"),
    START_TIME("Start time"),
    END_TIME("End time"),
    CALORIES("Calories"),
    STEPS("Steps"),
    AVG_SPEED("Average speed"),
    HEALTH_CONNECT("Health Connect status"),
    GEAR("Gear"),
}

/** Whether activity rows with GPS points show their track under the details. Persisted by [name]. */
enum class RowMap(val label: String) {
    NONE("No map"),
    TRACK("Track only"),
    MAP("Track on a map"),
}

/** How activity rows are titled and which fields their three info slots show. */
data class ActivityRowSettings(
    val timeOfDay: Boolean = false,
    /** Use the name of the followed route, when it was saved, instead of the activity type. */
    val routeName: Boolean = true,
    val bottomLeft: RowField = RowField.START_TIME,
    val topRight: RowField = RowField.DISTANCE,
    val bottomRight: RowField = RowField.DURATION,
    val map: RowMap = RowMap.NONE,
)

object ActivityDisplay {
    /**
     * The row title: the followed route's name when [settings] asks for it and there is one, otherwise the type,
     * prefixed with the time of day when asked ("Morning run"). Acronyms like HIIT keep their capitals.
     */
    fun title(type: ActivityType, start: LocalTime, routeName: String?, settings: ActivityRowSettings): String {
        routeName?.takeIf { settings.routeName && it.isNotBlank() }?.let { return it }
        if (!settings.timeOfDay) return type.label
        val label = if (type.label.length > 1 && type.label == type.label.uppercase()) type.label else type.label.replaceFirstChar { it.lowercase() }
        return "${TimeOfDay.of(start).label} $label"
    }
}
