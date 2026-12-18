package com.todokanai.composepracticenew.ui.model

import androidx.compose.runtime.Immutable
import com.todokanai.composepracticenew.model.RenameOverwrite

@Immutable
data class PendingRename(
    val newName: String,
    val overwrite: RenameOverwrite
)
