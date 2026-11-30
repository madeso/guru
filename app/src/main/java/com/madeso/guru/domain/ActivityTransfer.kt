package com.madeso.guru.domain

/** The parts of an activity that can be left out of an export or an import; the summary is always included. */
enum class TransferPart(val label: String) {
    GPS_POINTS("GPS points"),
    HEART_RATE("Heart rate samples"),
    INTERVALS("Interval results"),
    WEATHER("Weather"),
    GEAR("Gear"),
    ROUTE("Followed route"),
}

data class TransferActivity(
    val type: ActivityType,
    val startTime: Long,
    val endTime: Long,
    val durationMs: Long,
    val distanceMeters: Double,
    val avgHeartRate: Int? = null,
    val maxHeartRate: Int? = null,
    val steps: Int? = null,
    val calories: Double? = null,
    val ascentMeters: Double? = null,
    val avgCadence: Int? = null,
    val maxCadence: Int? = null,
)

data class TransferPoint(
    val segment: Int,
    val time: Long,
    val latitude: Double,
    val longitude: Double,
    val altitude: Double? = null,
    val accuracy: Float? = null,
    val speed: Float? = null,
)

data class TransferHeartRate(val time: Long, val bpm: Int)

data class TransferInterval(
    val position: Int,
    val name: String,
    val color: Int,
    val startTime: Long,
    val durationMs: Long,
    val distanceMeters: Double,
    val avgHeartRate: Int? = null,
    val completed: Boolean = true,
)

data class TransferWeather(
    val code: Int? = null,
    val temperatureC: Double? = null,
    val feelsLikeC: Double? = null,
    val windSpeedMps: Double? = null,
    val windGustMps: Double? = null,
    val windDirectionDegrees: Int? = null,
    /** [WeatherSource] name. */
    val source: String,
    val updatedAt: Long,
)

data class TransferGear(
    val name: String,
    /** [GearKind] name. */
    val kind: String,
    val icon: String? = null,
    val startDistanceMeters: Double = 0.0,
    val retireAtMeters: Double? = null,
    val retired: Boolean = false,
)

data class TransferRoute(val name: String, val segments: List<RouteSegment>) {
    val line: List<LatLon> get() = RouteSegments.flatten(segments)
}

/** Everything stored for one activity, as written to and read from a Guru activity file. */
data class ActivityPackage(
    val activity: TransferActivity,
    val points: List<TransferPoint> = emptyList(),
    val heartRate: List<TransferHeartRate> = emptyList(),
    val intervals: List<TransferInterval> = emptyList(),
    val weather: TransferWeather? = null,
    val gear: List<TransferGear> = emptyList(),
    val route: TransferRoute? = null,
    val exportedAt: Long = 0,
) {
    /** The parts that hold anything, i.e. that are worth offering. */
    val availableParts: Set<TransferPart>
        get() = TransferPart.entries.filter { has(it) }.toSet()

    fun has(part: TransferPart): Boolean = when (part) {
        TransferPart.GPS_POINTS -> points.isNotEmpty()
        TransferPart.HEART_RATE -> heartRate.isNotEmpty()
        TransferPart.INTERVALS -> intervals.isNotEmpty()
        TransferPart.WEATHER -> weather != null
        TransferPart.GEAR -> gear.isNotEmpty()
        TransferPart.ROUTE -> route != null
    }

    /** How many items [part] holds, for labels such as "GPS points (1 234)". */
    fun count(part: TransferPart): Int = when (part) {
        TransferPart.GPS_POINTS -> points.size
        TransferPart.HEART_RATE -> heartRate.size
        TransferPart.INTERVALS -> intervals.size
        TransferPart.WEATHER -> if (weather != null) 1 else 0
        TransferPart.GEAR -> gear.size
        TransferPart.ROUTE -> if (route != null) 1 else 0
    }

    /** A copy holding only [parts] (and the summary). */
    fun only(parts: Set<TransferPart>): ActivityPackage = copy(
        points = if (TransferPart.GPS_POINTS in parts) points else emptyList(),
        heartRate = if (TransferPart.HEART_RATE in parts) heartRate else emptyList(),
        intervals = if (TransferPart.INTERVALS in parts) intervals else emptyList(),
        weather = weather.takeIf { TransferPart.WEATHER in parts },
        gear = if (TransferPart.GEAR in parts) gear else emptyList(),
        route = route.takeIf { TransferPart.ROUTE in parts },
    )
}

sealed interface DecodedActivity {
    /** [warnings] lists what was read differently from the file, e.g. an unknown activity type. */
    data class Success(val pkg: ActivityPackage, val warnings: List<String>) : DecodedActivity
    data class Failure(val message: String) : DecodedActivity
}

