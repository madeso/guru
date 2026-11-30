package com.madeso.guru.ui.plans

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.madeso.guru.GuruApplication
import com.madeso.guru.domain.DecodedPlan
import com.madeso.guru.domain.PlanPackage
import com.madeso.guru.domain.PlanTransfer
import com.madeso.guru.domain.SectionTypeMatch
import com.madeso.guru.ui.common.guruViewModelFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The plan to export and its text; [loading] until read, then a null [pkg] when the plan doesn't exist. */
data class PlanExportState(val pkg: PlanPackage? = null, val text: String? = null, val loading: Boolean = true)

class PlanExportViewModel(app: GuruApplication, handle: SavedStateHandle) : ViewModel() {
    private val container = app.container
    private val resolver = app.contentResolver
    private val planId: Long = handle.get<Long>(ARG_ID) ?: 0L

    private val _state = MutableStateFlow(PlanExportState())
    val state: StateFlow<PlanExportState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            _state.value = try {
                val pkg = container.planRepository.export(planId)
                PlanExportState(pkg, pkg?.let { withContext(Dispatchers.Default) { PlanTransfer.encode(it) } }, loading = false)
            } catch (e: Exception) {
                container.errorLog.record("Plan export", e, "Plan $planId")
                PlanExportState(loading = false)
            }
        }
    }

    fun fileName(): String = _state.value.pkg?.let(PlanTransfer::fileName) ?: "guru-plan.json"

    /** Writes the export to [uri]; returns an error message, or null when it worked. */
    suspend fun save(uri: Uri, text: String): String? = withContext(Dispatchers.IO) {
        try {
            val stream = resolver.openOutputStream(uri, "wt") ?: return@withContext "Couldn't open the file"
            stream.use { it.write(text.toByteArray(Charsets.UTF_8)) }
            null
        } catch (e: Exception) {
            container.errorLog.record("Plan export", e, "Saving plan $planId to a file")
            e.message ?: "Couldn't write the file"
        }
    }

    fun reportClipboardFailure(e: Exception) = container.errorLog.report("Plan export", e, "Copying plan $planId")

    companion object {
        const val ARG_ID = "id"
        val Factory = guruViewModelFactory { app, handle -> PlanExportViewModel(app, handle) }
    }
}

sealed interface PlanImportState {
    data object Empty : PlanImportState
    data object Reading : PlanImportState
    data class Failed(val message: String) : PlanImportState

    /** What importing does: the plan, its section types reused or added, and whether a plan of that name exists. */
    data class Preview(
        val pkg: PlanPackage,
        val warnings: List<String>,
        val types: List<SectionTypeMatch>,
        val sameName: Boolean,
        val name: String = pkg.name,
    ) : PlanImportState
}

/** Reads a Guru plan file or copied text, previews it, and adds it as a new plan. */
class PlanImportViewModel(app: GuruApplication) : ViewModel() {
    private val container = app.container
    private val resolver = app.contentResolver

    private val _state = MutableStateFlow<PlanImportState>(PlanImportState.Empty)
    val state: StateFlow<PlanImportState> = _state.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    fun openFile(uri: Uri) {
        _state.value = PlanImportState.Reading
        viewModelScope.launch {
            val text = try {
                withContext(Dispatchers.IO) {
                    resolver.openInputStream(uri)?.use { stream ->
                        val bytes = stream.readNBytes(MAX_FILE_BYTES + 1)
                        if (bytes.size > MAX_FILE_BYTES) null else String(bytes, Charsets.UTF_8)
                    }
                }
            } catch (e: Exception) {
                container.errorLog.record("Plan import", e, "Reading $uri")
                _state.value = PlanImportState.Failed("Couldn't read the file: ${e.message}")
                return@launch
            }
            if (text == null) _state.value = PlanImportState.Failed("The file is too large or couldn't be opened") else read(text)
        }
    }

    fun paste(text: String?) {
        if (text.isNullOrBlank()) {
            _state.value = PlanImportState.Failed("The clipboard has no text")
            return
        }
        _state.value = PlanImportState.Reading
        viewModelScope.launch { read(text) }
    }

    private suspend fun read(text: String) {
        when (val decoded = withContext(Dispatchers.Default) { PlanTransfer.decode(text) }) {
            is DecodedPlan.Failure -> _state.value = PlanImportState.Failed(decoded.message)
            is DecodedPlan.Success -> _state.value = try {
                val repository = container.planRepository
                val names = repository.observePlans().first().map { it.plan.name.trim().lowercase() }
                PlanImportState.Preview(
                    decoded.pkg,
                    decoded.warnings,
                    repository.matchTypes(decoded.pkg),
                    sameName = decoded.pkg.name.trim().lowercase() in names,
                )
            } catch (e: Exception) {
                container.errorLog.record("Plan import", e)
                PlanImportState.Failed("Couldn't prepare the import: ${e.message}")
            }
        }
    }

    fun setName(name: String) = _state.update { if (it is PlanImportState.Preview) it.copy(name = name) else it }

    fun clear() {
        _state.value = PlanImportState.Empty
    }

    suspend fun import(): Result<Long> {
        val preview = _state.value as? PlanImportState.Preview ?: return Result.failure(IllegalStateException("Nothing to import"))
        _busy.value = true
        return try {
            Result.success(container.planRepository.import(preview.pkg.copy(name = preview.name.trim().ifEmpty { preview.pkg.name })))
        } catch (e: Exception) {
            container.errorLog.record("Plan import", e)
            Result.failure(e)
        } finally {
            _busy.value = false
        }
    }

    companion object {
        const val MAX_FILE_BYTES = 4 * 1024 * 1024
        val Factory = guruViewModelFactory { app, _ -> PlanImportViewModel(app) }
    }
}
