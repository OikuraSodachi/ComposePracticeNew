package com.todokanai.composepracticenew.ui.model

import androidx.compose.runtime.Immutable

@Immutable
data class DirectoryItem(
    val name: String,
    val path: String
)
