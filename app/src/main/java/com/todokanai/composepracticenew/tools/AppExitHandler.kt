package com.todokanai.composepracticenew.tools

import com.todokanai.composepracticenew.di.ApplicationScope
import com.todokanai.composepracticenew.usecase.RemoteDisconnectUseCase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AppExitHandler @Inject constructor(
    private val disconnectUseCase: RemoteDisconnectUseCase,
    @ApplicationScope private val appScope: CoroutineScope
) {
    private val pendingExit = PendingRequest<Unit>()

    val exitRequest: StateFlow<Unit?> = pendingExit.request

    fun execute() {
        appScope.launch { disconnectUseCase.disconnect() }
        pendingExit.post(Unit)
    }

    fun onExitHandled() = pendingExit.consume(Unit)
}
