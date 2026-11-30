package com.madeso.guru.export

import com.madeso.guru.domain.ActivityType
import com.madeso.guru.domain.Geo
import com.madeso.guru.domain.RoutePoint
import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.helpers.DefaultHandler
import java.io.InputStream
import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.Locale
import javax.xml.parsers.SAXParserFactory

data class GpxPoint(
    val latitude: Double,
    val longitude: Double,
    val elevation: Double? = null,
    /** Epoch millis, null when the file has no timestamp for the point. */
    val time: Long? = null,
    val heartRate: Int? = null,
)

/** A `<trk>` (one list per `<trkseg>`) or a `<rte>` (a single segment without times). */
data class GpxTrack(
    val name: String?,
    val type: String?,
    val segments: List<List<GpxPoint>>,
) {
    val points: List<GpxPoint> get() = segments.flatten()

    /** True when the track can become an activity: at least two points with timestamps. */
    val isTimed: Boolean get() = points.count { it.time != null } >= 2
}

class GpxFormatException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** Reads tracks and routes from GPX 1.0/1.1 files. Waypoints are ignored. */
object GpxReader {
    fun read(input: InputStream): List<GpxTrack> {
        val handler = Handler()
        try {
            val factory = SAXParserFactory.newInstance().apply { isNamespaceAware = true }
            // Never resolve external entities or DTDs from untrusted files.
            for (feature in listOf(
                "http://xml.org/sax/features/external-general-entities",
                "http://xml.org/sax/features/external-parameter-entities",
                "http://apache.org/xml/features/nonvalidating/load-external-dtd",
            )) {
                runCatching { factory.setFeature(feature, false) }
            }
            factory.newSAXParser().parse(InputSource(input), handler)
        } catch (e: Exception) {
            throw GpxFormatException("Not a valid GPX file", e)
        }
        if (!handler.sawGpx) throw GpxFormatException("Not a GPX file")
        return handler.tracks.filter { it.points.isNotEmpty() }
    }

    fun parseTime(text: String): Long? {
        val value = text.trim()
        return runCatching { Instant.parse(value).toEpochMilli() }
            .recoverCatching { OffsetDateTime.parse(value).toInstant().toEpochMilli() }
            .recoverCatching { LocalDateTime.parse(value).toInstant(ZoneOffset.UTC).toEpochMilli() }
            .getOrNull()
    }

    private class Handler : DefaultHandler() {
        val tracks = mutableListOf<GpxTrack>()
        var sawGpx = false

        private val path = ArrayDeque<String>()
        private val text = StringBuilder()
        private var name: String? = null
        private var type: String? = null
        private var segments = mutableListOf<List<GpxPoint>>()
        private var segment = mutableListOf<GpxPoint>()
        private var point: GpxPoint? = null

        override fun startElement(uri: String?, localName: String?, qName: String?, attributes: Attributes) {
            val tag = tagName(localName, qName)
            path.addLast(tag)
            text.setLength(0)
            when (tag) {
                "gpx" -> sawGpx = true
                "trk", "rte" -> {
                    name = null
                    type = null
                    segments = mutableListOf()
                    segment = mutableListOf()
                }
                "trkseg" -> segment = mutableListOf()
                "trkpt", "rtept" -> {
                    val lat = attributes.value("lat")?.toDoubleOrNull()
                    val lon = attributes.value("lon")?.toDoubleOrNull()
                    point = if (lat != null && lon != null && lat in -90.0..90.0 && lon in -180.0..180.0) {
                        GpxPoint(lat, lon)
                    } else {
                        null
                    }
                }
            }
        }

        override fun characters(ch: CharArray, start: Int, length: Int) {
            text.append(ch, start, length)
        }