/** Gear an import links to: an existing item with the same name and kind, or a new one. */
data class GearMatch(val gear: TransferGear, val existingId: Long?)

/** What importing a package would do on this device. */
data class ActivityImportPlan(
    val gear: List<GearMatch>,
    /** Existing route with the same name and line, which the activity is linked to instead of a copy. */
    val existingRouteId: Long?,
    /** An activity already starts within a second of the imported one. */
    val duplicate: Boolean,
)

/** A route on this device, for matching an imported route. */
data class ExistingRoute(val id: Long, val name: String, val line: List<LatLon>)

/** A gear item on this device, for matching imported gear. */
data class ExistingGear(val id: Long, val name: String, val kind: String)

/**
 * Guru activity files: JSON holding one activity with its GPS points, heart rate, interval results, weather,
 * gear and followed route. Device-local links (Health Connect sync, training plan marks) are left out.
 */
object ActivityTransfer {
    const val FORMAT = "guru-activity"
    const val VERSION = 1
    const val MIME_TYPE = "application/json"

    fun fileName(pkg: ActivityPackage, zone: java.time.ZoneId = java.time.ZoneId.systemDefault()): String {
        val date = java.time.Instant.ofEpochMilli(pkg.activity.startTime).atZone(zone).toLocalDate()
        return "guru-activity-${pkg.activity.type.name.lowercase(java.util.Locale.ROOT)}-$date.json"
    }

    fun encode(pkg: ActivityPackage): String = Json.write(toJson(pkg))

    /** UTF-8 size of [encode]'s output. */
    fun sizeBytes(text: String): Int = text.toByteArray(Charsets.UTF_8).size

    fun decode(text: String): DecodedActivity {
        if (text.isBlank()) return DecodedActivity.Failure("The text is empty")
        val root = try {
            Json.parse(text)
        } catch (e: Json.ParseException) {
            return DecodedActivity.Failure("Not valid JSON: ${e.message}")
        }
        if (root !is Map<*, *> || root["format"] != FORMAT) {
            return DecodedActivity.Failure("This isn't a Guru activity file")
        }
        val version = (root["version"] as? Number)?.toInt() ?: return DecodedActivity.Failure("The file has no version")
        if (version > VERSION) {
            return DecodedActivity.Failure("The file was written by a newer version of Guru (format $version); update the app to import it")
        }
        return try {
            val warnings = ArrayList<String>()
            DecodedActivity.Success(fromJson(root, warnings), warnings)
        } catch (e: IllegalArgumentException) {
            DecodedActivity.Failure("The file is damaged: ${e.message}")
        }
    }

    /** Matches the package's gear by name (ignoring case) and kind, and its route by name and line. */
    fun plan(
        pkg: ActivityPackage,
        gear: List<ExistingGear>,
        routes: List<ExistingRoute>,
        duplicate: Boolean,
    ): ActivityImportPlan {
        val route = pkg.route
        return ActivityImportPlan(
            gear = pkg.gear.map { item ->
                GearMatch(item, gear.firstOrNull { it.kind == item.kind && it.name.trim().equals(item.name.trim(), ignoreCase = true) }?.id)
            },
            existingRouteId = route?.let { r ->
                val line = r.line
                routes.firstOrNull { it.name.trim().equals(r.name.trim(), ignoreCase = true) && sameLine(it.line, line) }?.id
            },
            duplicate = duplicate,
        )
    }

    /** Lines match when they have the same points, allowing for rounding of the stored coordinates. */
    private fun sameLine(a: List<LatLon>, b: List<LatLon>): Boolean =
        a.size == b.size && a.indices.all {
            kotlin.math.abs(a[it].latitude - b[it].latitude) < 1e-6 && kotlin.math.abs(a[it].longitude - b[it].longitude) < 1e-6
        }

    // --- writing ---

