package com.madeso.guru.domain

import androidx.health.connect.client.records.ExerciseSessionRecord

/**
 * Data that can be shared with Health Connect; each is opted into separately. Persisted by [name].
 * Everything except [SESSION] is attached to a session, so it requires [SESSION] to be shared too.
 */
enum class HealthDataType(val label: String, val description: String, val estimated: Boolean = false) {
    SESSION("Exercise sessions", "Activity type, start and end time"),
    ROUTE("GPS routes", "Where you went during the activity"),
    DISTANCE("Distance", "Distance covered"),
    HEART_RATE("Heart rate", "Samples from your heart rate sensor"),
    STEPS("Steps", "From the phone's step counter", estimated = true),
    CALORIES("Active calories", "Estimated from activity, body profile and heart rate", estimated = true),
}

/** What happens in Health Connect when an exported activity is deleted in Guru. Persisted by [name]. */
enum class HealthDeleteBehavior(val label: String) {
    ASK("Ask"),
    DELETE("Delete there too"),
    KEEP("Keep there"),
}

/** Whether a data type actually reaches Health Connect. */
enum class ShareState(val label: String, val shared: Boolean = false) {
    SHARED("Shared", shared = true),
    OFF("Not shared"),
    NOT_ALLOWED("Not shared: not allowed in Health Connect"),
    NEEDS_SESSIONS("Not shared: needs exercise sessions"),
}

/** Whether a Health Connect workout comes with a GPS route Guru can read. */
enum class RouteAvailability(val label: String) {
    POINTS("Route"),
    NEEDS_CONSENT("Route (needs your consent)"),
    NONE("No route"),
}

/** One app's version of a workout in Health Connect, to choose between versions of the same workout. */
data class SessionCandidate(
    val id: String,
    val start: Long,
    val end: Long,
    /** Name of the app that wrote it. */
    val app: String,
    val route: RouteAvailability,
)

/** One app's copy of a workout, with the kinds of data it has ([RouteAvailability] decides [HealthDataType.ROUTE]). */
data class MergeCandidate(val id: String, val app: String, val types: Set<HealthDataType>, val route: RouteAvailability)

/**
 * Which copy of a workout supplies what: [base] gives the activity type and times, and each [sources] entry the
 * session id a kind of data comes from (null: none).
 */
data class MergeChoice(val base: String, val sources: Map<HealthDataType, String?>) {
    companion object {
        /** Data that can come from a different app than the workout itself. */
        val MERGEABLE = listOf(
            HealthDataType.ROUTE,
            HealthDataType.HEART_RATE,
            HealthDataType.DISTANCE,
            HealthDataType.STEPS,
            HealthDataType.CALORIES,
        )

        /** Everything from one copy. */
        fun single(id: String) = MergeChoice(id, MERGEABLE.associateWith { id })
    }
}

object HealthSync {
    /**
     * A starting point for combining [candidates] (best first): each kind of data from [base] when it has it,
     * otherwise from the first copy that does. A readable route beats one that needs consent.
     */
    fun defaultMerge(candidates: List<MergeCandidate>, base: String): MergeChoice {
        val baseCandidate = candidates.firstOrNull { it.id == base }
        val sources = MergeChoice.MERGEABLE.associateWith { type ->
            if (type == HealthDataType.ROUTE) {
                candidates.filter { it.route != RouteAvailability.NONE }
                    .minByOrNull { if (it.id == base) -1 else it.route.ordinal }?.id
            } else if (baseCandidate != null && type in baseCandidate.types) {
                base
            } else {
                candidates.firstOrNull { type in it.types }?.id
            }
        }
        return MergeChoice(base, sources)
    }

    /** Stores which app supplied which data of a combined workout, e.g. "ROUTE=Strava;HEART_RATE=Fitbit". */
    fun encodeParts(parts: Map<HealthDataType, String>): String =
        parts.entries.sortedBy { it.key.ordinal }.joinToString(";") { "${it.key.name}=${it.value.replace(";", ",")}" }

    fun decodeParts(value: String?): Map<HealthDataType, String> =
        value.orEmpty().split(';').mapNotNull { part ->
            val type = HealthDataType.entries.firstOrNull { it.name == part.substringBefore('=', "") }
            val app = part.substringAfter('=', "")
            if (type == null || app.isBlank()) null else type to app
        }.toMap()

    /** E.g. "GPS routes from Strava, heart rate from Fitbit". */
    fun describeParts(parts: Map<HealthDataType, String>): String =
        parts.entries.sortedBy { it.key.ordinal }.joinToString(", ") { (type, app) ->
            val name = type.label.replaceFirstChar { it.lowercase() }
            "$name from $app"
        }.replaceFirstChar { it.uppercase() }

    /**
     * Best version first: from [preferredApp], then with a route Guru can read, then one needing consent, then
     * the longest.
     */
    fun candidateOrder(preferredApp: String?): Comparator<SessionCandidate> =
        compareBy<SessionCandidate> { preferredApp == null || it.app != preferredApp }
            .thenBy { it.route.ordinal }
            .thenByDescending { it.end - it.start }

