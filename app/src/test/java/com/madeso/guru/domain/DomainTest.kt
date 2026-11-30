package com.madeso.guru.domain

import androidx.health.connect.client.records.ExerciseSessionRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class HeartRateTest {
    @Test
    fun parseMeasurement_uint8() {
        assertEquals(72, HeartRate.parseMeasurement(byteArrayOf(0x00, 72)))
        assertEquals(200, HeartRate.parseMeasurement(byteArrayOf(0x16, 200.toByte(), 0x10, 0x02)))
    }

    @Test
    fun parseMeasurement_uint16() {
        assertEquals(300, HeartRate.parseMeasurement(byteArrayOf(0x01, 0x2C, 0x01)))
    }

    @Test
    fun parseMeasurement_rejectsTruncatedOrZero() {
        assertNull(HeartRate.parseMeasurement(byteArrayOf()))
        assertNull(HeartRate.parseMeasurement(byteArrayOf(0x01, 0x2C)))
        assertNull(HeartRate.parseMeasurement(byteArrayOf(0x00, 0x00)))
    }

    @Test
    fun nearest_picksClosestWithinGap() {
        val samples = listOf(1_000L to 100, 2_000L to 110, 10_000L to 150)
        assertEquals(100, HeartRate.nearest(samples, 0, 5_000))
        assertEquals(110, HeartRate.nearest(samples, 2_400, 5_000))
        assertEquals(150, HeartRate.nearest(samples, 9_000, 5_000))
        assertNull(HeartRate.nearest(samples, 20_000, 5_000))
        assertNull(HeartRate.nearest(emptyList(), 0, 5_000))
    }
}

class GeoTest {
    @Test
    fun distanceMeters_oneDegreeOfLatitude() {
        assertEquals(111_195.0, Geo.distanceMeters(0.0, 0.0, 1.0, 0.0), 1.0)
    }

    @Test
    fun routeDistance_ignoresGapsBetweenSegments() {
        val points = listOf(
            RoutePoint(0.0, 0.0, segment = 0),
            RoutePoint(0.001, 0.0, segment = 0),
            // Paused and moved far away; the jump must not be counted.
            RoutePoint(1.0, 1.0, segment = 1),
            RoutePoint(1.001, 1.0, segment = 1),
        )
        assertEquals(2 * 111.195, Geo.routeDistanceMeters(points), 0.01)
    }

    // An L-shaped route: 0.01° north (≈1112 m), then 0.01° east at the equator (≈1112 m).
    private val route = listOf(LatLon(0.0, 0.0), LatLon(0.01, 0.0), LatLon(0.01, 0.01))

    @Test
    fun progress_projectsOntoClosestLeg() {
        val progress = Geo.progress(route, LatLon(0.01 + 0.0002, 0.005))!!
        assertEquals(1111.95 + 555.97, progress.alongMeters, 1.0)
        assertEquals(555.97, progress.remainingMeters, 1.0)
        assertEquals(22.24, progress.offRouteMeters, 0.5)
    }

    @Test
    fun progress_beforeStartIsClampedToStart() {
        val progress = Geo.progress(route, LatLon(-0.001, 0.0))!!
        assertEquals(0.0, progress.alongMeters, 1e-6)
        assertEquals(111.2, progress.offRouteMeters, 0.5)
        assertNull(Geo.progress(emptyList(), LatLon(0.0, 0.0)))
    }

    @Test
    fun simplify_dropsPointsWithinTolerance() {
        // Nearly straight line with ~1 m wobble, then a real corner.
        val line = (0..10).map { LatLon(it * 0.0001, if (it % 2 == 0) 0.0 else 0.00001) } + LatLon(0.001, 0.001)
        val simplified = Geo.simplify(line, toleranceMeters = 3.0)
        assertEquals(listOf(line.first(), line[10], line.last()), simplified)
    }
}

class RouteSegmentsTest {
    @Test
    fun decode_readsGoogleReferencePolyline() {
        val points = PolylineCodec.decode("_p~iF~ps|U_ulLnnqC_mqNvxq`@", precision = 5)
        assertEquals(listOf(LatLon(38.5, -120.2), LatLon(40.7, -120.95), LatLon(43.252, -126.453)), points)
    }

