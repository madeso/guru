package com.madeso.guru.ui.transfer

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.madeso.guru.GuruApplication
import com.madeso.guru.data.settings.AppSettings
import com.madeso.guru.domain.ActivityImportPlan
import com.madeso.guru.domain.ActivityPackage
import com.madeso.guru.domain.ActivityTransfer
import com.madeso.guru.domain.DecodedActivity
import com.madeso.guru.domain.TransferPart
import com.madeso.guru.ui.common.guruViewModelFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface ImportState {
    /** Nothing chosen yet. */
    data object Empty : ImportState
    data object Reading : ImportState
    data class Failed(val message: String) : ImportState
    data class Preview(
        val pkg: ActivityPackage,
        val warnings: List<String>,
        val plan: ActivityImportPlan,
        val excluded: Set<TransferPart> = emptySet(),
    ) : ImportState {
        val included: Set<TransferPart> get() = pkg.availableParts - excluded
    }
}

/**
 * Reads a Guru activity file or copied text, shows what importing it would do ([ImportState.Preview]) and
 * then stores it. The text itself is only kept in memory, since it can be too large for saved state.
 */
class ActivityImportViewModel(app: GuruApplication) : ViewModel() {
    private val container = app.container
    private val resolver = app.contentResolver

    private val _state = MutableStateFlow<ImportState>(ImportState.Empty)
    val state: StateFlow<ImportState> = _state.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    val settings: StateFlow<AppSettings> = container.settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    fun openFile(uri: Uri) {
        _state.value = ImportState.Reading
        viewModelScope.launch {
            val text = try {
                withContext(Dispatchers.IO) {
                    resolver.openInputStream(uri)?.use { stream ->
                        val bytes = stream.readNBytes(MAX_FILE_BYTES + 1)
                        if (bytes.size > MAX_FILE_BYTES) null else String(bytes, Charsets.UTF_8)
                    }
                }
            } catch (e: Exception) {
                container.errorLog.record("Activity import", e, "Reading $uri")
                _state.value = ImportState.Failed("Couldn't read the file: ${e.message}")
                return@launch
            }
            if (text == null) {
                _state.value = ImportState.Failed("The file is too large or couldn't be opened")
            } else {
                read(text)
            }
        }
    }

    fun paste(text: String?) {
        if (text.isNullOrBlank()) {
            _state.value = ImportState.Failed("The clipboard has no text")
            return
        }
        _state.value = ImportState.Reading
        viewModelScope.launch { read(text) }
    }

    private suspend fun read(text: String) {
        when (val decoded = withContext(Dispatchers.Default) { ActivityTransfer.decode(text) }) {
            is DecodedActivity.Failure -> _state.value = ImportState.Failed(decoded.message)
            is DecodedActivity.Success -> _state.value = try {
                ImportState.Preview(decoded.pkg, decoded.warnings, container.activityTransfer.plan(decoded.pkg))
            } catch (e: Exception) {
                container.errorLog.record("Activity import", e)
                ImportState.Failed("Couldn't prepare the import: ${e.message}")
            }
        }
    }

    fun setIncluded(part: TransferPart, included: Boolean) = _state.update { state ->
        if (state is ImportState.Preview) state.copy(excluded = if (included) state.excluded - part else state.excluded + part) else state
    }

    fun clear() {
        _state.value = ImportState.Empty
    }

    /** Stores the previewed activity with the chosen parts; returns its id, or null on failure (with a toast message). */
    suspend fun import(): Result<Long> {
        val preview = _state.value as? ImportState.Preview ?: return Result.failure(IllegalStateException("Nothing to import"))
        _busy.value = true
        return try {
            Result.success(container.activityTransfer.import(preview.pkg.only(preview.included), preview.plan))
        } catch (e: Exception) {
            container.errorLog.record("Activity import", e)
            Result.failure(e)
        } finally {
            _busy.value = false
        }
    }

    companion object {
        /** Generous: a day-long track with points every second is about 25 MB. */
        const val MAX_FILE_BYTES = 64 * 1024 * 1024
        val Factory = guruViewModelFactory { app, _ -> ActivityImportViewModel(app) }
    }
}
