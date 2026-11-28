package com.madeso.guru.data

import com.madeso.guru.data.db.StartPresetDao
import com.madeso.guru.data.db.StartPresetEntity
import com.madeso.guru.domain.PlanEventRef
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** A start the user asked for elsewhere, waiting for the Track screen to fill it in. */
sealed interface PendingStart {
    data class Preset(val id: Long) : PendingStart

    /** A plan event offered as a start preset for today. */
    data class PlanEvent(val ref: PlanEventRef) : PendingStart
}

class StartPresetRepository(private val dao: StartPresetDao) {
    private val _pendingUse = MutableStateFlow<PendingStart?>(null)

    /** Preset or plan event the user chose to use, waiting for the Track screen to apply it. */
    val pendingUse: StateFlow<PendingStart?> = _pendingUse.asStateFlow()

    fun observeAll(): Flow<List<StartPresetEntity>> = dao.observeAll()

    suspend fun get(id: Long): StartPresetEntity? = dao.get(id)

    /** Inserts [preset] when its id is 0, otherwise updates it; returns the id. */
    suspend fun save(preset: StartPresetEntity): Long {
        val result = dao.upsert(preset)
        return if (preset.id == 0L) result else preset.id
    }

    suspend fun delete(id: Long) = dao.delete(id)

    suspend fun deleteAll() = dao.deleteAll()

    fun requestUse(id: Long) {
        _pendingUse.value = PendingStart.Preset(id)
    }

    fun requestPlanUse(ref: PlanEventRef) {
        _pendingUse.value = PendingStart.PlanEvent(ref)
    }

    fun clearUse(request: PendingStart) {
        _pendingUse.compareAndSet(request, null)
    }
}
