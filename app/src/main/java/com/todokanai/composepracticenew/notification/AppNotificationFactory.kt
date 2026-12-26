package com.todokanai.composepracticenew.notification

import android.content.Context
import androidx.core.app.NotificationCompat
import com.todokanai.composepracticenew.di.ApplicationScope
import com.todokanai.composepracticenew.model.NotificationKind
import com.todokanai.composepracticenew.model.NotificationSettings
import com.todokanai.composepracticenew.model.StoredNotificationSettings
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
    /** 첫 읽기가 끝나기 전이면 null이다. 그동안과 읽지 못하는 동안 만든 알림은 소리가 없고 잠금화면에 보이지 않는다. */
    val settings: StateFlow<StoredNotificationSettings?> = settingsUseCase.settings.stateIn(appScope, SharingStarted.Eagerly, null)

    fun builder(kind: NotificationKind): NotificationCompat.Builder {
        val current = loadedSettings()
        return NotificationCompat.Builder(context, channelIdOf(kind))
            .setSilent(!hasSound(current, kind))
            .setVisibility(visibilityOf(current, kind))
    }

    private fun loadedSettings(): NotificationSettings? = when (val stored = settings.value) {
        is StoredNotificationSettings.Loaded -> stored.settings
        StoredNotificationSettings.Unreadable, null -> null
    }

    private fun hasSound(settings: NotificationSettings?, kind: NotificationKind): Boolean = when (kind) {
        is NotificationKind.Alerting -> settings?.hasSound(kind) ?: false
        is NotificationKind.Quiet -> false
    }

    private fun visibilityOf(settings: NotificationSettings?, kind: NotificationKind): Int =
        if (settings != null && settings.isShownOnLockScreen(kind)) NotificationCompat.VISIBILITY_PRIVATE else NotificationCompat.VISIBILITY_SECRET
}
