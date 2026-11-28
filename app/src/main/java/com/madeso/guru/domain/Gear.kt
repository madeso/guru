package com.madeso.guru.domain

/** Kind of gear; persisted by [name], so constants must not be renamed or removed. */
enum class GearKind(val label: String) {
    SHOES("Shoes"),
    BIKE("Bike"),
    OTHER("Other"),
    ;

    companion object {
        fun fromName(name: String?): GearKind = entries.firstOrNull { it.name == name } ?: OTHER
    }
}

object GearWear {
    /**
     * Parses a distance typed in [units] (km or mi) into meters. Blank input is null; invalid or negative
     * input throws [NumberFormatException]. Both '.' and ',' are accepted as decimal separators.
     */
    fun parseDistance(text: String, units: UnitSystem): Double? {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return null
        val value = trimmed.replace(',', '.').toDouble()
        if (value < 0 || value.isNaN() || value.isInfinite()) throw NumberFormatException("Invalid distance: " + text)
        return value * Formatters.metersPerUnit(units)
    }

    /** Distance in [units] for an edit field, without trailing zeros (e.g. "12.5"). */
    fun formatDistanceInput(meters: Double?, units: UnitSystem): String {
        if (meters == null) return ""
        val value = Math.round(meters / Formatters.metersPerUnit(units) * 10.0) / 10.0
        return if (value == Math.floor(value)) value.toLong().toString() else value.toString()
    }

    /** Fraction of [retireAtMeters] used, or null when no retirement distance is set. */
    fun fraction(totalMeters: Double, retireAtMeters: Double?): Double? =
        retireAtMeters?.takeIf { it > 0 }?.let { (totalMeters / it).coerceAtLeast(0.0) }

    /** True when the gear has reached its retirement distance. */
    fun isWornOut(totalMeters: Double, retireAtMeters: Double?): Boolean =
        (fraction(totalMeters, retireAtMeters) ?: 0.0) >= 1.0
}