    private fun toJson(pkg: ActivityPackage): Map<String, Any?> = buildMap {
        put("format", FORMAT)
        put("version", VERSION)
        put("exportedAt", pkg.exportedAt)
        val a = pkg.activity
        put(
            "activity",
            compact(
                "type" to a.type.name,
                "startTime" to a.startTime,
                "endTime" to a.endTime,
                "durationMs" to a.durationMs,
                "distanceMeters" to a.distanceMeters,
                "avgHeartRate" to a.avgHeartRate,
                "maxHeartRate" to a.maxHeartRate,
                "steps" to a.steps,
                "calories" to a.calories,
                "ascentMeters" to a.ascentMeters,
                "avgCadence" to a.avgCadence,
                "maxCadence" to a.maxCadence,
            ),
        )
        if (pkg.points.isNotEmpty()) {
            put(
                "points",
                pkg.points.map {
                    compact(
                        "segment" to it.segment,
                        "time" to it.time,
                        "lat" to it.latitude,
                        "lon" to it.longitude,
                        "alt" to it.altitude,
                        "accuracy" to it.accuracy,
                        "speed" to it.speed,
                    )
                },
            )
        }
        if (pkg.heartRate.isNotEmpty()) put("heartRate", pkg.heartRate.map { mapOf("time" to it.time, "bpm" to it.bpm) })
        if (pkg.intervals.isNotEmpty()) {
            put(
                "intervals",
                pkg.intervals.map {
                    compact(
                        "position" to it.position,
                        "name" to it.name,
                        "color" to it.color,
                        "startTime" to it.startTime,
                        "durationMs" to it.durationMs,
                        "distanceMeters" to it.distanceMeters,
                        "avgHeartRate" to it.avgHeartRate,
                        "completed" to it.completed,
                    )
                },
            )
        }
        pkg.weather?.let { w ->
            put(
                "weather",
                compact(
                    "code" to w.code,
                    "temperatureC" to w.temperatureC,
                    "feelsLikeC" to w.feelsLikeC,
                    "windSpeedMps" to w.windSpeedMps,
                    "windGustMps" to w.windGustMps,
                    "windDirectionDegrees" to w.windDirectionDegrees,
                    "source" to w.source,
                    "updatedAt" to w.updatedAt,
                ),
            )
        }
        if (pkg.gear.isNotEmpty()) {
            put(
                "gear",
                pkg.gear.map {
                    compact(
                        "name" to it.name,
                        "kind" to it.kind,
                        "icon" to it.icon,
                        "startDistanceMeters" to it.startDistanceMeters,
                        "retireAtMeters" to it.retireAtMeters,
                        "retired" to it.retired,
                    )
                },
            )
        }
        pkg.route?.let { r ->
            put(
                "route",
                mapOf(
                    "name" to r.name,
                    "segments" to r.segments.map { s ->
                        mapOf(
                            "kind" to s.kind.name,
                            "routing" to s.routing.name,
                            "raw" to s.raw.map { listOf(it.latitude, it.longitude) },
                            "line" to s.line.map { listOf(it.latitude, it.longitude) },
                        )
                    },
                ),
            )
        }
    }

    /** An object without its null fields. */
    private fun compact(vararg fields: Pair<String, Any?>): Map<String, Any?> =
        fields.filter { it.second != null }.toMap(LinkedHashMap())

    // --- reading ---

