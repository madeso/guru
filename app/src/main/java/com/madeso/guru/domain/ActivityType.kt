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
 * [met] is a typical metabolic equivalent (Compendium of Physical Activities) used to estimate calories.
 * [countsSteps] marks activities where the phone's step counter is meaningful.
 */
enum class ActivityType(
    val label: String,
    val category: ActivityCategory,
    val met: Double,
    val showsSpeed: Boolean = category != ActivityCategory.FOOT,
    val countsSteps: Boolean = category == ActivityCategory.FOOT || category == ActivityCategory.OTHER,
) {
    RUN("Run", ActivityCategory.FOOT, met = 9.8),
    HIKE("Hike", ActivityCategory.FOOT, met = 6.0),
    TRAIL_RUN("Trail Run", ActivityCategory.FOOT, met = 9.0),
    WHEELCHAIR("Wheelchair", ActivityCategory.FOOT, met = 4.0, countsSteps = false),
    WALK("Walk", ActivityCategory.FOOT, met = 3.5),

    CYCLE("Ride", ActivityCategory.CYCLE, met = 7.5),
    E_BIKE_RIDE("E-Bike Ride", ActivityCategory.CYCLE, met = 4.0),
    MOUNTAIN_BIKE_RIDE("Mountain Bike Ride", ActivityCategory.CYCLE, met = 8.5),
    E_MOUNTAIN_BIKE_RIDE("E-Mountain Bike Ride", ActivityCategory.CYCLE, met = 5.0),
    GRAVEL_RIDE("Gravel Ride", ActivityCategory.CYCLE, met = 8.0),
    VELOMOBILE("Velomobile", ActivityCategory.CYCLE, met = 7.0),
    HANDCYCLE("Handcycle", ActivityCategory.CYCLE, met = 6.0),

    ICE_SKATE("Ice Skate", ActivityCategory.WINTER, met = 7.0),
    NORDIC_SKI("Nordic Ski", ActivityCategory.WINTER, met = 9.0),
    ALPINE_SKI("Alpine Ski", ActivityCategory.WINTER, met = 5.3),
    SNOWBOARD("Snowboard", ActivityCategory.WINTER, met = 5.3),
    BACKCOUNTRY_SKI("Backcountry Ski", ActivityCategory.WINTER, met = 9.0),
    SNOWSHOE("Snowshoe", ActivityCategory.WINTER, met = 6.8, showsSpeed = false, countsSteps = true),

    GOLF("Golf", ActivityCategory.OTHER, met = 4.8),
    BADMINTON("Badminton", ActivityCategory.OTHER, met = 5.5),
    ELLIPTICAL("Elliptical", ActivityCategory.OTHER, met = 5.0),
    BASKETBALL("Basketball", ActivityCategory.OTHER, met = 6.5),
    INLINE_SKATE("Inline Skate", ActivityCategory.OTHER, met = 7.5),
    SKATEBOARDING("Skateboarding", ActivityCategory.OTHER, met = 5.0),
    TENNIS("Tennis", ActivityCategory.OTHER, met = 7.3),
    STAIR_STEPPER("Stair Stepper", ActivityCategory.OTHER, met = 9.0),
    PADEL("Padel", ActivityCategory.OTHER, met = 6.0),
    ROCK_CLIMB("Rock Climb", ActivityCategory.OTHER, met = 8.0),
    FOOTBALL("Football (Soccer)", ActivityCategory.OTHER, met = 7.0),
    PICKLEBALL("Pickleball", ActivityCategory.OTHER, met = 4.1),
    WEIGHT_TRAINING("Weight Training", ActivityCategory.OTHER, met = 5.0),
    VOLLEYBALL("Volleyball", ActivityCategory.OTHER, met = 4.0),
    ROLLER_SKI("Roller Ski", ActivityCategory.OTHER, met = 9.0),
    SQUASH("Squash", ActivityCategory.OTHER, met = 7.3),
    CROSSFIT("Crossfit", ActivityCategory.OTHER, met = 8.0),
    YOGA("Yoga", ActivityCategory.OTHER, met = 2.5),
    DANCE("Dance", ActivityCategory.OTHER, met = 5.0),
    TABLE_TENNIS("Table Tennis", ActivityCategory.OTHER, met = 4.0),
    PILATES("Pilates", ActivityCategory.OTHER, met = 3.0),
    RACQUETBALL("Racquetball", ActivityCategory.OTHER, met = 7.0),
    HIIT("HIIT", ActivityCategory.OTHER, met = 8.0),
    CRICKET("Cricket", ActivityCategory.OTHER, met = 4.8),
    OTHER("Other", ActivityCategory.OTHER, met = 5.0),
    ;

    companion object {
        fun inCategory(category: ActivityCategory): List<ActivityType> =
            entries.filter { it.category == category }

        private val COMBINING_MARKS = Regex("\\p{Mn}+")
        private val NON_WORD = Regex("[^\\p{L}\\p{N}]+")

        fun fromName(name: String?): ActivityType? = entries.firstOrNull { it.name == name }

        /**
         * Types matching [query] grouped by category, in declaration order; categories without matches are
         * left out. A type matches when every word of the query starts a word of its label or its category
         * ("tab ten", "bike"); case and accents are ignored. A blank query matches everything.
         */
        fun search(query: String): List<Pair<ActivityCategory, List<ActivityType>>> {
            val words = words(query)
            return ActivityCategory.entries.mapNotNull { category ->
                val matches = inCategory(category).filter { type ->
                    val haystack = words(type.label) + words(category.label)
                    words.all { word -> haystack.any { it.startsWith(word) } }
                }
                matches.takeIf { it.isNotEmpty() }?.let { category to it }
            }
        }

        private fun words(text: String): List<String> =
            java.text.Normalizer.normalize(text.lowercase(), java.text.Normalizer.Form.NFD)
                .replace(COMBINING_MARKS, "")
                .split(NON_WORD)
                .filter { it.isNotEmpty() }
    }
}
