package com.madeso.guru.domain

import androidx.health.connect.client.records.ExerciseSessionRecord as E

/**
 * The categories and types a fresh install starts with, and that "Restore default types" brings back.
 * Their keys are stored in existing data, so they must not change.
 */
object BuiltInActivityTypes {
    const val FOOT = "FOOT"
    const val CYCLE = "CYCLE"
    const val WINTER = "WINTER"
    const val OTHER = "OTHER"

    val categories = listOf(
        ActivityCategory(FOOT, "Foot", "directions_run"),
        ActivityCategory(CYCLE, "Cycle", "directions_bike"),
        ActivityCategory(WINTER, "Winter", "downhill_skiing"),
        ActivityCategory(OTHER, "Other", "sports"),
    )

    private fun type(
        type: ActivityType,
        label: String,
        category: String,
        icon: String,
        met: Double,
        exerciseType: Int,
        showsSpeed: Boolean = category != FOOT,
        countsSteps: Boolean = category == FOOT || category == OTHER,
        formula: EnergyFormula = EnergyFormula.MET,
    ) = ActivityTypeInfo(type.name, label, category, icon, met, showsSpeed, countsSteps, formula, exerciseType)

    val types: List<ActivityTypeInfo> = listOf(
        type(ActivityType.RUN, "Run", FOOT, "directions_run", 9.8, E.EXERCISE_TYPE_RUNNING, formula = EnergyFormula.RUNNING),
        type(ActivityType.HIKE, "Hike", FOOT, "hiking", 6.0, E.EXERCISE_TYPE_HIKING),
        type(ActivityType.TRAIL_RUN, "Trail Run", FOOT, "terrain", 9.0, E.EXERCISE_TYPE_RUNNING, formula = EnergyFormula.RUNNING),
        type(ActivityType.WHEELCHAIR, "Wheelchair", FOOT, "accessible_forward", 4.0, E.EXERCISE_TYPE_WHEELCHAIR, countsSteps = false),
        type(ActivityType.WALK, "Walk", FOOT, "directions_walk", 3.5, E.EXERCISE_TYPE_WALKING, formula = EnergyFormula.WALKING),

        type(ActivityType.CYCLE, "Ride", CYCLE, "directions_bike", 7.5, E.EXERCISE_TYPE_BIKING),
        type(ActivityType.E_BIKE_RIDE, "E-Bike Ride", CYCLE, "electric_bike", 4.0, E.EXERCISE_TYPE_BIKING),
        type(ActivityType.MOUNTAIN_BIKE_RIDE, "Mountain Bike Ride", CYCLE, "pedal_bike", 8.5, E.EXERCISE_TYPE_BIKING),
        type(ActivityType.E_MOUNTAIN_BIKE_RIDE, "E-Mountain Bike Ride", CYCLE, "electric_bike", 5.0, E.EXERCISE_TYPE_BIKING),
        type(ActivityType.GRAVEL_RIDE, "Gravel Ride", CYCLE, "directions_bike", 8.0, E.EXERCISE_TYPE_BIKING),
        type(ActivityType.VELOMOBILE, "Velomobile", CYCLE, "pedal_bike", 7.0, E.EXERCISE_TYPE_BIKING),
        type(ActivityType.HANDCYCLE, "Handcycle", CYCLE, "accessible", 6.0, E.EXERCISE_TYPE_BIKING),

        type(ActivityType.ICE_SKATE, "Ice Skate", WINTER, "ice_skating", 7.0, E.EXERCISE_TYPE_SKATING),
        type(ActivityType.NORDIC_SKI, "Nordic Ski", WINTER, "nordic_walking", 9.0, E.EXERCISE_TYPE_SKIING),
        type(ActivityType.ALPINE_SKI, "Alpine Ski", WINTER, "downhill_skiing", 5.3, E.EXERCISE_TYPE_SKIING),
        type(ActivityType.SNOWBOARD, "Snowboard", WINTER, "snowboarding", 5.3, E.EXERCISE_TYPE_SNOWBOARDING),
        type(ActivityType.BACKCOUNTRY_SKI, "Backcountry Ski", WINTER, "downhill_skiing", 9.0, E.EXERCISE_TYPE_SKIING),
        type(ActivityType.SNOWSHOE, "Snowshoe", WINTER, "snowshoeing", 6.8, E.EXERCISE_TYPE_SNOWSHOEING, showsSpeed = false, countsSteps = true),

        type(ActivityType.GOLF, "Golf", OTHER, "sports_golf", 4.8, E.EXERCISE_TYPE_GOLF),
        type(ActivityType.BADMINTON, "Badminton", OTHER, "sports_tennis", 5.5, E.EXERCISE_TYPE_BADMINTON),
        type(ActivityType.ELLIPTICAL, "Elliptical", OTHER, "fitness_center", 5.0, E.EXERCISE_TYPE_ELLIPTICAL),
        type(ActivityType.BASKETBALL, "Basketball", OTHER, "sports_basketball", 6.5, E.EXERCISE_TYPE_BASKETBALL),
        type(ActivityType.INLINE_SKATE, "Inline Skate", OTHER, "roller_skating", 7.5, E.EXERCISE_TYPE_SKATING),
        type(ActivityType.SKATEBOARDING, "Skateboarding", OTHER, "skateboarding", 5.0, E.EXERCISE_TYPE_OTHER_WORKOUT),
        type(ActivityType.TENNIS, "Tennis", OTHER, "sports_tennis", 7.3, E.EXERCISE_TYPE_TENNIS),
        type(ActivityType.STAIR_STEPPER, "Stair Stepper", OTHER, "stairs", 9.0, E.EXERCISE_TYPE_STAIR_CLIMBING_MACHINE),
        type(ActivityType.PADEL, "Padel", OTHER, "sports_tennis", 6.0, E.EXERCISE_TYPE_OTHER_WORKOUT),
        type(ActivityType.ROCK_CLIMB, "Rock Climb", OTHER, "landscape", 8.0, E.EXERCISE_TYPE_ROCK_CLIMBING),
        type(ActivityType.FOOTBALL, "Football (Soccer)", OTHER, "sports_soccer", 7.0, E.EXERCISE_TYPE_SOCCER),
        type(ActivityType.PICKLEBALL, "Pickleball", OTHER, "sports_tennis", 4.1, E.EXERCISE_TYPE_OTHER_WORKOUT),
        type(ActivityType.WEIGHT_TRAINING, "Weight Training", OTHER, "fitness_center", 5.0, E.EXERCISE_TYPE_WEIGHTLIFTING),
        type(ActivityType.VOLLEYBALL, "Volleyball", OTHER, "sports_volleyball", 4.0, E.EXERCISE_TYPE_VOLLEYBALL),
        type(ActivityType.ROLLER_SKI, "Roller Ski", OTHER, "nordic_walking", 9.0, E.EXERCISE_TYPE_SKIING),
        type(ActivityType.SQUASH, "Squash", OTHER, "sports_tennis", 7.3, E.EXERCISE_TYPE_SQUASH),
        type(ActivityType.CROSSFIT, "Crossfit", OTHER, "sports_gymnastics", 8.0, E.EXERCISE_TYPE_HIGH_INTENSITY_INTERVAL_TRAINING),
        type(ActivityType.YOGA, "Yoga", OTHER, "self_improvement", 2.5, E.EXERCISE_TYPE_YOGA),
        type(ActivityType.DANCE, "Dance", OTHER, "nightlife", 5.0, E.EXERCISE_TYPE_DANCING),
        type(ActivityType.TABLE_TENNIS, "Table Tennis", OTHER, "sports_tennis", 4.0, E.EXERCISE_TYPE_TABLE_TENNIS),
        type(ActivityType.PILATES, "Pilates", OTHER, "self_improvement", 3.0, E.EXERCISE_TYPE_PILATES),
        type(ActivityType.RACQUETBALL, "Racquetball", OTHER, "sports_tennis", 7.0, E.EXERCISE_TYPE_RACQUETBALL),
        type(ActivityType.HIIT, "HIIT", OTHER, "sports_gymnastics", 8.0, E.EXERCISE_TYPE_HIGH_INTENSITY_INTERVAL_TRAINING),
        type(ActivityType.CRICKET, "Cricket", OTHER, "sports_cricket", 4.8, E.EXERCISE_TYPE_CRICKET),
        type(ActivityType.OTHER, "Other", OTHER, "sports", 5.0, E.EXERCISE_TYPE_OTHER_WORKOUT),
    )

