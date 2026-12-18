package com.todokanai.composepracticenew.viewmodel

import com.todokanai.composepracticenew.ui.model.ChildCountInfo
import com.todokanai.composepracticenew.ui.model.FileHolderItem
import kotlinx.coroutines.flow.Flow

interface ChildCountSource {

    fun currentOf(directory: FileHolderItem): ChildCountInfo

    fun countOf(directory: FileHolderItem): Flow<ChildCountInfo>
}
