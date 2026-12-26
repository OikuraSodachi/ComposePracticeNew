package com.todokanai.composepracticenew.notification

import android.content.Context
import androidx.core.app.NotificationCompat
import com.todokanai.composepracticenew.di.ApplicationScope
import com.todokanai.composepracticenew.model.NotificationKind
import com.todokanai.composepracticenew.model.NotificationSettings
import com.todokanai.composepracticenew.usecase.NotificationSettingsUseCase
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AppNotificationFactory @Inject constructor(
    @ApplicationContext private val context: Context,
    settingsUseCase: NotificationSettingsUseCase,
    @ApplicationScope appScope: CoroutineScope
) {
    /** 저장된 설정을 아직 읽지 못했으면 null이다. 그동안 만든 알림은 소리가 없고 잠금화면에 보이지 않는다. */
    val settings: StateFlow<NotificationSettings?> = settingsUseCase.settings.stateIn(appScope, SharingStarted.Eagerly, null)

    fun builder(kind: NotificationKind): NotificationCompat.Builder {
        val current = settings.value
        return NotificationCompat.Builder(context, channelIdOf(kind))
            .setSilent(!hasSound(current, kind))
            .setVisibility(visibilityOf(current, kind))
    }

    private fun hasSound(settings: NotificationSettings?, kind: NotificationKind): Boolean = when (kind) {
        is NotificationKind.Alerting -> settings?.hasSound(kind) ?: false
        is NotificationKind.Quiet -> false
    }

    private fun visibilityOf(settings: NotificationSettings?, kind: NotificationKind): Int =
        if (settings != null && settings.isShownOnLockScreen(kind)) NotificationCompat.VISIBILITY_PRIVATE else NotificationCompat.VISIBILITY_SECRET
}
