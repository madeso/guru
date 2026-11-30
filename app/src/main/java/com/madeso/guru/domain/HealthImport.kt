package com.madeso.guru.domain

import androidx.health.connect.client.records.metadata.Device
import androidx.health.connect.client.records.metadata.Metadata

/** What an overlap is measured against when deciding whether two workouts are the same. Persisted by [name]. */
enum class OverlapBasis(val label: String, val description: String) {
    LONGER("Longer workout", "Most of both workouts must overlap, so a short workout inside a long one is kept"),
    SHORTER("Shorter workout", "A short workout that lies inside a longer one counts as the same workout"),
}

/**
 * When two workouts from different apps are the same workout: they overlap by at least [minOverlapPercent] of
 * the [basis] one. Workouts from the same app are never the same workout. With [enabled] off nothing matches.
 */
data class DuplicateRules(
    val enabled: Boolean = true,
    val basis: OverlapBasis = OverlapBasis.LONGER,
    val minOverlapPercent: Int = DEFAULT_OVERLAP_PERCENT,
) {
    /** Overlap of the two ranges as a fraction of the [basis] one. */
    fun overlap(aStart: Long, aEnd: Long, bStart: Long, bEnd: Long): Double {
        val shared = (minOf(aEnd, bEnd) - maxOf(aStart, bStart)).coerceAtLeast(0)
        val length = when (basis) {
            OverlapBasis.LONGER -> maxOf(aEnd - aStart, bEnd - bStart)
            OverlapBasis.SHORTER -> minOf(aEnd - aStart, bEnd - bStart)
        }
        if (length <= 0) return if (aStart in bStart..bEnd || bStart in aStart..aEnd) 1.0 else 0.0
        return (shared.toDouble() / length).coerceAtMost(1.0)
    }

    fun matches(aStart: Long, aEnd: Long, bStart: Long, bEnd: Long): Boolean =
        enabled && overlap(aStart, aEnd, bStart, bEnd) * 100 >= minOverlapPercent - 1e-9

    companion object {
        const val DEFAULT_OVERLAP_PERCENT = 60
        const val MIN_OVERLAP_PERCENT = 10
    }
}

/** What an import does with a workout that is the same as an activity already in Guru. Persisted by [name]. */
enum class ExistingMatch(val label: String, val description: String) {
    FLAG("Import and mark it", "Imported and marked as a potential duplicate, so you can compare and merge them"),
    SKIP("Skip it", "Not imported"),
}

/** A Health Connect exercise session found by an import, before anything is stored. */
data class ImportSession(
    val id: String,
    val packageName: String,
    /** Name of the app that wrote it. */
    val app: String,
    /** E.g. "Watch • Google Pixel Watch 3 • detected automatically"; null when Health Connect knows nothing. */
    val device: String?,
    val exerciseType: Int,
    val title: String?,
    val start: Long,
    val end: Long,
    val route: RouteAvailability,
) {
    fun toCandidate() = SessionCandidate(id, start, end, app, route)
}

/** A finished activity already in Guru; [app] is the app it was imported from, or [HealthImport.GURU_APP]. */
data class ExistingActivity(val id: Long, val type: ActivityType, val start: Long, val end: Long, val app: String)

/** Everything an import plan is made from: what Health Connect has and what Guru has. */
data class ImportSource(
    val sessions: List<ImportSession>,
    val existing: List<ExistingActivity>,
    /** Sessions Guru already exported or imported. */
    val knownIds: Set<String>,
    /** Guru's own package; its sessions are copies of Guru activities. */
    val ownPackage: String,
)

/** What an import does with one session. */
sealed interface ImportDecision {
    val imports: Boolean get() = false

    data object Import : ImportDecision {
        override val imports = true
    }

    data object AlreadyInGuru : ImportDecision
    data object Invalid : ImportDecision
    data object SkippedApp : ImportDecision

    /** Same workout as activity [activity] already in Guru. */
    data class SameAsActivity(val activity: ExistingActivity, val overlapPercent: Int) : ImportDecision

    /** Imported, but marked as a potential duplicate of [activity] already in Guru, for the user to compare. */
    data class ImportAsDuplicate(val activity: ExistingActivity, val overlapPercent: Int) : ImportDecision {
        override val imports = true
    }

    /** Same workout as session [sessionId] of another app, which is imported instead. */
    data class SameAsSession(val sessionId: String, val app: String, val overlapPercent: Int) : ImportDecision
}

data class ImportPlanItem(val session: ImportSession, val decision: ImportDecision)

/** An app sessions were found from, with how many and whether it is skipped. */
data class ImportApp(val packageName: String, val app: String, val sessions: Int, val skipped: Boolean)

object HealthImport {
    const val GURU_APP = "Guru"

