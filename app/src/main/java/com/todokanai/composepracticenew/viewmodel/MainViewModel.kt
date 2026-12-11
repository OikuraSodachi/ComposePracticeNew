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
        // 볼륨 목록은 권한 없이 얻을 수 있으므로 권한 허가를 기다리지 않는다 — 권한에 묶으면 허가하고 돌아와도 빈 목록이 남는다(#364)
        viewModelScope.launch(ioDispatcher) { loadStorageListUseCase.execute() }
    }

    fun exit() = exitHandler.execute()
}
