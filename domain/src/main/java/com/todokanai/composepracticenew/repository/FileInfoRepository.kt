package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.ItemAttributes
import com.todokanai.composepracticenew.model.SizeMeasurement

interface FileInfoRepository {

    suspend fun readAttributes(path: String): IoResult<ItemAttributes>

    suspend fun measureSize(paths: List<String>): IoResult<SizeMeasurement>

    suspend fun countChildren(path: String): IoResult<Int>
}
