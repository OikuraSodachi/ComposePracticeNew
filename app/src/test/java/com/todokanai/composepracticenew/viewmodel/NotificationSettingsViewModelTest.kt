package com.todokanai.composepracticenew.viewmodel

import com.todokanai.composepracticenew.RecordingOperationNotices
import com.todokanai.composepracticenew.model.NotificationKind
import com.todokanai.composepracticenew.notification.InMemoryNotificationSettings
import com.todokanai.composepracticenew.notification.SystemNotificationStatus
import com.todokanai.composepracticenew.ui.model.NotificationChoice
import com.todokanai.composepracticenew.ui.model.NotificationKindStatus
import com.todokanai.composepracticenew.ui.model.SystemDelivery
import com.todokanai.composepracticenew.usecase.NotificationSettingsUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class NotificationSettingsViewModelTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val system = FakeSystemStatus()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `설정을 읽기 전에는 값을 보이지 않는다`() = runTest(dispatcher) {
        assertNull(observedViewModel(InMemoryNotificationSettings(isLoaded = false)).uiState.value)
    }

    @Test
    fun `소리 항목은 소리를 낼 수 있는 종류에만 있다`() = runTest(dispatcher) {
        val state = checkNotNull(observedViewModel().uiState.value)

        assertEquals(NotificationKind.all, state.kinds.map { it.kind })
        assertEquals(NotificationKind.Alerting.entries, state.choices?.values?.mapNotNull { it.sound?.kind })
    }

    @Test
    fun `바꾼 값은 그 종류에만 보인다`() = runTest(dispatcher) {
        val viewModel = observedViewModel()

        viewModel.onSoundChange(NotificationKind.Alerting.FINISHED, false)
        viewModel.onLockScreenChange(NotificationKind.Quiet.PROGRESS, false)

        assertEquals(false, viewModel.choiceOf(NotificationKind.Alerting.FINISHED).sound?.isEnabled)
        assertEquals(true, viewModel.choiceOf(NotificationKind.Alerting.NEEDS_ANSWER).sound?.isEnabled)
        assertEquals(
            listOf<NotificationKind>(NotificationKind.Quiet.PROGRESS),
            NotificationKind.all.filterNot { viewModel.choiceOf(it).isShownOnLockScreen }
        )
    }

    @Test
    fun `설정을 읽지 못하면 고른 값 없이 읽지 못했다고 알리고, 다시 읽으면 값을 보인다`() = runTest(dispatcher) {
        val repo = InMemoryNotificationSettings()
        val viewModel = observedViewModel(repo)

        repo.failToRead()

        assertEquals(true, viewModel.uiState.value?.isUnreadable)
        assertNull(viewModel.uiState.value?.choices)

        repo.load()

        assertEquals(false, viewModel.uiState.value?.isUnreadable)
        assertEquals(true, viewModel.choiceOf(NotificationKind.Alerting.FINISHED).sound?.isEnabled)
    }

    @Test
    fun `시스템 설정이 바뀐 것은 다시 확인하면 보인다`() = runTest(dispatcher) {
        val viewModel = observedViewModel()
        system.appBlocked = true
        system.deliveries[NotificationKind.Alerting.FINISHED] = SystemDelivery.BLOCKED
        system.hiddenOnLockScreen += NotificationKind.Quiet.PROGRESS

        viewModel.refreshSystemStatus()

        assertEquals(true, viewModel.uiState.value?.isAppBlocked)
        assertEquals(SystemDelivery.BLOCKED, viewModel.statusOf(NotificationKind.Alerting.FINISHED).delivery)
        assertEquals(
            listOf<NotificationKind>(NotificationKind.Quiet.PROGRESS),
            viewModel.uiState.value?.kinds?.filter { it.isHiddenOnLockScreenBySystem }?.map { it.kind }
        )
    }

    private fun TestScope.observedViewModel(repo: InMemoryNotificationSettings = InMemoryNotificationSettings()): NotificationSettingsViewModel {
        val viewModel = NotificationSettingsViewModel(NotificationSettingsUseCase(repo, RecordingOperationNotices()), system)
        backgroundScope.launch { viewModel.uiState.collect {} }
        return viewModel
    }

    private fun NotificationSettingsViewModel.statusOf(kind: NotificationKind): NotificationKindStatus =
        checkNotNull(uiState.value).kinds.single { it.kind == kind }

    private fun NotificationSettingsViewModel.choiceOf(kind: NotificationKind): NotificationChoice =
        checkNotNull(uiState.value?.choices).getValue(kind)

    private class FakeSystemStatus : SystemNotificationStatus {
        var appBlocked = false
        val deliveries = mutableMapOf<NotificationKind, SystemDelivery>()
        val hiddenOnLockScreen = mutableSetOf<NotificationKind>()

        override fun isAppBlocked() = appBlocked

        override fun deliveryOf(kind: NotificationKind) = deliveries[kind] ?: SystemDelivery.ALLOWED

        override fun isHiddenOnLockScreen(kind: NotificationKind) = kind in hiddenOnLockScreen
    }
}
