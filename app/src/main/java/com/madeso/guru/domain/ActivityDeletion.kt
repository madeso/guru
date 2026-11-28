package com.madeso.guru.domain

/** How an activity is connected to Health Connect, as far as deleting it is concerned. */
sealed interface HealthLink {
    /** Never shared or imported. */
    data object None : HealthLink

    /** Exported by Guru; [hasCopy] is false when no export ever succeeded, so nothing is in Health Connect. */
    data class Exported(val hasCopy: Boolean) : HealthLink

    /** Imported from another app's workout in Health Connect. */
    data class Imported(val sourceApp: String) : HealthLink
}

/** What the user chose to delete. [unlink] only forgets the connection; the other two include it. */
data class DeleteChoice(
    val fromGuru: Boolean = false,
    val fromHealthConnect: Boolean = false,
    val unlink: Boolean = false,
)

/** One line of the "what happens" summary; [important] lines are highlighted. */
data class DeleteOutcome(val label: String, val text: String, val important: Boolean = false)

/** Rules and explanations for the delete activity dialog. */
object ActivityDeletion {
    fun canDeleteFromHealthConnect(link: HealthLink): Boolean = link is HealthLink.Exported && link.hasCopy

    /** Why "delete from Health Connect" is unavailable, or null when it is available. */
    fun healthConnectUnavailableReason(link: HealthLink): String? = when (link) {
        HealthLink.None -> "Not shared with Health Connect."
        is HealthLink.Exported -> if (link.hasCopy) null else "The export failed, so nothing is in Health Connect."
        is HealthLink.Imported -> "Recorded by ${link.sourceApp}. Only that app can delete it from Health Connect."
    }

    /** Forgetting the link is a choice of its own only when the others, which include it, aren't chosen. */
    fun canUnlink(link: HealthLink, choice: DeleteChoice): Boolean =
        link != HealthLink.None && !choice.fromGuru && !choice.fromHealthConnect

    /** The choice with unavailable options dropped and implied ones added. */
    fun effective(link: HealthLink, choice: DeleteChoice): DeleteChoice {
        val fromHealthConnect = choice.fromHealthConnect && canDeleteFromHealthConnect(link)
        return DeleteChoice(
            fromGuru = choice.fromGuru,
            fromHealthConnect = fromHealthConnect,
            unlink = link != HealthLink.None && (choice.unlink || choice.fromGuru || fromHealthConnect),
        )
    }

    fun isEmpty(link: HealthLink, choice: DeleteChoice): Boolean =
        effective(link, choice).let { !it.fromGuru && !it.fromHealthConnect && !it.unlink }

    /** What happens to the activity in Guru and Health Connect, and on the next export and import. */
    fun outcomes(link: HealthLink, choice: DeleteChoice): List<DeleteOutcome> {
        val c = effective(link, choice)
        val inHealthConnect = when (link) {
            HealthLink.None -> "Nothing (it isn't there)"
            is HealthLink.Exported -> when {
                !link.hasCopy -> "Nothing (it isn't there)"
                c.fromHealthConnect -> "Guru's copy is deleted"
                else -> "Guru's copy is kept"
            }
            is HealthLink.Imported -> "The original from ${link.sourceApp} is kept"
        }
        val nextExport = when {
            c.fromGuru -> "Nothing, the activity is no longer in Guru"
            link is HealthLink.Imported && c.unlink ->
                "The activity is added to Health Connect as a Guru copy, next to the original from ${link.sourceApp}"
            link is HealthLink.Imported -> "Nothing, imported activities are not exported"
            link is HealthLink.Exported && link.hasCopy && c.fromHealthConnect -> "The activity is added to Health Connect again"
            link is HealthLink.Exported && link.hasCopy && c.unlink ->
                "The copy in Health Connect is linked again and updated, not duplicated"
            link is HealthLink.Exported && link.hasCopy -> "Nothing, it is already in Health Connect"
            else -> "The activity is added to Health Connect"
        }
        val nextImport = when {
            link is HealthLink.Imported && c.fromGuru -> "The activity is imported again from ${link.sourceApp}"
            link is HealthLink.Exported && link.hasCopy && c.fromGuru && !c.fromHealthConnect ->
                "The activity is imported back from Guru's copy in Health Connect"
            else -> "Nothing"
        }
        return listOf(
            DeleteOutcome("In Guru", if (c.fromGuru) "Deleted with its track, heart rate and gear links" else "Kept"),
            DeleteOutcome("In Health Connect", inHealthConnect),
            DeleteOutcome("Link", if (link == HealthLink.None) "None" else if (c.unlink) "Forgotten" else "Kept"),
            DeleteOutcome("Next export", nextExport, important = nextExport.startsWith("The activity is added")),
            DeleteOutcome("Next import", nextImport, important = nextImport != "Nothing"),
        )
    }
}
