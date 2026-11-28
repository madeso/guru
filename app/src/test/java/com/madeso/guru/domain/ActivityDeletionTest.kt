package com.madeso.guru.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ActivityDeletionTest {
    private val exported = HealthLink.Exported(hasCopy = true)
    private val imported = HealthLink.Imported("Fit App")

    private fun outcome(link: HealthLink, choice: DeleteChoice, label: String) =
        ActivityDeletion.outcomes(link, choice).first { it.label == label }.text

    @Test
    fun healthConnectDeletionOnlyForGurusOwnCopy() {
        assertTrue(ActivityDeletion.canDeleteFromHealthConnect(exported))
        assertFalse(ActivityDeletion.canDeleteFromHealthConnect(HealthLink.Exported(hasCopy = false)))
        assertFalse(ActivityDeletion.canDeleteFromHealthConnect(imported))
        assertFalse(ActivityDeletion.canDeleteFromHealthConnect(HealthLink.None))
        assertEquals(
            "Recorded by Fit App. Only that app can delete it from Health Connect.",
            ActivityDeletion.healthConnectUnavailableReason(imported),
        )
    }

    @Test
    fun unlinkIsImpliedByTheOtherOptions() {
        assertTrue(ActivityDeletion.canUnlink(exported, DeleteChoice()))
        assertFalse(ActivityDeletion.canUnlink(exported, DeleteChoice(fromGuru = true)))
        assertFalse(ActivityDeletion.canUnlink(HealthLink.None, DeleteChoice()))
        assertTrue(ActivityDeletion.effective(exported, DeleteChoice(fromGuru = true)).unlink)
        assertFalse(ActivityDeletion.effective(HealthLink.None, DeleteChoice(fromGuru = true)).unlink)
    }

    @Test
    fun unavailableChoicesAreDropped() {
        val c = ActivityDeletion.effective(imported, DeleteChoice(fromHealthConnect = true))
        assertFalse(c.fromHealthConnect)
        assertTrue(ActivityDeletion.isEmpty(imported, DeleteChoice(fromHealthConnect = true)))
        assertTrue(ActivityDeletion.isEmpty(HealthLink.None, DeleteChoice(unlink = true)))
    }

    @Test
    fun deletingOnlyFromGuruBringsGurusCopyBackOnImport() {
        val choice = DeleteChoice(fromGuru = true)
        assertEquals("Guru's copy is kept", outcome(exported, choice, "In Health Connect"))
        assertEquals("Nothing, the activity is no longer in Guru", outcome(exported, choice, "Next export"))
        assertEquals("The activity is imported back from Guru's copy in Health Connect", outcome(exported, choice, "Next import"))
    }

    @Test
    fun deletingEverywhereLeavesNothingToSync() {
        val choice = DeleteChoice(fromGuru = true, fromHealthConnect = true)
        assertEquals("Guru's copy is deleted", outcome(exported, choice, "In Health Connect"))
        assertEquals("Nothing", outcome(exported, choice, "Next import"))
    }

    @Test
    fun deletingOnlyFromHealthConnectExportsAgain() {
        val choice = DeleteChoice(fromHealthConnect = true)
        assertEquals("Kept", outcome(exported, choice, "In Guru"))
        assertEquals("The activity is added to Health Connect again", outcome(exported, choice, "Next export"))
    }

    @Test
    fun unlinkingAnExportReconnectsWithoutDuplicates() {
        assertEquals(
            "The copy in Health Connect is linked again and updated, not duplicated",
            outcome(exported, DeleteChoice(unlink = true), "Next export"),
        )
    }

    @Test
    fun importedActivities() {
        assertEquals("The activity is imported again from Fit App", outcome(imported, DeleteChoice(fromGuru = true), "Next import"))
        assertEquals(
            "The activity is added to Health Connect as a Guru copy, next to the original from Fit App",
            outcome(imported, DeleteChoice(unlink = true), "Next export"),
        )
        assertEquals("The original from Fit App is kept", outcome(imported, DeleteChoice(fromGuru = true), "In Health Connect"))
    }

    @Test
    fun neverSharedActivity() {
        val choice = DeleteChoice(fromGuru = true)
        assertEquals("None", outcome(HealthLink.None, choice, "Link"))
        assertEquals("Nothing", outcome(HealthLink.None, choice, "Next import"))
    }
}