    /** Whether [type] is written, given the types the user [enabled] and those Health Connect [granted]. */
    fun shareState(type: HealthDataType, enabled: Set<HealthDataType>, granted: Set<HealthDataType>): ShareState = when {
        type !in enabled -> ShareState.OFF
        type !in granted -> ShareState.NOT_ALLOWED
        type != HealthDataType.SESSION && HealthDataType.SESSION !in typesToWrite(enabled, granted) -> ShareState.NEEDS_SESSIONS
        else -> ShareState.SHARED
    }

    /**
     * Applies a tap on [type] to [selection]: every type is part of an exercise session, so choosing a type
     * also chooses sessions, and dropping sessions drops everything.
     */
    fun toggle(selection: Set<HealthDataType>, type: HealthDataType, on: Boolean): Set<HealthDataType> = when {
        on -> selection + type + HealthDataType.SESSION
        type == HealthDataType.SESSION -> emptySet()
        else -> selection - type
    }

    /** Health Connect only lets apps read older data with an extra permission. */
    const val DEFAULT_IMPORT_DAYS = 30L

    /** Heart rate samples per Health Connect record. */
    const val HEART_RATE_CHUNK = 1000

    /** Types that will actually be written: opted in, permitted, and attached to a permitted session. */
    fun typesToWrite(enabled: Set<HealthDataType>, granted: Set<HealthDataType>): Set<HealthDataType> {
        val allowed = enabled intersect granted
        return if (HealthDataType.SESSION in allowed) allowed else emptySet()
    }

    /** Stable id so re-exporting an activity updates its records instead of duplicating them. */
    fun clientRecordId(activityId: Long, kind: String, index: Int = 0): String =
        if (index == 0) "guru-$activityId-$kind" else "guru-$activityId-$kind-$index"

    fun exerciseType(type: ActivityType): Int = type.info.exerciseType

    /** Readable names of Health Connect exercise types, for showing how an imported workout was labeled. */
    private val exerciseTypeNames: Map<Int, String> = mapOf(
        ExerciseSessionRecord.EXERCISE_TYPE_OTHER_WORKOUT to "Other workout",
        ExerciseSessionRecord.EXERCISE_TYPE_BADMINTON to "Badminton",
        ExerciseSessionRecord.EXERCISE_TYPE_BASEBALL to "Baseball",
        ExerciseSessionRecord.EXERCISE_TYPE_BASKETBALL to "Basketball",
        ExerciseSessionRecord.EXERCISE_TYPE_BIKING to "Biking",
        ExerciseSessionRecord.EXERCISE_TYPE_BIKING_STATIONARY to "Biking stationary",
        ExerciseSessionRecord.EXERCISE_TYPE_BOOT_CAMP to "Boot camp",
        ExerciseSessionRecord.EXERCISE_TYPE_BOXING to "Boxing",
        ExerciseSessionRecord.EXERCISE_TYPE_CALISTHENICS to "Calisthenics",
        ExerciseSessionRecord.EXERCISE_TYPE_CRICKET to "Cricket",
        ExerciseSessionRecord.EXERCISE_TYPE_DANCING to "Dancing",
        ExerciseSessionRecord.EXERCISE_TYPE_ELLIPTICAL to "Elliptical",
        ExerciseSessionRecord.EXERCISE_TYPE_EXERCISE_CLASS to "Exercise class",
        ExerciseSessionRecord.EXERCISE_TYPE_FENCING to "Fencing",
        ExerciseSessionRecord.EXERCISE_TYPE_FOOTBALL_AMERICAN to "Football american",
        ExerciseSessionRecord.EXERCISE_TYPE_FOOTBALL_AUSTRALIAN to "Football australian",
        ExerciseSessionRecord.EXERCISE_TYPE_FRISBEE_DISC to "Frisbee disc",
        ExerciseSessionRecord.EXERCISE_TYPE_GOLF to "Golf",
        ExerciseSessionRecord.EXERCISE_TYPE_GUIDED_BREATHING to "Guided breathing",
        ExerciseSessionRecord.EXERCISE_TYPE_GYMNASTICS to "Gymnastics",
        ExerciseSessionRecord.EXERCISE_TYPE_HANDBALL to "Handball",
        ExerciseSessionRecord.EXERCISE_TYPE_HIGH_INTENSITY_INTERVAL_TRAINING to "HIIT",
        ExerciseSessionRecord.EXERCISE_TYPE_HIKING to "Hiking",
        ExerciseSessionRecord.EXERCISE_TYPE_ICE_HOCKEY to "Ice hockey",
        ExerciseSessionRecord.EXERCISE_TYPE_ICE_SKATING to "Ice skating",
        ExerciseSessionRecord.EXERCISE_TYPE_MARTIAL_ARTS to "Martial arts",
        ExerciseSessionRecord.EXERCISE_TYPE_PADDLING to "Paddling",
        ExerciseSessionRecord.EXERCISE_TYPE_PARAGLIDING to "Paragliding",
        ExerciseSessionRecord.EXERCISE_TYPE_PILATES to "Pilates",
        ExerciseSessionRecord.EXERCISE_TYPE_RACQUETBALL to "Racquetball",
        ExerciseSessionRecord.EXERCISE_TYPE_ROCK_CLIMBING to "Rock climbing",
        ExerciseSessionRecord.EXERCISE_TYPE_ROLLER_HOCKEY to "Roller hockey",
        ExerciseSessionRecord.EXERCISE_TYPE_ROWING to "Rowing",
        ExerciseSessionRecord.EXERCISE_TYPE_ROWING_MACHINE to "Rowing machine",
        ExerciseSessionRecord.EXERCISE_TYPE_RUGBY to "Rugby",
        ExerciseSessionRecord.EXERCISE_TYPE_RUNNING to "Running",
        ExerciseSessionRecord.EXERCISE_TYPE_RUNNING_TREADMILL to "Running treadmill",
        ExerciseSessionRecord.EXERCISE_TYPE_SAILING to "Sailing",
        ExerciseSessionRecord.EXERCISE_TYPE_SCUBA_DIVING to "Scuba diving",
        ExerciseSessionRecord.EXERCISE_TYPE_SKATING to "Skating",
        ExerciseSessionRecord.EXERCISE_TYPE_SKIING to "Skiing",
        ExerciseSessionRecord.EXERCISE_TYPE_SNOWBOARDING to "Snowboarding",
        ExerciseSessionRecord.EXERCISE_TYPE_SNOWSHOEING to "Snowshoeing",
        ExerciseSessionRecord.EXERCISE_TYPE_SOCCER to "Soccer",
        ExerciseSessionRecord.EXERCISE_TYPE_SOFTBALL to "Softball",
        ExerciseSessionRecord.EXERCISE_TYPE_SQUASH to "Squash",
        ExerciseSessionRecord.EXERCISE_TYPE_STAIR_CLIMBING to "Stair climbing",
        ExerciseSessionRecord.EXERCISE_TYPE_STAIR_CLIMBING_MACHINE to "Stair climbing machine",
        ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING to "Strength training",
        ExerciseSessionRecord.EXERCISE_TYPE_STRETCHING to "Stretching",
        ExerciseSessionRecord.EXERCISE_TYPE_SURFING to "Surfing",
        ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_OPEN_WATER to "Swimming open water",
        ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_POOL to "Swimming pool",
        ExerciseSessionRecord.EXERCISE_TYPE_TABLE_TENNIS to "Table tennis",
        ExerciseSessionRecord.EXERCISE_TYPE_TENNIS to "Tennis",
        ExerciseSessionRecord.EXERCISE_TYPE_VOLLEYBALL to "Volleyball",
        ExerciseSessionRecord.EXERCISE_TYPE_WALKING to "Walking",
        ExerciseSessionRecord.EXERCISE_TYPE_WATER_POLO to "Water polo",
        ExerciseSessionRecord.EXERCISE_TYPE_WEIGHTLIFTING to "Weightlifting",
        ExerciseSessionRecord.EXERCISE_TYPE_WHEELCHAIR to "Wheelchair",
        ExerciseSessionRecord.EXERCISE_TYPE_YOGA to "Yoga",
    )

