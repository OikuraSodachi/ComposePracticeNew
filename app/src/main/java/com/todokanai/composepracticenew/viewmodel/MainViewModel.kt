package com.todokanai.composepracticenew.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.todokanai.composepracticenew.di.IoDispatcher
import com.todokanai.composepracticenew.tools.AppExitHandler
import com.todokanai.composepracticenew.usecase.LoadStorageListUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class MainViewModel @Inject constructor(
    private val loadStorageListUseCase: LoadStorageListUseCase,
    private val exitHandler: AppExitHandler,
    @IoDispatcher ioDispatcher: CoroutineDispatcher
) : ViewModel() {

    val exitRequest: StateFlow<Unit?> = exitHandler.exitRequest

    fun onExitHandled() = exitHandler.onExitHandled()

    init {
        viewModelScope.launch(ioDispatcher) { loadStorageListUseCase.execute() }
    }

    fun exit() = exitHandler.execute()
}
