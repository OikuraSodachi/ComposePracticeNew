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

/**
 * Activity 스코프에서 앱의 시작과 종료를 맡는 ViewModel.
 * 진행률 다이얼로그는 [ProgressDialogViewModel], 앱 알림은 [AppNoticeViewModel]이 맡는다(#448).
 * @param ioDispatcher 스토리지 목록 불러오기를 메인 스레드 밖에서 할 디스패처
 */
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

    /** 원격 연결 종료와 앱 종료를 요청한다. 연결 유지 서비스는 연결이 끊긴 상태를 보고 스스로 멈춘다. */
    fun exit() = exitHandler.execute()
}
