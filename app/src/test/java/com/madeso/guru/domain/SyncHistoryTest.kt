package com.madeso.guru.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncHistoryTest {
    @Test
    fun status() {
        assertEquals(SyncStatus.SUCCESS, SyncHistory.status(listOf(SyncAction.EXPORTED, SyncAction.SKIPPED), null))
        assertEquals(SyncStatus.PARTIAL, SyncHistory.status(listOf(SyncAction.EXPORTED, SyncAction.FAILED), null))
        assertEquals(SyncStatus.FAILED, SyncHistory.status(listOf(SyncAction.FAILED), null))
        assertEquals(SyncStatus.FAILED, SyncHistory.status(emptyList(), "No permission"))
        assertEquals(SyncStatus.PARTIAL, SyncHistory.status(listOf(SyncAction.IMPORTED), "Read failed"))
        assertEquals(SyncStatus.NOTHING, SyncHistory.status(listOf(SyncAction.SKIPPED), null))
    }

    @Test
    fun summary() {
        assertEquals(
            "2 exported, 1 failed",
            SyncHistory.summary(listOf(SyncAction.EXPORTED, SyncAction.FAILED, SyncAction.EXPORTED)),
        )
        assertEquals("1 imported, 4 already in Guru", SyncHistory.summary(listOf(SyncAction.IMPORTED), 4))
        assertEquals("No activities", SyncHistory.summary(emptyList()))
    }

    @Test
    fun revertTargetsOnlyChangedActivities() {
        val items = listOf(
            SyncItem(1, SyncAction.EXPORTED),
            SyncItem(2, SyncAction.UPDATED),
            SyncItem(3, SyncAction.FAILED),
            SyncItem(null, SyncAction.EXPORTED),
        )
        assertEquals(listOf(1L, 2L), SyncHistory.revertableItems(SyncOperation.EXPORT, items))
        assertEquals(emptyList<Long>(), SyncHistory.revertableItems(SyncOperation.REMOVE, items))
    }

    @Test
    fun canRevert() {
        val exported = listOf(SyncItem(1, SyncAction.EXPORTED))
        assertTrue(SyncHistory.canRevert(SyncOperation.EXPORT, exported, revertedBy = null))
        assertFalse(SyncHistory.canRevert(SyncOperation.EXPORT, exported, revertedBy = 5))
        assertFalse(SyncHistory.canRevert(SyncOperation.EXPORT, listOf(SyncItem(1, SyncAction.FAILED)), null))
        assertFalse(SyncHistory.canRevert(SyncOperation.UNDO_IMPORT, listOf(SyncItem(1, SyncAction.DELETED)), null))
        assertTrue(SyncHistory.canRevert(SyncOperation.IMPORT, listOf(SyncItem(1, SyncAction.IMPORTED)), null))
    }

    @Test
    fun revertOperations() {
        assertEquals(SyncOperation.REMOVE, SyncHistory.revertOperation(SyncOperation.EXPORT))
        assertEquals(SyncOperation.EXPORT, SyncHistory.revertOperation(SyncOperation.REMOVE))
        assertEquals(SyncOperation.UNDO_IMPORT, SyncHistory.revertOperation(SyncOperation.IMPORT))
        assertNull(SyncHistory.revertOperation(SyncOperation.UNDO_IMPORT))
    }
}