    @Test
    fun flatten_joinsSegmentsWithoutRepeatingSharedPoints() {
        val a = LatLon(0.0, 0.0)
        val b = LatLon(0.0, 0.001)
        val c = LatLon(0.001, 0.001)
        val segments = listOf(
            RouteSegment(SegmentKind.TAP, Routing.NONE, listOf(a), listOf(a)),
            // A routed tap's line starts at the previous end.
            RouteSegment(SegmentKind.TAP, Routing.FOOT, listOf(b), listOf(a, b)),
            RouteSegment(SegmentKind.DRAW, Routing.NONE, listOf(b, c), listOf(b, c)),
        )
        assertEquals(listOf(a, b, c), RouteSegments.flatten(segments))
    }

    @Test
    fun waypoints_startAtPreviousEndAndKeepBothEndsWhenThinned() {
        val previous = LatLon(-0.001, 0.0)
        // A zig-zag that simplification can't reduce.
        val raw = (0..20).map { LatLon(it * 0.001, if (it % 2 == 0) 0.0 else 0.001) }
        val waypoints = RouteSegments.waypoints(previous, raw, toleranceMeters = 1.0, max = 5)
        assertEquals(5, waypoints.size)
        assertEquals(previous, waypoints.first())
        assertEquals(raw.last(), waypoints.last())
    }
}

class ServerUrlsTest {
    @Test
    fun tileUrlKeepsTemplatesAndExpandsBaseUrls() {
        assertEquals(
            "https://tiles.example.com/osm/{z}/{x}/{y}.png",
            ServerUrls.normalizeTileUrl(" https://tiles.example.com/osm/ "),
        )
        val template = "https://tiles.example.com/{z}/{x}/{y}.png?key=abc"
        assertEquals(template, ServerUrls.normalizeTileUrl(template))
    }

    @Test
    fun invalidUrlsAreRejected() {
        assertNull(ServerUrls.normalizeTileUrl("https://tiles.example.com/{z}/{x}.png"))
        assertNull(ServerUrls.normalizeTileUrl("ftp://tiles.example.com/"))
        assertNull(ServerUrls.normalizeRoutingUrl("routing.example.com"))
        assertNull(ServerUrls.normalizeRoutingUrl("https://"))
    }

    @Test
    fun routingUrlDropsTrailingSlash() {
        assertEquals("http://localhost:5000", ServerUrls.normalizeRoutingUrl("http://localhost:5000/"))
        assertEquals("localhost", ServerUrls.host("http://localhost:5000"))
    }
}

class FormattersTest {
    @Test
    fun duration_formatsMinutesAndHours() {
        assertEquals("00:00", Formatters.duration(-5))
        assertEquals("05:07", Formatters.duration(307_999))
        assertEquals("1:01:01", Formatters.duration(3_661_000))
    }

    @Test
    fun distance_convertsUnits() {
        assertEquals("5.00 km", Formatters.distance(5000.0, UnitSystem.METRIC, Locale.US))
        assertEquals("1.00 mi", Formatters.distance(1609.344, UnitSystem.IMPERIAL, Locale.US))
    }

    @Test
    fun pace_perKmAndMile() {
        assertEquals("5:30 /km", Formatters.pace(5 * 60_000L + 30_000L, 1000.0, UnitSystem.METRIC))
        assertEquals("8:00 /mi", Formatters.pace(8 * 60_000L, 1609.344, UnitSystem.IMPERIAL))
        assertEquals("--:-- /km", Formatters.pace(60_000L, 0.0, UnitSystem.METRIC))
    }

    @Test
    fun speed_perHour() {
        assertEquals("20.0 km/h", Formatters.speed(3_600_000L, 20_000.0, UnitSystem.METRIC, Locale.US))
        assertEquals("0.0 mph", Formatters.speed(0L, 100.0, UnitSystem.IMPERIAL, Locale.US))
    }
}

class EnergyTest {
    private val profile = BodyProfile(weightKg = 70.0, age = 30, sex = Sex.MALE)

    @Test
    fun calories_usesTypeMetWithoutDistance() {
        assertEquals(175.0, Energy.calories(ActivityType.YOGA, BodyProfile(70.0), 3_600_000, 0.0), 1e-6)
        // Running without GPS distance falls back to the type's MET.
        assertEquals(9.8 * 70, Energy.calories(ActivityType.RUN, BodyProfile(70.0), 3_600_000, 0.0), 1e-6)
    }

