package com.madeso.guru.domain

import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.metadata.Device
import androidx.health.connect.client.records.metadata.Metadata
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HealthShareTest {
    private val session = HealthDataType.SESSION
    private val route = HealthDataType.ROUTE

    @Test
    fun shareState() {
        assertEquals(ShareState.OFF, HealthSync.shareState(route, setOf(session), setOf(session, route)))
        assertEquals(ShareState.NOT_ALLOWED, HealthSync.shareState(route, setOf(session, route), setOf(session)))
        assertEquals(ShareState.NEEDS_SESSIONS, HealthSync.shareState(route, setOf(session, route), setOf(route)))
        assertEquals(ShareState.SHARED, HealthSync.shareState(route, setOf(session, route), setOf(session, route)))
        assertEquals(ShareState.SHARED, HealthSync.shareState(session, setOf(session), setOf(session)))
    }

    @Test
    fun toggleKeepsSessionsIncluded() {
        assertEquals(setOf(session, route), HealthSync.toggle(emptySet(), route, on = true))
        assertEquals(setOf(session), HealthSync.toggle(setOf(session, route), route, on = false))
        assertEquals(emptySet<HealthDataType>(), HealthSync.toggle(setOf(session, route), session, on = false))
    }

    @Test
    fun exerciseTypesFromOtherApps() {
        assertEquals("Walking", HealthSync.exerciseTypeName(ExerciseSessionRecord.EXERCISE_TYPE_WALKING))
        assertEquals("Running treadmill", HealthSync.exerciseTypeName(ExerciseSessionRecord.EXERCISE_TYPE_RUNNING_TREADMILL))
        assertEquals("Health Connect exercise type 999", HealthSync.exerciseTypeName(999))
        assertEquals(ActivityType.RUN, HealthSync.activityType(ExerciseSessionRecord.EXERCISE_TYPE_RUNNING))
        assertEquals(ActivityType.WALK, HealthSync.activityType(ExerciseSessionRecord.EXERCISE_TYPE_WALKING))
        assertEquals(ActivityType.CYCLE, HealthSync.activityType(ExerciseSessionRecord.EXERCISE_TYPE_BIKING))
        assertEquals(ActivityType.HIKE, HealthSync.activityType(ExerciseSessionRecord.EXERCISE_TYPE_HIKING))
        assertEquals(ActivityType.ICE_SKATE, HealthSync.activityType(ExerciseSessionRecord.EXERCISE_TYPE_ICE_SKATING))
        assertEquals(ActivityType.OTHER, HealthSync.activityType(ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_POOL))
    }

    @Test
    fun importMappingUsesOverridesThenCustomTypesThenFallback() {
        val swim = ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_POOL
        val kayak = ActivityTypeInfo("CUSTOM_1", "Kayak", BuiltInActivityTypes.OTHER, "kayaking", 5.0, true, false, exerciseType = swim)
        val catalog = ActivityTypeCatalog(BuiltInActivityTypes.categories, BuiltInActivityTypes.types + kayak)
        assertEquals(kayak.type, HealthSync.activityType(swim, catalog))
        assertEquals(null, HealthSync.importWarning(swim, catalog))

        val overridden = ActivityTypeCatalog(
            BuiltInActivityTypes.categories,
            BuiltInActivityTypes.types + kayak,
            importOverrides = mapOf(ExerciseSessionRecord.EXERCISE_TYPE_RUNNING to ActivityType.TRAIL_RUN.name, swim to "GONE"),
        )
        assertEquals(ActivityType.TRAIL_RUN, HealthSync.activityType(ExerciseSessionRecord.EXERCISE_TYPE_RUNNING, overridden))
        // An override to a deleted type falls back to the default mapping.
        assertEquals(kayak.type, HealthSync.activityType(swim, overridden))

        val withoutRun = ActivityTypeCatalog(BuiltInActivityTypes.categories, BuiltInActivityTypes.types.filter { it.key != ActivityType.RUN.name })
        assertEquals(ActivityType.TRAIL_RUN, HealthSync.activityType(ExerciseSessionRecord.EXERCISE_TYPE_RUNNING, withoutRun))
    }

    @Test
    fun importWarningOnlyForOther() {
        assertEquals(null, HealthSync.importWarning(ExerciseSessionRecord.EXERCISE_TYPE_RUNNING))
        assertEquals(
            "Guru has no type matching \"Swimming pool\", so it was imported as Other",
            HealthSync.importWarning(ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_POOL),
        )
        assertEquals(
            "The source app didn't say what kind of workout this was, so it was imported as Other",
            HealthSync.importWarning(ExerciseSessionRecord.EXERCISE_TYPE_OTHER_WORKOUT),
        )
    }

    @Test
    fun warningsShowInRunStatusAndSummary() {
        assertEquals(SyncStatus.WARNINGS, SyncHistory.status(listOf(SyncAction.IMPORTED), null, warnings = 1))
        assertEquals(SyncStatus.SUCCESS, SyncHistory.status(listOf(SyncAction.IMPORTED), null, warnings = 0))
        assertEquals(SyncStatus.PARTIAL, SyncHistory.status(listOf(SyncAction.IMPORTED, SyncAction.FAILED), null, warnings = 1))
        assertEquals("2 imported, 1 warning", SyncHistory.summary(listOf(SyncAction.IMPORTED, SyncAction.IMPORTED), warnings = 1))
    }

    private fun session(id: String, app: String, route: RouteAvailability = RouteAvailability.NONE, start: Long = 0, end: Long = 3_600_000) =
        ImportSession(id, "pkg.$app", app, null, ExerciseSessionRecord.EXERCISE_TYPE_RUNNING, null, start, end, route)

    private fun plan(
        vararg sessions: ImportSession,
        existing: List<ExistingActivity> = emptyList(),
        known: Set<String> = emptySet(),
        rules: DuplicateRules = DuplicateRules(),
        preferredApp: String? = null,
        skipped: Set<String> = emptySet(),
        existingMatch: ExistingMatch = ExistingMatch.SKIP,
    ): Map<String, ImportDecision> =
        HealthImport.plan(ImportSource(sessions.toList(), existing, known, "pkg.Guru"), rules, preferredApp, skipped, existingMatch)
            .associate { it.session.id to it.decision }

    private fun imported(decisions: Map<String, ImportDecision>) = decisions.filterValues { it.imports }.keys

    @Test
    fun sameWorkoutPrefersTheVersionWithARoute() {
        val watch = session("watch", "Fitbit")
        val phone = session("phone", "Strava", RouteAvailability.NEEDS_CONSENT, start = 60_000, end = 3_500_000)
        val other = session("later", "Fitbit", start = 10_000_000, end = 11_000_000)
        val decisions = plan(watch, phone, other)
        assertEquals(setOf("phone", "later"), imported(decisions))
        assertEquals("phone", (decisions["watch"] as ImportDecision.SameAsSession).sessionId)
    }

    @Test
    fun preferredAppWinsOverARoute() {
        val watch = session("watch", "Fitbit")
        val phone = session("phone", "Strava", RouteAvailability.POINTS)
        assertEquals(setOf("watch"), imported(plan(watch, phone, preferredApp = "Fitbit")))
    }

    @Test
    fun routeInGuruBeatsRouteNeedingConsentThenLongestWins() {
        assertEquals(
            setOf("points"),
            imported(plan(session("consent", "A", RouteAvailability.NEEDS_CONSENT), session("points", "B", RouteAvailability.POINTS))),
        )
        assertEquals(setOf("long"), imported(plan(session("short", "A", end = 3_000_000), session("long", "B"))))
    }

    @Test
    fun sessionsOfTheSameAppAreNeverTheSameWorkout() {
        val first = session("first", "Fitbit")
        val copy = session("copy", "Fitbit", start = 60_000)
        assertEquals(setOf("first", "copy"), imported(plan(first, copy)))
        val fromFitbit = ExistingActivity(1, ActivityType.RUN, 0, 3_600_000, "Fitbit")
        assertEquals(setOf("first"), imported(plan(first, existing = listOf(fromFitbit))))
        val inGuru = fromFitbit.copy(app = HealthImport.GURU_APP)
        assertTrue(plan(first, existing = listOf(inGuru))["first"] is ImportDecision.SameAsActivity)
    }

    @Test
    fun guruOwnSessionsStillMatchGuruActivities() {
        val own = ImportSession("own", "pkg.Guru", "Guru", null, 0, null, 0, 3_600_000, RouteAvailability.NONE)
        val inGuru = ExistingActivity(1, ActivityType.RUN, 0, 3_600_000, HealthImport.GURU_APP)
        assertTrue(plan(own, existing = listOf(inGuru))["own"] is ImportDecision.SameAsActivity)
    }

    @Test
    fun shortSessionInsideALongOneIsKeptUnlessMeasuredAgainstTheShorter() {
        val long = session("long", "A")
        val short = session("short", "B", start = 600_000, end = 1_200_000)
        assertEquals(setOf("long", "short"), imported(plan(long, short)))
        assertEquals(setOf("long"), imported(plan(long, short, rules = DuplicateRules(basis = OverlapBasis.SHORTER))))
        assertEquals(setOf("a", "b"), imported(plan(session("a", "A"), session("b", "B"), rules = DuplicateRules(enabled = false))))
    }

    @Test
    fun flaggedMatchesAreImportedAndMarkedButGuruOwnSessionsAreNot() {
        val recorded = ExistingActivity(1, ActivityType.RUN, 0, 3_600_000, HealthImport.GURU_APP)
        val watch = session("watch", "Fitbit", start = 60_000)
        val own = ImportSession("own", "pkg.Guru", "Guru", null, 0, null, 0, 3_600_000, RouteAvailability.NONE)
        val decisions = plan(watch, own, existing = listOf(recorded), existingMatch = ExistingMatch.FLAG)
        val marked = decisions["watch"] as ImportDecision.ImportAsDuplicate
        assertEquals(1L, marked.activity.id)
        assertEquals(98, marked.overlapPercent)
        assertTrue(decisions["own"] is ImportDecision.SameAsActivity)
    }

    @Test
    fun theImportedSessionOfAGroupInheritsAnotherMembersMatch() {
        // Only the watch session overlaps the activity enough, but the phone one with the route is imported.
        val recorded = ExistingActivity(1, ActivityType.RUN, 0, 1_500_000, HealthImport.GURU_APP)
        val watch = session("watch", "Fitbit", end = 2_400_000)
        val phone = session("phone", "Strava", RouteAvailability.POINTS, end = 3_000_000)
        val decisions = plan(watch, phone, existing = listOf(recorded), existingMatch = ExistingMatch.FLAG)
        assertEquals(setOf("phone"), imported(decisions))
        assertEquals(50, (decisions["phone"] as ImportDecision.ImportAsDuplicate).overlapPercent)
    }

    @Test
    fun duplicateOfFallsBackToADirectMatch() {
        val recorded = ExistingActivity(1, ActivityType.RUN, 0, 3_600_000, HealthImport.GURU_APP)
        val source = ImportSource(listOf(session("watch", "Fitbit")), listOf(recorded), emptySet(), "pkg.Guru")
        val item = ImportPlanItem(source.sessions.single(), ImportDecision.Import)
        assertEquals(1L, HealthImport.duplicateOf(item, source, DuplicateRules())?.activity?.id)
        val own = ImportPlanItem(ImportSession("own", "pkg.Guru", "Guru", null, 0, null, 0, 3_600_000, RouteAvailability.NONE), ImportDecision.Import)
        assertEquals(null, HealthImport.duplicateOf(own, source, DuplicateRules()))
    }

    @Test
    fun knownBrokenAndSkippedSessionsAreNotImported() {
        val decisions = plan(
            session("known", "A"),
            session("broken", "B", start = 5_000_000, end = 5_000_000),
            session("skipped", "C", start = 7_000_000, end = 8_000_000),
            known = setOf("known"),
            skipped = setOf("pkg.C"),
        )
        assertEquals(ImportDecision.AlreadyInGuru, decisions["known"])
        assertEquals(ImportDecision.Invalid, decisions["broken"])
        assertEquals(ImportDecision.SkippedApp, decisions["skipped"])
    }

    @Test
    fun deviceLabel() {
        assertEquals(
            "Watch • Google Pixel Watch 3 • detected automatically",
            HealthImport.deviceLabel(Device.TYPE_WATCH, "Google", "Pixel Watch 3", Metadata.RECORDING_METHOD_AUTOMATICALLY_RECORDED),
        )
        assertEquals(null, HealthImport.deviceLabel(null, null, " ", 0))
    }

    @Test
    fun defaultMergeTakesEachKindFromTheCopyThatHasIt() {
        val watch = MergeCandidate("watch", "Fitbit", setOf(HealthDataType.SESSION, HealthDataType.HEART_RATE, HealthDataType.STEPS), RouteAvailability.NONE)
        val phone = MergeCandidate("phone", "Strava", setOf(HealthDataType.SESSION, HealthDataType.DISTANCE, HealthDataType.ROUTE), RouteAvailability.POINTS)
        val choice = HealthSync.defaultMerge(listOf(watch, phone), base = "watch")
        assertEquals("watch", choice.base)
        assertEquals("phone", choice.sources[HealthDataType.ROUTE])
        assertEquals("watch", choice.sources[HealthDataType.HEART_RATE])
        assertEquals("phone", choice.sources[HealthDataType.DISTANCE])
        assertEquals("watch", choice.sources[HealthDataType.STEPS])
        assertEquals(null, choice.sources[HealthDataType.CALORIES])
    }

    @Test
    fun partsRoundTrip() {
        val parts = mapOf(HealthDataType.ROUTE to "Strava", HealthDataType.HEART_RATE to "Fitbit")
        assertEquals(parts, HealthSync.decodeParts(HealthSync.encodeParts(parts)))
        assertEquals("GPS routes from Strava, heart rate from Fitbit", HealthSync.describeParts(parts))
        assertEquals(emptyMap<HealthDataType, String>(), HealthSync.decodeParts(null))
    }
}
