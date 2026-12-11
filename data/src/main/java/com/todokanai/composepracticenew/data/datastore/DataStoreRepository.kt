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
        it[DATASTORE_SORT_BY] = value.id
    }

    override val sortBy: Flow<SortMode> = store.data.map {
        SortMode.fromId(it[DATASTORE_SORT_BY])
    }.distinctUntilChanged() // 다른 키 저장 시에도 data가 재방출되므로, 정렬 모드가 같으면 하류(목록 재조회)로 전달하지 않음
}
