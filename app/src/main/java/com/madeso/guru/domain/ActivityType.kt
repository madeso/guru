package com.madeso.guru.domain

enum class ActivityCategory(val label: String) {
    FOOT("Foot"),
    CYCLE("Cycle"),
    WINTER("Winter"),
    OTHER("Other"),
}

/**
 * Persisted by [name], so existing constants must not be renamed or removed.
 * [showsSpeed] selects speed over pace in stats.
 */
enum class ActivityType(
    val label: String,
    val category: ActivityCategory,
    val showsSpeed: Boolean = category != ActivityCategory.FOOT,
) {
    RUN("Run", ActivityCategory.FOOT),
    HIKE("Hike", ActivityCategory.FOOT),
    TRAIL_RUN("Trail Run", ActivityCategory.FOOT),
    WHEELCHAIR("Wheelchair", ActivityCategory.FOOT),
    WALK("Walk", ActivityCategory.FOOT),

    CYCLE("Ride", ActivityCategory.CYCLE),
    E_BIKE_RIDE("E-Bike Ride", ActivityCategory.CYCLE),
    MOUNTAIN_BIKE_RIDE("Mountain Bike Ride", ActivityCategory.CYCLE),
    E_MOUNTAIN_BIKE_RIDE("E-Mountain Bike Ride", ActivityCategory.CYCLE),
    GRAVEL_RIDE("Gravel Ride", ActivityCategory.CYCLE),
    VELOMOBILE("Velomobile", ActivityCategory.CYCLE),
    HANDCYCLE("Handcycle", ActivityCategory.CYCLE),

    ICE_SKATE("Ice Skate", ActivityCategory.WINTER),
    NORDIC_SKI("Nordic Ski", ActivityCategory.WINTER),
    ALPINE_SKI("Alpine Ski", ActivityCategory.WINTER),
    SNOWBOARD("Snowboard", ActivityCategory.WINTER),
    BACKCOUNTRY_SKI("Backcountry Ski", ActivityCategory.WINTER),
    SNOWSHOE("Snowshoe", ActivityCategory.WINTER, showsSpeed = false),

    GOLF("Golf", ActivityCategory.OTHER),
    BADMINTON("Badminton", ActivityCategory.OTHER),
    ELLIPTICAL("Elliptical", ActivityCategory.OTHER),
    BASKETBALL("Basketball", ActivityCategory.OTHER),
    INLINE_SKATE("Inline Skate", ActivityCategory.OTHER),
    SKATEBOARDING("Skateboarding", ActivityCategory.OTHER),
    TENNIS("Tennis", ActivityCategory.OTHER),
    STAIR_STEPPER("Stair Stepper", ActivityCategory.OTHER),
    PADEL("Padel", ActivityCategory.OTHER),
    ROCK_CLIMB("Rock Climb", ActivityCategory.OTHER),
    FOOTBALL("Football (Soccer)", ActivityCategory.OTHER),
    PICKLEBALL("Pickleball", ActivityCategory.OTHER),
    WEIGHT_TRAINING("Weight Training", ActivityCategory.OTHER),
    VOLLEYBALL("Volleyball", ActivityCategory.OTHER),
    ROLLER_SKI("Roller Ski", ActivityCategory.OTHER),
    SQUASH("Squash", ActivityCategory.OTHER),
    CROSSFIT("Crossfit", ActivityCategory.OTHER),
    YOGA("Yoga", ActivityCategory.OTHER),
    DANCE("Dance", ActivityCategory.OTHER),
    TABLE_TENNIS("Table Tennis", ActivityCategory.OTHER),
    PILATES("Pilates", ActivityCategory.OTHER),
    RACQUETBALL("Racquetball", ActivityCategory.OTHER),
    HIIT("HIIT", ActivityCategory.OTHER),
    CRICKET("Cricket", ActivityCategory.OTHER),
    OTHER("Other", ActivityCategory.OTHER),
    ;

    companion object {
        fun inCategory(category: ActivityCategory): List<ActivityType> =
            entries.filter { it.category == category }
    }
}
