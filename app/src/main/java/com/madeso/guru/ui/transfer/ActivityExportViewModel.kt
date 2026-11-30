package com.madeso.guru.ui.transfer

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.madeso.guru.GuruApplication
import com.madeso.guru.domain.ActivityPackage
import com.madeso.guru.domain.ActivityTransfer
import com.madeso.guru.domain.TransferPart
import com.madeso.guru.domain.UnitSystem
import com.madeso.guru.ui.common.guruViewModelFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The loaded activity; [missing] when it doesn't exist or is still being tracked. */
data class ExportSource(val pkg: ActivityPackage? = null, val loading: Boolean = true) {
    val missing: Boolean get() = !loading && pkg == null
}

/** The text of the chosen parts, and its size. */
data class ExportOutput(val text: String, val sizeBytes: Int)

class ActivityExportViewModel(app: GuruApplication, private val handle: SavedStateHandle) : ViewModel() {
    private val container = app.container
    private val resolver = app.contentResolver
    private val activityId: Long = handle.get<Long>(ARG_ID) ?: 0L

    private val _source = MutableStateFlow(ExportSource())
    val source: StateFlow<ExportSource> = _source.asStateFlow()

    val units: StateFlow<UnitSystem> = container.settingsRepository.settings.map { it.units }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UnitSystem.METRIC)

    /** Parts the user left out; everything is included by default. */
    val excluded: StateFlow<Set<TransferPart>> = handle.getStateFlow(KEY_EXCLUDED, arrayListOf<String>())
        .map { names -> names.mapNotNull { n -> TransferPart.entries.firstOrNull { it.name == n } }.toSet() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    val output: StateFlow<ExportOutput?> = combine(_source, excluded) { source, excluded ->
        source.pkg?.let { pkg ->
            val text = ActivityTransfer.encode(pkg.only(TransferPart.entries.toSet() - excluded))
            ExportOutput(text, ActivityTransfer.sizeBytes(text))
        }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        viewModelScope.launch {
            val pkg = try {
                container.activityTransfer.load(activityId)
            } catch (e: Exception) {
                container.errorLog.record("Activity export", e, "Activity $activityId")
                null
            }
            _source.value = ExportSource(pkg, loading = false)
        }
    }

    fun setIncluded(part: TransferPart, included: Boolean) {
        val current = excluded.value
        handle[KEY_EXCLUDED] = ArrayList((if (included) current - part else current + part).map { it.name })
    }

    fun fileName(): String = _source.value.pkg?.let { ActivityTransfer.fileName(it) } ?: "guru-activity.json"

    /** Writes the export to [uri]; returns an error message, or null when it worked. */
    suspend fun save(uri: Uri, text: String): String? = withContext(Dispatchers.IO) {
        try {
            val stream = resolver.openOutputStream(uri, "wt") ?: return@withContext "Couldn't open the file"
            stream.use { it.write(text.toByteArray(Charsets.UTF_8)) }
            null
        } catch (e: Exception) {
            container.errorLog.record("Activity export", e, "Saving activity $activityId to a file")
            e.message ?: "Couldn't write the file"
        }
    }

    fun reportClipboardFailure(e: Exception) = container.errorLog.report("Activity export", e, "Copying activity $activityId")

    companion object {
        const val ARG_ID = "id"
        private const val KEY_EXCLUDED = "excluded"

        /** Android passes the clipboard through a binder transaction limited to about 1 MB. */
        const val CLIPBOARD_LIMIT_BYTES = 500_000

        val Factory = guruViewModelFactory { app, handle -> ActivityExportViewModel(app, handle) }
    }
}
