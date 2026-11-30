package com.madeso.guru.data

import com.madeso.guru.data.db.ActivityCategoryEntity
import com.madeso.guru.data.db.ActivityTypeDao
import com.madeso.guru.data.db.ActivityTypeEntity
import com.madeso.guru.data.db.HealthConnectTypeMapEntity
import com.madeso.guru.domain.ActivityCategory
import com.madeso.guru.domain.ActivityTypeCatalog
import com.madeso.guru.domain.ActivityTypeInfo
import com.madeso.guru.domain.ActivityTypes
import com.madeso.guru.domain.BuiltInActivityTypes
import com.madeso.guru.domain.EnergyFormula
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/** How many activities, start presets and plan events use a type. */
data class TypeUsage(val activities: Int, val presets: Int, val planEvents: Int) {
    val total: Int get() = activities + presets + planEvents
}

/**
 * The user's activity categories and types and the Health Connect import mapping. Seeds the built-ins on first
 * start, then keeps [ActivityTypes.catalog] (and [catalog]) in line with the database.
 */
class ActivityTypeRepository(private val dao: ActivityTypeDao, scope: CoroutineScope) {
    private val _catalog = MutableStateFlow<ActivityTypeCatalog?>(null)

    /** Null until the stored types are read. */
    val catalog: StateFlow<ActivityTypeCatalog?> = _catalog.asStateFlow()

    init {
        scope.launch {
            if (dao.typeCount() == 0) insertBuiltIns()
            combine(dao.observeCategories(), dao.observeTypes(), dao.observeImportMap()) { categories, types, map ->
                ActivityTypeCatalog(
                    categories = categories.map { it.toCategory() },
                    infos = types.map { it.toInfo() },
                    importOverrides = map.associate { it.exerciseType to it.activityType },
                )
            }.collect {
                ActivityTypes.catalog = it
                _catalog.value = it
            }
        }
    }

    /** Adds the built-in categories and types that are missing, after the existing ones; keeps edited ones. */
    suspend fun restoreDefaults() = insertBuiltIns()

    private suspend fun insertBuiltIns() {
        val categoryStart = (dao.categories().maxOfOrNull { it.position } ?: -1) + 1
        dao.insertCategories(
            BuiltInActivityTypes.categories.mapIndexed { index, it -> it.toEntity(categoryStart + index) },
        )
        val typeStart = (dao.types().maxOfOrNull { it.position } ?: -1) + 1
        dao.insertTypes(BuiltInActivityTypes.types.mapIndexed { index, it -> it.toEntity(typeStart + index) })
    }

    /** Saves [info]; a blank key adds a new type. Returns the key. */
    suspend fun saveType(info: ActivityTypeInfo): String {
        val types = dao.types()
        val existing = types.firstOrNull { it.key == info.key }
        val key = info.key.ifBlank { newKey("CUSTOM", types.map { it.key }) }
        val position = when {
            existing != null && existing.categoryKey == info.categoryKey -> existing.position
            else -> (types.maxOfOrNull { it.position } ?: -1) + 1
        }
        dao.upsertType(info.copy(key = key).toEntity(position))
        return key
    }

    /** Saves [category]; a blank key adds a new one. Returns the key. */
    suspend fun saveCategory(category: ActivityCategory): String {
        val categories = dao.categories()
        val existing = categories.firstOrNull { it.key == category.key }
        val key = category.key.ifBlank { newKey("CATEGORY", categories.map { it.key }) }
        val position = existing?.position ?: ((categories.maxOfOrNull { it.position } ?: -1) + 1)
        dao.upsertCategory(category.copy(key = key).toEntity(position))
        return key
    }

    suspend fun usage(key: String): TypeUsage =
        TypeUsage(dao.activityCount(key), dao.presetCount(key), dao.planEventCount(key))

    /** Deletes type [key]; activities, presets and plan events using it become [replacement]. */
    suspend fun deleteType(key: String, replacement: String) {
        require(key != replacement)
        dao.deleteType(key, replacement)
    }

    /** Deletes category [key]; its types move to [replacement]. */
    suspend fun deleteCategory(key: String, replacement: String) {
        require(key != replacement)
        dao.deleteCategory(key, replacement)
    }

    /** Moves type [key] [delta] places within its category. */
    suspend fun moveType(key: String, delta: Int) {
        val types = dao.types()
        val type = types.firstOrNull { it.key == key } ?: return
        val inCategory = types.filter { it.categoryKey == type.categoryKey }
        dao.upsertTypes(reorder(inCategory, type, delta).mapIndexed { index, it -> it.copy(position = index) })
    }

    /** Moves category [key] [delta] places. */
    suspend fun moveCategory(key: String, delta: Int) {
        val categories = dao.categories()
        val category = categories.firstOrNull { it.key == key } ?: return
        dao.upsertCategories(reorder(categories, category, delta).mapIndexed { index, it -> it.copy(position = index) })
    }

    /** Imports Health Connect [exerciseType] as type [typeKey], or as the default type when null. */
    suspend fun setImportMapping(exerciseType: Int, typeKey: String?) {
        if (typeKey == null) {
            dao.clearImportMapping(exerciseType)
        } else {
            dao.setImportMapping(HealthConnectTypeMapEntity(exerciseType, typeKey))
        }
    }

    /** Exports type [key] as Health Connect [exerciseType]. */
    suspend fun setExportType(key: String, exerciseType: Int) {
        val type = dao.types().firstOrNull { it.key == key } ?: return
        dao.upsertType(type.copy(exerciseType = exerciseType))
    }

    private companion object {
        fun <T> reorder(items: List<T>, item: T, delta: Int): List<T> {
            val from = items.indexOf(item)
            val to = (from + delta).coerceIn(0, items.lastIndex)
            return items.toMutableList().apply { add(to, removeAt(from)) }
        }

        fun newKey(prefix: String, taken: List<String>): String {
            var stamp = System.currentTimeMillis()
            while ("${prefix}_$stamp" in taken) stamp++
            return "${prefix}_$stamp"
        }

        fun ActivityCategoryEntity.toCategory() = ActivityCategory(key, label, icon)

        fun ActivityCategory.toEntity(position: Int) = ActivityCategoryEntity(key, label, icon, position)

        fun ActivityTypeEntity.toInfo() = ActivityTypeInfo(
            key = key,
            label = label,
            categoryKey = categoryKey,
            icon = icon,
            met = met,
            showsSpeed = showsSpeed,
            countsSteps = countsSteps,
            formula = EnergyFormula.entries.firstOrNull { it.name == formula } ?: EnergyFormula.MET,
            exerciseType = exerciseType,
        )

        fun ActivityTypeInfo.toEntity(position: Int) = ActivityTypeEntity(
            key = key,
            label = label,
            categoryKey = categoryKey,
            icon = icon,
            met = met,
            showsSpeed = showsSpeed,
            countsSteps = countsSteps,
            formula = formula.name,
            exerciseType = exerciseType,
            position = position,
        )
    }
}