    /**
     * Decides for every session of [source] whether it is imported, in time order: sessions Guru knows, broken
     * ones and those of [skippedPackages] are skipped; then a session that is the same workout ([rules]) as an
     * activity in Guru from another app is skipped; of the rest, sessions that are the same workout are grouped
     * and only the best of each group ([HealthSync.candidateOrder]) is imported. Sessions of the same app are
     * never the same workout, except Guru's own, which are copies of Guru's activities.
     *
     * With [existingMatch] [ExistingMatch.FLAG] a session that is the same as an activity in Guru is imported
     * anyway (unless it is Guru's own copy) and marked as a potential duplicate of that activity.
     */
    fun plan(
        source: ImportSource,
        rules: DuplicateRules,
        preferredApp: String?,
        skippedPackages: Set<String>,
        existingMatch: ExistingMatch = ExistingMatch.SKIP,
    ): List<ImportPlanItem> {
        val decisions = mutableMapOf<String, ImportDecision>()
        val candidates = mutableListOf<ImportSession>()
        val matches = mutableMapOf<String, ImportDecision.ImportAsDuplicate>()
        for (session in source.sessions) {
            val own = session.packageName == source.ownPackage
            val sameActivity = matchingActivity(session, source, rules)
            decisions[session.id] = when {
                session.id in source.knownIds -> ImportDecision.AlreadyInGuru
                session.end <= session.start -> ImportDecision.Invalid
                session.packageName in skippedPackages -> ImportDecision.SkippedApp
                sameActivity != null && (own || existingMatch == ExistingMatch.SKIP) -> ImportDecision.SameAsActivity(
                    sameActivity,
                    percent(rules.overlap(session.start, session.end, sameActivity.start, sameActivity.end)),
                )
                sameActivity != null -> {
                    matches[session.id] = ImportDecision.ImportAsDuplicate(
                        sameActivity,
                        percent(rules.overlap(session.start, session.end, sameActivity.start, sameActivity.end)),
                    )
                    candidates += session
                    continue
                }
                else -> {
                    candidates += session
                    continue
                }
            }
        }
        val groups = mutableListOf<MutableList<ImportSession>>()
        for (candidate in candidates.sortedBy { it.start }) {
            val group = groups.firstOrNull { group ->
                group.none { it.app == candidate.app } &&
                    group.any { rules.matches(candidate.start, candidate.end, it.start, it.end) }
            }
            if (group != null) group += candidate else groups += mutableListOf(candidate)
        }
        val order = HealthSync.candidateOrder(preferredApp)
        for (group in groups) {
            val best = group.minWith { a, b -> order.compare(a.toCandidate(), b.toCandidate()) }
            // The imported one stands for the whole group, so it is marked if any of them matched.
            val match = (matches[best.id] ?: group.firstNotNullOfOrNull { matches[it.id] })
                ?.let { it.copy(overlapPercent = percent(rules.overlap(best.start, best.end, it.activity.start, it.activity.end))) }
            for (session in group) {
                decisions[session.id] = if (session === best) {
                    match ?: ImportDecision.Import
                } else {
                    ImportDecision.SameAsSession(best.id, best.app, percent(rules.overlap(session.start, session.end, best.start, best.end)))
                }
            }
        }
        return source.sessions.sortedBy { it.start }.map { ImportPlanItem(it, decisions.getValue(it.id)) }
    }

    /**
     * The activity in Guru that [session] is the same workout as ([rules]), if any; activities imported from the
     * session's own app never are, except for Guru's own sessions.
     */
    fun matchingActivity(session: ImportSession, source: ImportSource, rules: DuplicateRules): ExistingActivity? {
        val own = session.packageName == source.ownPackage
        return source.existing
            .filter { (own || it.app != session.app) && rules.matches(session.start, session.end, it.start, it.end) }
            .maxByOrNull { rules.overlap(session.start, session.end, it.start, it.end) }
    }

    /**
     * The potential duplicate mark for an imported [session]: what [plan] decided, or else (for a session the
     * user chose to import anyway) the activity it matches. Guru's own sessions are never marked.
     */
    fun duplicateOf(item: ImportPlanItem, source: ImportSource, rules: DuplicateRules): ImportDecision.ImportAsDuplicate? {
        (item.decision as? ImportDecision.ImportAsDuplicate)?.let { return it }
        val session = item.session
        if (session.packageName == source.ownPackage) return null
        val match = matchingActivity(session, source, rules) ?: return null
        return ImportDecision.ImportAsDuplicate(match, percent(rules.overlap(session.start, session.end, match.start, match.end)))
    }

    /** Apps of [sessions] (Guru's own left out), with the skipped ones marked, by name. */
    fun apps(source: ImportSource, skippedPackages: Set<String>): List<ImportApp> =
        source.sessions.filter { it.packageName != source.ownPackage }
            .groupBy { it.packageName }
            .map { (pkg, sessions) -> ImportApp(pkg, sessions.first().app, sessions.size, pkg in skippedPackages) }
            .sortedBy { it.app.lowercase() }

    private fun percent(fraction: Double) = (fraction * 100).toInt()

    /** E.g. "Watch • Google Pixel Watch 3 • detected automatically"; null when there is nothing to say. */
    fun deviceLabel(type: Int?, manufacturer: String?, model: String?, recordingMethod: Int): String? {
        val kind = when (type) {
            Device.TYPE_WATCH -> "Watch"
            Device.TYPE_PHONE -> "Phone"
            Device.TYPE_SCALE -> "Scale"
            Device.TYPE_RING -> "Ring"
            Device.TYPE_HEAD_MOUNTED -> "Head mounted device"
            Device.TYPE_FITNESS_BAND -> "Fitness band"
            Device.TYPE_CHEST_STRAP -> "Chest strap"
            Device.TYPE_SMART_DISPLAY -> "Smart display"
            else -> null
        }
        val name = listOfNotNull(manufacturer?.takeIf { it.isNotBlank() }, model?.takeIf { it.isNotBlank() })
            .distinct().joinToString(" ").takeIf { it.isNotEmpty() }
        val method = when (recordingMethod) {
            Metadata.RECORDING_METHOD_ACTIVELY_RECORDED -> "recorded as a workout"
            Metadata.RECORDING_METHOD_AUTOMATICALLY_RECORDED -> "detected automatically"
            Metadata.RECORDING_METHOD_MANUAL_ENTRY -> "entered by hand"
            else -> null
        }
        return listOfNotNull(kind, name, method).joinToString(" • ").takeIf { it.isNotEmpty() }
    }
}
