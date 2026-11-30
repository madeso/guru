package com.madeso.guru.domain

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Groups activity types in pickers, filters and stats; user-editable. Types refer to it by [key]. */
data class ActivityCategory(
    val key: String,
    val label: String,
    /** A [DisplayIcon] id. */
    val icon: String = DEFAULT_ICON,
) {
    companion object {
        const val DEFAULT_ICON = "sports"
    }
}

/** How calories are estimated for a type: from its fixed MET, or from speed with the ACSM equations. */
enum class EnergyFormula(val label: String) {
    MET("Fixed MET value"),
    RUNNING("Running equation (uses speed)"),
    WALKING("Walking equation (uses speed)"),
}

/**
 * Everything the user can edit about an activity type.
 * [met] is a typical metabolic equivalent (Compendium of Physical Activities) used to estimate calories.
 * [showsSpeed] selects speed over pace in stats. [countsSteps] marks types where the phone's step counter is
 * meaningful. [exerciseType] is the Health Connect exercise type it is exported as.
 */
data class ActivityTypeInfo(
    val key: String,
    val label: String,
    val categoryKey: String,
    val icon: String,
    val met: Double,
    val showsSpeed: Boolean,
    val countsSteps: Boolean,
    val formula: EnergyFormula = EnergyFormula.MET,
    val exerciseType: Int,
) {
    val type: ActivityType get() = ActivityType(key)
}

/**
 * An activity type, identified by [name]: its key, stored with activities, presets and plans. Everything else
 * ([label], [category], [met], ...) is read from the current [ActivityTypes.catalog], so edits show everywhere.
 * The built-in types' keys are the constants below; they must not be renamed, since stored data uses them.
 */
class ActivityType(val name: String) : java.io.Serializable {
    val info: ActivityTypeInfo get() = ActivityTypes.catalog.info(this)
    val label: String get() = info.label
    val category: ActivityCategory get() = ActivityTypes.catalog.category(info.categoryKey)
    val met: Double get() = info.met
    val showsSpeed: Boolean get() = info.showsSpeed
    val countsSteps: Boolean get() = info.countsSteps

    /** False for a type that was deleted (or never existed here, e.g. in an import from another device). */
    val exists: Boolean get() = ActivityTypes.catalog.has(this)

    /** This type, or [fallback] if it no longer exists. */
    fun orFallback(): ActivityType = if (exists) this else fallback

    override fun equals(other: Any?): Boolean = other is ActivityType && other.name == name
    override fun hashCode(): Int = name.hashCode()
    override fun toString(): String = name