    fun exerciseTypeName(exerciseType: Int): String =
        exerciseTypeNames[exerciseType] ?: "Health Connect exercise type $exerciseType"

    /** Every named Health Connect exercise type, by name, for choosing a mapping. */
    val exerciseTypes: List<Pair<Int, String>> = exerciseTypeNames.entries.map { it.key to it.value }.sortedBy { it.second }

    /**
     * Why an imported workout of [exerciseType] ended up as the fallback type (Other), or null when it got a
     * real type. Shown as a sync warning and on the activity, so the user can pick the right type.
     */
    fun importWarning(exerciseType: Int, catalog: ActivityTypeCatalog = ActivityTypes.catalog): String? = when {
        activityType(exerciseType, catalog) != catalog.fallback -> null
        exerciseType == ExerciseSessionRecord.EXERCISE_TYPE_OTHER_WORKOUT ->
            "The source app didn't say what kind of workout this was, so it was imported as ${catalog.fallback.label}"
        else -> "Guru has no type matching \"${exerciseTypeName(exerciseType)}\", so it was imported as ${catalog.fallback.label}"
    }

    /** The Guru type an imported workout of [exerciseType] gets: the user's choice, else [defaultActivityType]. */
    fun activityType(exerciseType: Int, catalog: ActivityTypeCatalog = ActivityTypes.catalog): ActivityType =
        catalog.importOverrides[exerciseType]?.let(::ActivityType)?.takeIf { catalog.has(it) }
            ?: defaultActivityType(exerciseType, catalog)

    /**
     * The type used when the user chose nothing: the most common built-in type for it if it still exists, else
     * the first type exported as [exerciseType], else the fallback.
     */
    fun defaultActivityType(exerciseType: Int, catalog: ActivityTypeCatalog = ActivityTypes.catalog): ActivityType =
        BuiltInActivityTypes.preferredImport[exerciseType]?.takeIf { catalog.has(it) }
            ?: catalog.infos.firstOrNull { it.exerciseType == exerciseType }?.type
            ?: catalog.fallback
}