    @Test
    fun calories_usesRunningSpeed() {
        // 10 km/h: ACSM VO2 = 0.2 * 166.7 + 3.5 = 36.8 ml/kg/min = 10.52 MET.
        assertEquals(736.7, Energy.calories(ActivityType.RUN, BodyProfile(70.0), 3_600_000, 10_000.0), 0.1)
    }

    @Test
    fun heartRate_keytelMale() {
        // (-55.0969 + 0.6309 * 150 + 0.1988 * 70 + 0.2017 * 30) / 4.184
        assertEquals(14.222, Energy.heartRateKcalPerMinute(150, profile)!!, 0.001)
        assertEquals(70 / 60.0, Energy.heartRateKcalPerMinute(40, profile)!!, 1e-9)
        assertNull(Energy.heartRateKcalPerMinute(150, BodyProfile(70.0)))
    }

    @Test
    fun heartRateEnergy_skipsGaps() {
        val samples = (0..60).map { it * 1000L to 150 } + (120_000L to 150) + (121_000L to 150)
        val energy = Energy.heartRateEnergy(samples, profile)
        assertEquals(61_000L, energy.coveredMs)
        assertEquals(14.222 * 61 / 60, energy.kcal, 0.01)
    }

    @Test
    fun calories_combinesHeartRateAndMet() {
        val hr = HeartRateEnergy(kcal = 100.0, coveredMs = 1_800_000)
        val kcal = Energy.calories(ActivityType.YOGA, profile, 3_600_000, 0.0, hr)
        assertEquals(100.0 + 2.5 * 70 / 2, kcal, 1e-6)
    }

    @Test
    fun formatters_water() {
        assertEquals("450 ml", Formatters.water(452.0, UnitSystem.METRIC, Locale.ROOT))
        assertEquals("1.50 l", Formatters.water(1500.0, UnitSystem.METRIC, Locale.ROOT))
        assertEquals("16.9 fl oz", Formatters.water(500.0, UnitSystem.IMPERIAL, Locale.ROOT))
        assertEquals("1,234 kcal", Formatters.calories(1234.4, Locale.US))
    }
}

class GearWearTest {
    @Test
    fun parsesDistanceInUserUnits() {
        assertNull(GearWear.parseDistance("  ", UnitSystem.METRIC))
        assertEquals(12_500.0, GearWear.parseDistance("12,5", UnitSystem.METRIC)!!, 1e-6)
        assertEquals(1609.344, GearWear.parseDistance("1", UnitSystem.IMPERIAL)!!, 1e-6)
    }

    @Test(expected = NumberFormatException::class)
    fun rejectsNegativeDistance() {
        GearWear.parseDistance("-3", UnitSystem.METRIC)
    }

    @Test
    fun formatsInputWithoutTrailingZeros() {
        assertEquals("", GearWear.formatDistanceInput(null, UnitSystem.METRIC))
        assertEquals("800", GearWear.formatDistanceInput(800_000.0, UnitSystem.METRIC))
        assertEquals("12.5", GearWear.formatDistanceInput(12_500.0, UnitSystem.METRIC))
    }

    @Test
    fun wearIsRelativeToRetirementDistance() {
        assertNull(GearWear.fraction(100.0, null))
        assertEquals(0.5, GearWear.fraction(400.0, 800.0)!!, 1e-9)
        assertEquals(false, GearWear.isWornOut(799.0, 800.0))
        assertEquals(true, GearWear.isWornOut(800.0, 800.0))
        assertEquals(false, GearWear.isWornOut(10_000.0, null))
    }
}

class HealthSyncTest {
    @Test
    fun typesToWrite_requiresPermittedSession() {
        val all = HealthDataType.entries.toSet()
        assertEquals(emptySet<HealthDataType>(), HealthSync.typesToWrite(all, all - HealthDataType.SESSION))
        assertEquals(
            setOf(HealthDataType.SESSION, HealthDataType.DISTANCE),
            HealthSync.typesToWrite(setOf(HealthDataType.SESSION, HealthDataType.DISTANCE), all),
        )
        // Granted but not opted into is never written.
        assertEquals(setOf(HealthDataType.SESSION), HealthSync.typesToWrite(setOf(HealthDataType.SESSION), all))
    }