    companion object {
        private const val serialVersionUID = 1L

        val RUN = ActivityType("RUN")
        val HIKE = ActivityType("HIKE")
        val TRAIL_RUN = ActivityType("TRAIL_RUN")
        val WHEELCHAIR = ActivityType("WHEELCHAIR")
        val WALK = ActivityType("WALK")
        val CYCLE = ActivityType("CYCLE")
        val E_BIKE_RIDE = ActivityType("E_BIKE_RIDE")
        val MOUNTAIN_BIKE_RIDE = ActivityType("MOUNTAIN_BIKE_RIDE")
        val E_MOUNTAIN_BIKE_RIDE = ActivityType("E_MOUNTAIN_BIKE_RIDE")
        val GRAVEL_RIDE = ActivityType("GRAVEL_RIDE")
        val VELOMOBILE = ActivityType("VELOMOBILE")
        val HANDCYCLE = ActivityType("HANDCYCLE")
        val ICE_SKATE = ActivityType("ICE_SKATE")
        val NORDIC_SKI = ActivityType("NORDIC_SKI")
        val ALPINE_SKI = ActivityType("ALPINE_SKI")
        val SNOWBOARD = ActivityType("SNOWBOARD")
        val BACKCOUNTRY_SKI = ActivityType("BACKCOUNTRY_SKI")
        val SNOWSHOE = ActivityType("SNOWSHOE")
        val GOLF = ActivityType("GOLF")
        val BADMINTON = ActivityType("BADMINTON")
        val ELLIPTICAL = ActivityType("ELLIPTICAL")
        val BASKETBALL = ActivityType("BASKETBALL")
        val INLINE_SKATE = ActivityType("INLINE_SKATE")
        val SKATEBOARDING = ActivityType("SKATEBOARDING")
        val TENNIS = ActivityType("TENNIS")
        val STAIR_STEPPER = ActivityType("STAIR_STEPPER")
        val PADEL = ActivityType("PADEL")
        val ROCK_CLIMB = ActivityType("ROCK_CLIMB")
        val FOOTBALL = ActivityType("FOOTBALL")
        val PICKLEBALL = ActivityType("PICKLEBALL")
        val WEIGHT_TRAINING = ActivityType("WEIGHT_TRAINING")
        val VOLLEYBALL = ActivityType("VOLLEYBALL")
        val ROLLER_SKI = ActivityType("ROLLER_SKI")
        val SQUASH = ActivityType("SQUASH")
        val CROSSFIT = ActivityType("CROSSFIT")
        val YOGA = ActivityType("YOGA")
        val DANCE = ActivityType("DANCE")
        val TABLE_TENNIS = ActivityType("TABLE_TENNIS")
        val PILATES = ActivityType("PILATES")
        val RACQUETBALL = ActivityType("RACQUETBALL")
        val HIIT = ActivityType("HIIT")
        val CRICKET = ActivityType("CRICKET")
        val OTHER = ActivityType("OTHER")

        /** The current types, by category then position. */
        val entries: List<ActivityType> get() = ActivityTypes.catalog.types

        /** What unknown or deleted types become: Other if it still exists, else the first type. */
        val fallback: ActivityType get() = ActivityTypes.catalog.fallback

        /** A type for something new: [preferred] if it exists, else the first type. */
        fun defaultFor(preferred: ActivityType = RUN): ActivityType =
            if (preferred.exists) preferred else entries.firstOrNull() ?: preferred

        fun inCategory(category: ActivityCategory): List<ActivityType> =
            entries.filter { it.info.categoryKey == category.key }

        /** The existing type with this key, or null. */
        fun fromName(name: String?): ActivityType? =
            name?.let(::ActivityType)?.takeIf { it.exists }

        private val COMBINING_MARKS = Regex("\\p{Mn}+")
        private val NON_WORD = Regex("[^\\p{L}\\p{N}]+")

        /**
         * Types matching [query] grouped by category, in order; categories without matches are left out. A type
         * matches when every word of the query starts a word of its label or its category ("tab ten", "bike");
         * case and accents are ignored. A blank query matches everything.
         */
        fun search(query: String): List<Pair<ActivityCategory, List<ActivityType>>> {
            val words = words(query)
            return ActivityTypes.catalog.categories.mapNotNull { category ->
                val matches = inCategory(category).filter { type ->
                    val haystack = words(type.label) + words(category.label)
                    words.all { word -> haystack.any { it.startsWith(word) } }
                }
                matches.takeIf { it.isNotEmpty() }?.let { category to it }
            }
        }

        fun words(text: String): List<String> =
            java.text.Normalizer.normalize(text.lowercase(), java.text.Normalizer.Form.NFD)
                .replace(COMBINING_MARKS, "")
                .split(NON_WORD)
                .filter { it.isNotEmpty() }
    }
}

/**
 * The user's categories and types (each list in display order), and the Health Connect exercise types the
 * user chose a Guru type for on import ([importOverrides], exercise type to type key).
 */
class ActivityTypeCatalog(
    val categories: List<ActivityCategory>,
    infos: List<ActivityTypeInfo>,
    val importOverrides: Map<Int, String> = emptyMap(),
) {
    private val categoryByKey = categories.associateBy { it.key }
    private val categoryOrder = categories.withIndex().associate { (index, it) -> it.key to index }

    /** Types grouped by category order, keeping their own order within a category. */
    val infos: List<ActivityTypeInfo> = infos.sortedBy { categoryOrder[it.categoryKey] ?: Int.MAX_VALUE }
    private val byKey = this.infos.associateBy { it.key }
    val types: List<ActivityType> = this.infos.map { it.type }

    fun has(type: ActivityType): Boolean = type.name in byKey

    fun info(type: ActivityType): ActivityTypeInfo = byKey[type.name] ?: unknown(type.name)

    fun category(key: String): ActivityCategory =
        categoryByKey[key] ?: categories.firstOrNull() ?: ActivityCategory(key, "Other")

    val fallback: ActivityType = when {
        ActivityType.OTHER.name in byKey -> ActivityType.OTHER
        else -> types.firstOrNull() ?: ActivityType.OTHER
    }

    /** What a type nobody knows looks like: its key made readable, with middling defaults. */
    private fun unknown(key: String): ActivityTypeInfo = ActivityTypeInfo(
        key = key,
        label = key.replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() },
        categoryKey = categories.firstOrNull()?.key.orEmpty(),
        icon = ActivityCategory.DEFAULT_ICON,
        met = 5.0,
        showsSpeed = false,
        countsSteps = false,
        exerciseType = 0,
    )
}

/**
 * The catalog everything reads types from; kept up to date from the database by the repository. It is snapshot
 * state, so composables reading a type's label or icon recompose when the user edits types.
 */
object ActivityTypes {
    var catalog: ActivityTypeCatalog by mutableStateOf(BuiltInActivityTypes.catalog)
}