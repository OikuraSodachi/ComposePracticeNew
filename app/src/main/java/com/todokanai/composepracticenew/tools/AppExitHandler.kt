package com.todokanai.composepracticenew.tools

import com.todokanai.composepracticenew.di.ApplicationScope
import com.todokanai.composepracticenew.usecase.RemoteDisconnectUseCase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

interface AppExitHandler {
    val exitRequest: StateFlow<Unit?>

    fun execute()

    fun onExitHandled()
}

@Singleton
class AppExitHandlerImpl @Inject constructor(
    private val disconnectUseCase: RemoteDisconnectUseCase,
    @ApplicationScope private val appScope: CoroutineScope
) : AppExitHandler {
    private val pendingExit = PendingRequest<Unit>()

    override val exitRequest: StateFlow<Unit?> = pendingExit.request

    override fun execute() {
        appScope.launch { disconnectUseCase.disconnect() }
        pendingExit.post(Unit)
    }

    override fun onExitHandled() = pendingExit.consume(Unit)
}