    val catalog = ActivityTypeCatalog(categories, types)

    /**
     * Health Connect types that several built-in types export as, or that have no type of their own, resolved
     * to the most common type when importing.
     */
    val preferredImport: Map<Int, ActivityType> = mapOf(
        E.EXERCISE_TYPE_RUNNING to ActivityType.RUN,
        E.EXERCISE_TYPE_RUNNING_TREADMILL to ActivityType.RUN,
        E.EXERCISE_TYPE_BIKING to ActivityType.CYCLE,
        E.EXERCISE_TYPE_BIKING_STATIONARY to ActivityType.CYCLE,
        E.EXERCISE_TYPE_SKATING to ActivityType.ICE_SKATE,
        E.EXERCISE_TYPE_SKIING to ActivityType.NORDIC_SKI,
        E.EXERCISE_TYPE_HIGH_INTENSITY_INTERVAL_TRAINING to ActivityType.HIIT,
        E.EXERCISE_TYPE_STRENGTH_TRAINING to ActivityType.WEIGHT_TRAINING,
        E.EXERCISE_TYPE_OTHER_WORKOUT to ActivityType.OTHER,
        E.EXERCISE_TYPE_ICE_SKATING to ActivityType.ICE_SKATE,
        E.EXERCISE_TYPE_STAIR_CLIMBING to ActivityType.STAIR_STEPPER,
    )
}