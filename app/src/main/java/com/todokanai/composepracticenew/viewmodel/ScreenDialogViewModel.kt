package com.todokanai.composepracticenew.viewmodel

import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class ScreenDialogViewModel @Inject constructor() : ViewModel() {

    private val states = mutableMapOf<Class<out ScreenDialogState>, ScreenDialogState>()

    fun <T : ScreenDialogState> stateOf(type: Class<T>, create: () -> T): T =
        checkNotNull(type.cast(states.getOrPut(type, create)))
}
