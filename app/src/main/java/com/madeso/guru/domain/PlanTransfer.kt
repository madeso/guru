package com.madeso.guru.domain

import java.util.Locale

/** A section type as written in a plan file; matched by name on import. */
data class SectionTypeData(val name: String, val color: Int, val icon: String? = null, val prompt: String? = null)

/** One interval section: a time ([durationMs]) or distance goal with optional targets. */
data class SectionData(
    val type: SectionTypeData?,
    val durationMs: Long? = null,
    val distanceMeters: Double? = null,
    val minHeartRate: Int? = null,
    val maxHeartRate: Int? = null,
    val minPace: Double? = null,
    val maxPace: Double? = null,
    val paceAsSpeed: Boolean = false,
)

data class IntervalData(val name: String, val description: String = "", val sections: List<SectionData>)

/** A plan event; [dayOfWeek] (ISO) is the suggested day, null for [timesPerWeek] times on any days. */
data class PlanEventData(
    val week: Int,
    val position: Int,
    val title: String?,
    /** [ActivityType] name. */
    val type: String,
    val dayOfWeek: Int? = null,
    val timeMinutes: Int? = null,
    val timesPerWeek: Int = 1,
    val notes: String = "",
    val interval: IntervalData? = null,
)

/** A plan as shared between devices: its weeks and events with their intervals, without follow state or marks. */
data class PlanPackage(
    val name: String,
    val description: String,
    val weeks: Int,
    val events: List<PlanEventData>,
    val exportedAt: Long = 0,
) {
    /** Section types used by the plan's intervals, once per name (ignoring case). */
    val sectionTypes: List<SectionTypeData>
        get() = events.flatMap { e -> e.interval?.sections.orEmpty().mapNotNull { it.type } }.distinctBy { it.name.trim().lowercase(Locale.ROOT) }
}

sealed interface DecodedPlan {
    data class Success(val pkg: PlanPackage, val warnings: List<String>) : DecodedPlan
    data class Failure(val message: String) : DecodedPlan
}

/** What importing a plan does with its section types: reuse one of the same name, or add it. */
data class SectionTypeMatch(val type: SectionTypeData, val existingId: Long?)

/**
 * Guru plan files: JSON holding a training plan's weeks, events and their intervals with section types (by
 * name, colour, icon and prompt). Whether and since when the plan is followed, and what was done, stay on the
 * device.
 */
object PlanTransfer {
    const val FORMAT = "guru-plan"
    const val VERSION = 1
    const val MIME_TYPE = "application/json"
    const val MAX_WEEKS = 104