    private fun fromJson(root: Map<*, *>, warnings: MutableList<String>): ActivityPackage {
        val a = obj(root["activity"], "activity")
        val typeName = str(a, "type")
        val type = ActivityType.entries.firstOrNull { it.name == typeName } ?: ActivityType.OTHER.also {
            warnings += "Unknown activity type \"$typeName\", imported as ${ActivityType.OTHER.label}"
        }
        val start = long(a, "startTime")
        val duration = long(a, "durationMs")
        val activity = TransferActivity(
            type = type,
            startTime = start,
            endTime = longOrNull(a, "endTime") ?: (start + duration),
            durationMs = duration,
            distanceMeters = double(a, "distanceMeters"),
            avgHeartRate = intOrNull(a, "avgHeartRate"),
            maxHeartRate = intOrNull(a, "maxHeartRate"),
            steps = intOrNull(a, "steps"),
            calories = doubleOrNull(a, "calories"),
            ascentMeters = doubleOrNull(a, "ascentMeters"),
            avgCadence = intOrNull(a, "avgCadence"),
            maxCadence = intOrNull(a, "maxCadence"),
        )
        val points = list(root["points"], "points").map {
            val p = obj(it, "point")
            TransferPoint(
                segment = intOrNull(p, "segment") ?: 0,
                time = long(p, "time"),
                latitude = double(p, "lat").also { v -> require(v in -90.0..90.0) { "latitude $v out of range" } },
                longitude = double(p, "lon").also { v -> require(v in -180.0..180.0) { "longitude $v out of range" } },
                altitude = doubleOrNull(p, "alt"),
                accuracy = doubleOrNull(p, "accuracy")?.toFloat(),
                speed = doubleOrNull(p, "speed")?.toFloat(),
            )
        }
        val heartRate = list(root["heartRate"], "heartRate").map {
            val h = obj(it, "heart rate sample")
            TransferHeartRate(long(h, "time"), int(h, "bpm"))
        }
        val intervals = list(root["intervals"], "intervals").mapIndexed { index, it ->
            val i = obj(it, "interval")
            TransferInterval(
                position = intOrNull(i, "position") ?: index,
                name = (i["name"] as? String).orEmpty(),
                color = (i["color"] as? Number)?.toLong()?.toInt() ?: 0xFF9E9E9E.toInt(),
                startTime = long(i, "startTime"),
                durationMs = long(i, "durationMs"),
                distanceMeters = doubleOrNull(i, "distanceMeters") ?: 0.0,
                avgHeartRate = intOrNull(i, "avgHeartRate"),
                completed = i["completed"] as? Boolean ?: true,
            )
        }
        val weather = root["weather"]?.let { obj(it, "weather") }?.let { w ->
            val source = (w["source"] as? String)?.takeIf { s -> WeatherSource.entries.any { it.name == s } } ?: WeatherSource.MANUAL.name
            TransferWeather(
                code = intOrNull(w, "code"),
                temperatureC = doubleOrNull(w, "temperatureC"),
                feelsLikeC = doubleOrNull(w, "feelsLikeC"),
                windSpeedMps = doubleOrNull(w, "windSpeedMps"),
                windGustMps = doubleOrNull(w, "windGustMps"),
                windDirectionDegrees = intOrNull(w, "windDirectionDegrees"),
                source = source,
                updatedAt = longOrNull(w, "updatedAt") ?: 0,
            )
        }
        val gear = list(root["gear"], "gear").map {
            val g = obj(it, "gear")
            val kindName = (g["kind"] as? String).orEmpty()
            val kind = GearKind.entries.firstOrNull { k -> k.name == kindName } ?: GearKind.OTHER.also {
                warnings += "Unknown gear kind \"$kindName\", imported as ${GearKind.OTHER.label}"
            }
            TransferGear(
                name = str(g, "name"),
                kind = kind.name,
                icon = g["icon"] as? String,
                startDistanceMeters = doubleOrNull(g, "startDistanceMeters") ?: 0.0,
                retireAtMeters = doubleOrNull(g, "retireAtMeters"),
                retired = g["retired"] as? Boolean ?: false,
            )
        }
        val route = root["route"]?.let { obj(it, "route") }?.let { r ->
            TransferRoute(
                name = (r["name"] as? String).orEmpty(),
                segments = list(r["segments"], "route segments").map {
                    val s = obj(it, "route segment")
                    RouteSegment(
                        kind = SegmentKind.entries.firstOrNull { k -> k.name == s["kind"] } ?: SegmentKind.TRACK,
                        routing = Routing.entries.firstOrNull { k -> k.name == s["routing"] } ?: Routing.NONE,
                        raw = latLons(s["raw"]),
                        line = latLons(s["line"]),
                    )
                },
            )
        }?.takeIf { it.line.isNotEmpty() }
        return ActivityPackage(
            activity = activity,
            points = points,
            heartRate = heartRate,
            intervals = intervals,
            weather = weather,
            gear = gear,
            route = route,
            exportedAt = (root["exportedAt"] as? Number)?.toLong() ?: 0,
        )
    }

    private fun latLons(value: Any?): List<LatLon> = list(value, "route points").map {
        val pair = it as? List<*> ?: throw IllegalArgumentException("a route point isn't a [lat, lon] pair")
        val lat = (pair.getOrNull(0) as? Number)?.toDouble() ?: throw IllegalArgumentException("a route point has no latitude")
        val lon = (pair.getOrNull(1) as? Number)?.toDouble() ?: throw IllegalArgumentException("a route point has no longitude")
        LatLon(lat, lon)
    }

    private fun obj(value: Any?, what: String): Map<*, *> =
        value as? Map<*, *> ?: throw IllegalArgumentException("$what is missing or not an object")

    private fun list(value: Any?, what: String): List<*> = when (value) {
        null -> emptyList<Any?>()
        is List<*> -> value
        else -> throw IllegalArgumentException("$what is not a list")
    }

    private fun str(map: Map<*, *>, key: String): String =
        map[key] as? String ?: throw IllegalArgumentException("\"$key\" is missing")

    private fun longOrNull(map: Map<*, *>, key: String): Long? = (map[key] as? Number)?.toLong()
    private fun long(map: Map<*, *>, key: String): Long = longOrNull(map, key) ?: throw IllegalArgumentException("\"$key\" is missing")
    private fun intOrNull(map: Map<*, *>, key: String): Int? = (map[key] as? Number)?.toInt()
    private fun int(map: Map<*, *>, key: String): Int = intOrNull(map, key) ?: throw IllegalArgumentException("\"$key\" is missing")
    private fun doubleOrNull(map: Map<*, *>, key: String): Double? = (map[key] as? Number)?.toDouble()
    private fun double(map: Map<*, *>, key: String): Double = doubleOrNull(map, key) ?: throw IllegalArgumentException("\"$key\" is missing")
}
