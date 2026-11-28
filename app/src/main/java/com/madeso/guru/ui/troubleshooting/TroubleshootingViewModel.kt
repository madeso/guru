package com.madeso.guru.ui.troubleshooting

import android.content.ContentResolver
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.madeso.guru.data.ErrorLogRepository
import com.madeso.guru.domain.ErrorReport
import com.madeso.guru.ui.common.guruViewModelFactory
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class TroubleshootingViewModel(
    private val errorLog: ErrorLogRepository,
    private val contentResolver: ContentResolver,
) : ViewModel() {
    /** Newest first; null until the first database load completes. */
    val errors: StateFlow<List<ErrorReport>?> = errorLog.observeAll()
        .map<List<ErrorReport>, List<ErrorReport>?> { it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Exports error [id], or all errors when null; returns the number exported or null on failure. */
    suspend fun export(uri: Uri, id: Long?): Int? = errorLog.export(contentResolver, uri, id)

    fun delete(id: Long) {
        viewModelScope.launch { errorLog.delete(id) }
    }

    fun deleteAll() {
        viewModelScope.launch { errorLog.deleteAll() }
    }

    companion object {
        val Factory = guruViewModelFactory { app, _ ->
            TroubleshootingViewModel(app.container.errorLog, app.contentResolver)
        }
    }
}
