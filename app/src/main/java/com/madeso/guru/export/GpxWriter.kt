package com.madeso.guru.export

import com.madeso.guru.data.db.ActivityEntity
import com.madeso.guru.data.db.TrackPointEntity
import java.io.Writer
import java.time.Instant
import java.util.Locale

data class ActivityWithPoints(val activity: ActivityEntity, val points: List<TrackPointEntity>)

object GpxWriter {
    fun write(activities: List<ActivityWithPoints>, out: Writer) {
        out.write("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
        out.write(
            "<gpx version=\"1.1\" creator=\"Guru\" xmlns=\"http://www.topografix.com/GPX/1/1\">\n",
        )
        for ((activity, points) in activities) {
            out.write("  <trk>\n")
            out.write("    <name>${escape(activity.type.label)} ${Instant.ofEpochMilli(activity.startTime)}</name>\n")
            out.write("    <type>${escape(activity.type.name.lowercase(Locale.ROOT))}</type>\n")
            for ((_, segmentPoints) in points.groupBy { it.segment }.toSortedMap()) {
                out.write("    <trkseg>\n")
                for (p in segmentPoints) {
                    out.write(
                        String.format(
                            Locale.ROOT,
                            "      <trkpt lat=\"%.7f\" lon=\"%.7f\">",
                            p.latitude,
                            p.longitude,
                        ),
                    )
                    p.altitude?.let { out.write(String.format(Locale.ROOT, "<ele>%.1f</ele>", it)) }
                    out.write("<time>${Instant.ofEpochMilli(p.time)}</time></trkpt>\n")
                }
                out.write("    </trkseg>\n")
            }
            out.write("  </trk>\n")
        }
        out.write("</gpx>\n")
        out.flush()
    }

    private fun escape(text: String): String = text
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
}