        override fun endElement(uri: String?, localName: String?, qName: String?) {
            val tag = tagName(localName, qName)
            val parent = path.getOrNull(path.size - 2)
            val value = text.toString().trim()
            when {
                tag == "trkpt" || tag == "rtept" -> {
                    point?.let { segment.add(it) }
                    point = null
                }
                point != null -> point = when (tag) {
                    "ele" -> point?.copy(elevation = value.toDoubleOrNull())
                    "time" -> point?.copy(time = parseTime(value))
                    // Garmin TrackPointExtension (gpxtpx:hr) and similar extensions.
                    "hr", "heartrate" -> point?.copy(heartRate = value.toIntOrNull()?.takeIf { it in 20..250 })
                    else -> point
                }
                tag == "name" && (parent == "trk" || parent == "rte") -> name = value.ifEmpty { null }
                tag == "type" && (parent == "trk" || parent == "rte") -> type = value.ifEmpty { null }
                tag == "trkseg" -> if (segment.isNotEmpty()) segments.add(segment)
                tag == "trk" -> tracks.add(GpxTrack(name, type, segments))
                tag == "rte" -> tracks.add(GpxTrack(name, type, listOf(segment).filter { it.isNotEmpty() }))
            }
            path.removeLastOrNull()
            text.setLength(0)
        }

        private fun tagName(localName: String?, qName: String?): String =
            (localName?.takeIf { it.isNotEmpty() } ?: qName?.substringAfter(':') ?: "").lowercase(Locale.ROOT)

        private fun Attributes.value(name: String): String? =
            (0 until length).firstOrNull { getLocalName(it).ifEmpty { getQName(it) } == name }?.let { getValue(it) }
    }
}

/** A GPX track converted to the values of a finished activity. */
data class ImportedActivity(
    val type: ActivityType,
    val startTime: Long,
    val endTime: Long,
    /** Sum of the segment durations, so gaps between segments (pauses) are not counted. */
    val durationMs: Long,
    val distanceMeters: Double,
    /** Timed points, numbered by segment. */
    val points: List<Pair<Int, GpxPoint>>,
)

object GpxImport {
    private val aliases = mapOf(
        "running" to ActivityType.RUN,
        "trailrunning" to ActivityType.TRAIL_RUN,
        "walking" to ActivityType.WALK,
        "hiking" to ActivityType.HIKE,
        "cycling" to ActivityType.CYCLE,
        "biking" to ActivityType.CYCLE,
        "bike" to ActivityType.CYCLE,
        "roadbiking" to ActivityType.CYCLE,
        "roadcycling" to ActivityType.CYCLE,
        "mountainbiking" to ActivityType.MOUNTAIN_BIKE_RIDE,
        "ebiking" to ActivityType.E_BIKE_RIDE,
        "ebikeride" to ActivityType.E_BIKE_RIDE,
        "gravelcycling" to ActivityType.GRAVEL_RIDE,
        "crosscountryskiing" to ActivityType.NORDIC_SKI,
        "skiing" to ActivityType.ALPINE_SKI,
        "snowboarding" to ActivityType.SNOWBOARD,
        "inlineskating" to ActivityType.INLINE_SKATE,
        "iceskating" to ActivityType.ICE_SKATE,
    )

    private fun normalize(text: String) = text.lowercase(Locale.ROOT).filter { it.isLetter() }

    /** Matches GPX `<type>` values such as Guru's own (`trail_run`), Garmin's and Strava's. */
    fun activityType(type: String?): ActivityType? {
        val key = type?.let(::normalize)?.takeIf { it.isNotEmpty() } ?: return null
        return ActivityType.entries.firstOrNull { normalize(it.name) == key || normalize(it.label) == key }
            ?: aliases[key]?.takeIf { it.exists }
    }

    /** Null when the track has too few timestamps to be an activity. */
    fun toActivity(track: GpxTrack, fallbackType: ActivityType): ImportedActivity? {
        val segments = track.segments
            .map { segment -> segment.filter { it.time != null }.sortedBy { it.time } }
            .filter { it.isNotEmpty() }
        val points = segments.flatMapIndexed { index, segment -> segment.map { index to it } }
        if (points.size < 2) return null
        val start = points.minOf { it.second.time!! }
        val end = points.maxOf { it.second.time!! }
        return ImportedActivity(
            type = activityType(track.type) ?: fallbackType,
            startTime = start,
            endTime = end,
            durationMs = segments.sumOf { it.last().time!! - it.first().time!! },
            distanceMeters = Geo.routeDistanceMeters(
                points.map { (segment, p) -> RoutePoint(p.latitude, p.longitude, segment) },
            ),
            points = points,
        )
    }
}
