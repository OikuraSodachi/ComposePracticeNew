package com.todokanai.composepracticenew.data.datastore

import androidx.datastore.preferences.core.stringPreferencesKey
import com.todokanai.composepracticenew.model.SortMode
import com.todokanai.composepracticenew.repository.SortPreferenceRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DataStoreRepository @Inject constructor(
    private val store: PreferencesStore
) : SortPreferenceRepository {
    companion object {
        val DATASTORE_SORT_BY = stringPreferencesKey("datastore_sort_by")
    }

    override fun saveSortBy(value: SortMode) = store.launchEdit {
        it[DATASTORE_SORT_BY] = value.storedId
    }

    override val sortBy: Flow<SortMode> = store.data.map {
        sortModeOf(it[DATASTORE_SORT_BY])
    }.distinctUntilChanged()
}

internal val SortMode.storedId: String
    get() = when (this) {
        SortMode.BY_DEFAULT -> "BY_DEFAULT"
        SortMode.BY_NAME_ASCENDING -> "BY_NAME_ASCENDING"
        SortMode.BY_NAME_DESCENDING -> "BY_NAME_DESCENDING"
        SortMode.BY_SIZE_ASCENDING -> "BY_SIZE_ASCENDING"
        SortMode.BY_SIZE_DESCENDING -> "BY_SIZE_DESCENDING"
        SortMode.BY_TYPE_ASCENDING -> "BY_TYPE_ASCENDING"
        SortMode.BY_TYPE_DESCENDING -> "BY_TYPE_DESCENDING"
        SortMode.BY_DATE_ASCENDING -> "BY_DATE_ASCENDING"
        SortMode.BY_DATE_DESCENDING -> "BY_DATE_DESCENDING"
    }

internal fun sortModeOf(storedId: String?): SortMode = SortMode.entries.firstOrNull { it.storedId == storedId } ?: SortMode.BY_DEFAULT
