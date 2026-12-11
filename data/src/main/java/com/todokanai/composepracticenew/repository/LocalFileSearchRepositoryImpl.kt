package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.data.DataConverter
import com.todokanai.composepracticenew.datasource.LocalFileSearchDataSource
import com.todokanai.composepracticenew.model.SearchBatch
import com.todokanai.composepracticenew.model.SearchQuery
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class LocalFileSearchRepositoryImpl @Inject constructor(
    private val dataSource: LocalFileSearchDataSource,
    private val converter: DataConverter
) : FileSearchRepository {

    override fun search(roots: List<String>, query: SearchQuery): Flow<SearchBatch> =
        dataSource.search(roots, query).map { SearchBatch(converter.fileHolderItemsInOrder(it.found), it.unreadable) }
}
