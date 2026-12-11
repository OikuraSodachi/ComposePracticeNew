package com.todokanai.composepracticenew.ui.model

import androidx.compose.runtime.Immutable

@Immutable
data class ShownProgress(
    val instanceId: Int,
    val progress: ProgressStateModel
)
