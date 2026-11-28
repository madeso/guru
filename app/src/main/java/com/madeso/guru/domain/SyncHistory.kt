package com.madeso.guru.domain

/** What a Health Connect sync run did. Persisted by [name], so never rename or remove constants. */
enum class SyncOperation(val label: String) {
    EXPORT("Exported to Health Connect"),
    IMPORT("Imported from Health Connect"),
    REMOVE("Removed from Health Connect"),
    UNDO_IMPORT("Deleted imported activities"),
    UNLINK("Unlinked from Health Connect"),
    REPLACE_SOURCE("Changed source app"),
    REIMPORT("Imported again"),
}

/** Why a sync run happened. Persisted by [name], so never rename or remove constants. */
enum class SyncTrigger(val label: String) {
    AUTO("Automatic"),
    MANUAL("Manual"),
    ACTIVITY_DELETED("Activity deleted"),
    REVERT("Revert"),
}

/** What happened to one activity in a run. Persisted by [name], so never rename or remove constants. */
enum class SyncAction(val label: String, val failed: Boolean = false) {
    EXPORTED("Exported"),
    UPDATED("Updated"),
    IMPORTED("Imported"),
    REMOVED("Removed from Health Connect"),
    DELETED("Deleted from Guru"),
    UNLINKED("Link forgotten"),
    SKIPPED("Skipped"),
    FAILED("Failed", failed = true),
}

enum class SyncStatus(val label: String) {
    SUCCESS("Succeeded"),
    WARNINGS("Succeeded with warnings"),
    PARTIAL("Partly failed"),
    FAILED("Failed"),
    NOTHING("Nothing to do"),
}

/** One activity touched by a sync run, as recorded. */
data class SyncItem(val activityId: Long?, val action: SyncAction)

object SyncHistory {
    /** Older runs beyond this are dropped. */
    const val MAX_RUNS = 200

    fun operation(name: String): SyncOperation = SyncOperation.entries.firstOrNull { it.name == name } ?: SyncOperation.EXPORT
    fun trigger(name: String): SyncTrigger = SyncTrigger.entries.firstOrNull { it.name == name } ?: SyncTrigger.MANUAL
    fun action(name: String): SyncAction = SyncAction.entries.firstOrNull { it.name == name } ?: SyncAction.FAILED

    fun status(actions: List<SyncAction>, error: String?, warnings: Int = 0): SyncStatus {
        val failed = actions.count { it.failed }
        val done = actions.count { !it.failed && it != SyncAction.SKIPPED }
        return when {
            error != null || (failed > 0 && done == 0) -> if (done > 0) SyncStatus.PARTIAL else SyncStatus.FAILED
            failed > 0 -> SyncStatus.PARTIAL
            done == 0 -> SyncStatus.NOTHING
            warnings > 0 -> SyncStatus.WARNINGS
            else -> SyncStatus.SUCCESS
        }
    }

    /** E.g. "2 exported, 1 updated, 1 failed, 3 already in Guru". */
    fun summary(actions: List<SyncAction>, skippedDuplicates: Int = 0, warnings: Int = 0): String {
        val parts = SyncAction.entries.mapNotNull { action ->
            val count = actions.count { it == action }
            if (count == 0) null else "$count ${action.label.lowercase()}"
        }.toMutableList()
        if (skippedDuplicates > 0) parts += "$skippedDuplicates already in Guru"
        if (warnings > 0) parts += if (warnings == 1) "1 warning" else "$warnings warnings"
        return parts.joinToString(", ").ifEmpty { "No activities" }
    }

    /** The operation that undoes [operation], or null when it can't be undone. */
    fun revertOperation(operation: SyncOperation): SyncOperation? = when (operation) {
        SyncOperation.EXPORT -> SyncOperation.REMOVE
        SyncOperation.REMOVE -> SyncOperation.EXPORT
        SyncOperation.IMPORT -> SyncOperation.UNDO_IMPORT
        // The deleted activities are gone; importing again brings them back.
        SyncOperation.UNDO_IMPORT -> null
        // Nothing changed in Health Connect; exporting again links the activity again.
        SyncOperation.UNLINK -> null
        // The previous version can be chosen again the same way.
        SyncOperation.REPLACE_SOURCE -> null
        SyncOperation.REIMPORT -> null
    }

    /** Items of a run that a revert acts on. */
    fun revertableItems(operation: SyncOperation, items: List<SyncItem>): List<Long> {
        val actions = when (operation) {
            SyncOperation.EXPORT -> setOf(SyncAction.EXPORTED, SyncAction.UPDATED)
            SyncOperation.REMOVE -> setOf(SyncAction.REMOVED)
            SyncOperation.IMPORT -> setOf(SyncAction.IMPORTED)
            SyncOperation.UNDO_IMPORT, SyncOperation.UNLINK, SyncOperation.REPLACE_SOURCE, SyncOperation.REIMPORT -> emptySet()
        }
        return items.filter { it.action in actions }.mapNotNull { it.activityId }.distinct()
    }

    fun canRevert(operation: SyncOperation, items: List<SyncItem>, revertedBy: Long?): Boolean =
        revertedBy == null && revertOperation(operation) != null && revertableItems(operation, items).isNotEmpty()

    /** Explains what reverting a run of [operation] does, shown before the user confirms. */
    fun revertDescription(operation: SyncOperation): String = when (operation) {
        SyncOperation.EXPORT ->
            "Removes the exported activities from Health Connect. Updated activities are removed completely, " +
                "not restored to their earlier version. They stay in Guru and can be exported again."
        SyncOperation.REMOVE -> "Exports the removed activities to Health Connect again, if they are still in Guru."
        SyncOperation.IMPORT ->
            "Deletes the imported activities from Guru. Workouts in Health Connect are not touched and can be " +
                "imported again."
        SyncOperation.UNDO_IMPORT -> "This can't be reverted. Import from Health Connect again instead."
        SyncOperation.UNLINK -> "This can't be reverted. Exporting the activity again links it again."
        SyncOperation.REPLACE_SOURCE -> "To go back, choose the earlier app again with Choose source on the activity."
        SyncOperation.REIMPORT -> "This can't be reverted; the activity has the data Health Connect has now."
    }
}