    @Test
    fun duplicateRules_measureOverlapAgainstTheChosenWorkout() {
        val longer = DuplicateRules()
        assertTrue(longer.matches(1_000, 2_000, 1_000, 2_000))
        assertFalse(longer.matches(1_200, 1_400, 1_000, 2_000)) // fully inside, but only 20% of the longer
        assertTrue(longer.matches(1_300, 2_300, 1_000, 2_000)) // 70%
        assertFalse(longer.matches(1_500, 2_500, 1_000, 2_000)) // 50%
        assertFalse(longer.matches(2_000, 3_000, 1_000, 2_000)) // back to back
        val shorter = DuplicateRules(basis = OverlapBasis.SHORTER, minOverlapPercent = 50)
        assertTrue(shorter.matches(1_200, 1_400, 1_000, 2_000))
        assertTrue(shorter.matches(1_500, 2_500, 1_000, 2_000))
        assertFalse(DuplicateRules(enabled = false).matches(1_000, 2_000, 1_000, 2_000))
    }
    @Test
    fun exerciseType_roundTripsForCommonTypes() {
        for (type in listOf(ActivityType.RUN, ActivityType.WALK, ActivityType.HIKE, ActivityType.CYCLE, ActivityType.YOGA)) {
            assertEquals(type, HealthSync.activityType(HealthSync.exerciseType(type)))
        }
        assertEquals(ActivityType.RUN, HealthSync.activityType(ExerciseSessionRecord.EXERCISE_TYPE_RUNNING_TREADMILL))
        assertEquals(ActivityType.OTHER, HealthSync.activityType(ExerciseSessionRecord.EXERCISE_TYPE_PARAGLIDING))
    }

    @Test
    fun clientRecordId_isStablePerActivityAndKind() {
        assertEquals("guru-7-session", HealthSync.clientRecordId(7, "session"))
        assertEquals("guru-7-heart-rate-2", HealthSync.clientRecordId(7, "heart-rate", 2))
    }
}

class MapTilesTest {
    private val custom = TileProvider("custom-1", "Mine", "https://tiles.example.com/{z}/{x}/{y}.png", "© Me")

    @Test
    fun builtInProviders_areValidKeylessTileUrlsWithAttribution() {
        for (provider in TileProviders.builtIn) {
            assertEquals(provider.url, ServerUrls.normalizeTileUrl(provider.url))
            assertFalse(provider.url.contains("key", ignoreCase = true))
            assertTrue(provider.attribution.contains("OpenStreetMap"))
        }
    }

    @Test
    fun merge_replacesEditedBuiltInsAndAppendsCustom() {
        val edited = TileProviders.builtIn[1].copy(attribution = "edited")
        val all = TileProviders.merge(listOf(custom, edited))
        assertEquals(TileProviders.builtIn.size + 1, all.size)
        assertEquals("edited", all[1].attribution)
        assertEquals(custom, all.last())
        assertEquals(TileProviders.DEFAULT_ID, TileProviders.select(all, "deleted").id)
    }

    @Test
    fun save_dropsBuiltInEditedBackToDefault() {
        val original = TileProviders.builtIn[2]
        val saved = TileProviders.save(emptyList(), original.copy(name = "Renamed"))
        assertEquals(1, saved.size)
        assertEquals(emptyList<TileProvider>(), TileProviders.save(saved, original))
    }

    @Test
    fun encode_roundTripsAndStripsSeparators() {
        val tricky = custom.copy(name = "A\u001Eb\u001Fc", description = "notes, with | symbols")
        val decoded = TileProviders.decode(TileProviders.encode(listOf(tricky, custom)))
        assertEquals(listOf(tricky.copy(name = "Abc"), custom), decoded)
        assertEquals(emptyList<TileProvider>(), TileProviders.decode(null))
    }

    @Test
    fun legacyUrl_selectsBuiltInOrBecomesCustom() {
        val topo = TileProviders.builtIn.first { it.id == "opentopomap" }
        assertEquals(topo.id to emptyList<TileProvider>(), TileProviders.fromLegacyUrl(topo.url, emptyList()))
        val (id, saved) = TileProviders.fromLegacyUrl("https://x.example/{z}/{x}/{y}.png", listOf(custom))
        assertEquals("custom-2", id)
        assertEquals("https://x.example/{z}/{x}/{y}.png", saved.last().url)
    }

    @Test
    fun autoColors_followTheme() {
        assertEquals(MapColors.NIGHT, MapColors.AUTO.resolve(darkTheme = true))
        assertEquals(MapColors.NORMAL, MapColors.AUTO.resolve(darkTheme = false))
        assertEquals(MapColors.GRAYSCALE, MapColors.GRAYSCALE.resolve(darkTheme = true))
    }
}