    fun fileName(pkg: PlanPackage): String {
        val slug = pkg.name.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), "-").trim('-').take(40).ifEmpty { "plan" }
        return "guru-plan-$slug.json"
    }

    fun encode(pkg: PlanPackage): String = Json.write(toJson(pkg))

    fun decode(text: String): DecodedPlan {
        if (text.isBlank()) return DecodedPlan.Failure("The text is empty")
        val root = try {
            Json.parse(text)
        } catch (e: Json.ParseException) {
            return DecodedPlan.Failure("Not valid JSON: ${e.message}")
        }
        if (root !is Map<*, *> || root["format"] != FORMAT) {
            return DecodedPlan.Failure(
                if (root is Map<*, *> && root["format"] == ActivityTransfer.FORMAT) "This is an activity file; import it on the Activities screen"
                else "This isn't a Guru plan file",
            )
        }
        val version = (root["version"] as? Number)?.toInt() ?: return DecodedPlan.Failure("The file has no version")
        if (version > VERSION) {
            return DecodedPlan.Failure("The file was written by a newer version of Guru (format $version); update the app to import it")
        }
        return try {
            val warnings = ArrayList<String>()
            DecodedPlan.Success(fromJson(root, warnings), warnings)
        } catch (e: IllegalArgumentException) {
            DecodedPlan.Failure("The file is damaged: ${e.message}")
        }
    }

    /** Matches the plan's section types to [existing] ones (id to name) by name, ignoring case. */
    fun matchTypes(pkg: PlanPackage, existing: List<Pair<Long, String>>): List<SectionTypeMatch> {
        val byName = existing.associate { (id, name) -> name.trim().lowercase(Locale.ROOT) to id }
        return pkg.sectionTypes.map { SectionTypeMatch(it, byName[it.name.trim().lowercase(Locale.ROOT)]) }
    }

    // --- writing ---

    private fun toJson(pkg: PlanPackage): Map<String, Any?> = buildMap {
        put("format", FORMAT)
        put("version", VERSION)
        put("exportedAt", pkg.exportedAt)
        put("name", pkg.name)
        if (pkg.description.isNotEmpty()) put("description", pkg.description)
        put("weeks", pkg.weeks)
        put("events", pkg.events.map { event ->
            compact(
                "week" to event.week,
                "position" to event.position,
                "title" to event.title,
                "type" to event.type,
                "dayOfWeek" to event.dayOfWeek,
                "time" to event.timeMinutes,
                "timesPerWeek" to event.timesPerWeek.takeIf { event.dayOfWeek == null },
                "notes" to event.notes.ifEmpty { null },
                "interval" to event.interval?.let { interval ->
                    compact(
                        "name" to interval.name,
                        "description" to interval.description.ifEmpty { null },
                        "sections" to interval.sections.map { s ->
                            compact(
                                "type" to s.type?.let { t -> compact("name" to t.name, "color" to t.color.toLong(), "icon" to t.icon, "prompt" to t.prompt) },
                                "durationMs" to s.durationMs,
                                "distanceMeters" to s.distanceMeters,
                                "minHeartRate" to s.minHeartRate,
                                "maxHeartRate" to s.maxHeartRate,
                                "minPace" to s.minPace,
                                "maxPace" to s.maxPace,
                                "paceAsSpeed" to s.paceAsSpeed.takeIf { it },
                            )
                        },
                    )
                },
            )
        })
    }

    private fun compact(vararg fields: Pair<String, Any?>): Map<String, Any?> =
        linkedMapOf(*fields.filter { it.second != null }.toTypedArray())

    // --- reading ---

    private fun fromJson(root: Map<*, *>, warnings: MutableList<String>): PlanPackage {
        val name = (root["name"] as? String)?.trim().orEmpty().ifEmpty { "Imported plan" }
        val weeks = ((root["weeks"] as? Number)?.toInt() ?: throw IllegalArgumentException("\"weeks\" is missing"))
        if (weeks !in 1..MAX_WEEKS) throw IllegalArgumentException("$weeks weeks is outside 1–$MAX_WEEKS")
        var outside = 0
        val unknownTypes = mutableSetOf<String>()
        val events = list(root["events"], "events").mapNotNull { value ->
            val e = value as? Map<*, *> ?: throw IllegalArgumentException("an event isn't an object")
            val week = (e["week"] as? Number)?.toInt() ?: throw IllegalArgumentException("an event has no week")
            if (week !in 1..weeks) {
                outside++
                return@mapNotNull null
            }
            val typeName = e["type"] as? String ?: ""
            val type = ActivityType.fromName(typeName)?.name ?: run {
                unknownTypes += typeName.ifEmpty { "(none)" }
                ActivityType.fallback.name
            }
            val day = (e["dayOfWeek"] as? Number)?.toInt()?.takeIf { it in 1..7 }
            PlanEventData(
                week = week,
                position = (e["position"] as? Number)?.toInt() ?: 0,
                title = (e["title"] as? String)?.takeIf { it.isNotBlank() },
                type = type,
                dayOfWeek = day,
                timeMinutes = if (day == null) null else (e["time"] as? Number)?.toInt()?.takeIf { it in 0 until 24 * 60 },
                timesPerWeek = if (day != null) 1 else ((e["timesPerWeek"] as? Number)?.toInt() ?: 1).coerceIn(1, Plans.MAX_TIMES_PER_WEEK),
                notes = e["notes"] as? String ?: "",
                interval = (e["interval"] as? Map<*, *>)?.let(::interval),
            )
        }
        if (outside > 0) warnings += "$outside event${if (outside == 1) " is" else "s are"} outside the plan's weeks and won't be imported"
        if (unknownTypes.isNotEmpty()) warnings += "Unknown activity type ${unknownTypes.sorted().joinToString()}, imported as ${ActivityType.fallback.label}"
        return PlanPackage(
            name = name,
            description = root["description"] as? String ?: "",
            weeks = weeks,
            events = events.sortedWith(compareBy({ it.week }, { it.position })),
            exportedAt = (root["exportedAt"] as? Number)?.toLong() ?: 0,
        )
    }

    private fun interval(map: Map<*, *>): IntervalData = IntervalData(
        name = map["name"] as? String ?: "",
        description = map["description"] as? String ?: "",
        sections = list(map["sections"], "interval sections").mapNotNull { value ->
            val s = value as? Map<*, *> ?: return@mapNotNull null
            val duration = (s["durationMs"] as? Number)?.toLong()?.takeIf { it > 0 }
            val distance = (s["distanceMeters"] as? Number)?.toDouble()?.takeIf { it > 0 }
            if (duration == null && distance == null) return@mapNotNull null
            SectionData(
                type = (s["type"] as? Map<*, *>)?.let { t ->
                    val typeName = (t["name"] as? String)?.trim().orEmpty()
                    if (typeName.isEmpty()) null else SectionTypeData(
                        name = typeName,
                        color = (t["color"] as? Number)?.toLong()?.toInt() ?: DEFAULT_COLOR,
                        icon = t["icon"] as? String,
                        prompt = t["prompt"] as? String,
                    )
                },
                durationMs = duration,
                distanceMeters = if (duration == null) distance else null,
                minHeartRate = (s["minHeartRate"] as? Number)?.toInt(),
                maxHeartRate = (s["maxHeartRate"] as? Number)?.toInt(),
                minPace = (s["minPace"] as? Number)?.toDouble(),
                maxPace = (s["maxPace"] as? Number)?.toDouble(),
                paceAsSpeed = s["paceAsSpeed"] == true,
            )
        },
    )

    private fun list(value: Any?, what: String): List<*> = when (value) {
        null -> emptyList<Any?>()
        is List<*> -> value
        else -> throw IllegalArgumentException("$what isn't a list")
    }

    /** Grey, for a section type without a colour. */
    private const val DEFAULT_COLOR = 0xFF9E9E9E.toInt()
}
