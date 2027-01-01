package com.todokanai.composepracticenew.notification

import android.content.Context
import com.todokanai.composepracticenew.RecordingOperationNotices
import com.todokanai.composepracticenew.model.NotificationKind
import com.todokanai.composepracticenew.model.NotificationSettings
import com.todokanai.composepracticenew.model.StoredNotificationSettings
import com.todokanai.composepracticenew.repository.NotificationSettingsRepository
import com.todokanai.composepracticenew.usecase.NotificationSettingsUseCase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull

internal class InMemoryNotificationSettings(isLoaded: Boolean = true) : NotificationSettingsRepository {
    private val sound = mutableMapOf<NotificationKind.Alerting, Boolean>()
    private val lockScreen = mutableMapOf<NotificationKind, Boolean>()
    private val stored = MutableStateFlow<StoredNotificationSettings?>(if (isLoaded) StoredNotificationSettings.Loaded(NotificationSettings()) else null)

    override val settings: Flow<StoredNotificationSettings> = stored.filterNotNull()

    override fun saveSound(kind: NotificationKind.Alerting, enabled: Boolean) {
        sound[kind] = enabled
        load()
    }

    override fun saveLockScreen(kind: NotificationKind, shown: Boolean) {
        lockScreen[kind] = shown
        load()
    }

    fun load() {
        stored.value = StoredNotificationSettings.Loaded(NotificationSettings(sound.toMap(), lockScreen.toMap()))
    }

    fun failToRead() {
        stored.value = StoredNotificationSettings.Unreadable
    }
}

internal fun factoryOf(
    context: Context,
    repo: NotificationSettingsRepository,
    scope: CoroutineScope = CoroutineScope(Dispatchers.Unconfined)
) = AppNotificationFactory(context, NotificationSettingsUseCase(repo, RecordingOperationNotices()), scope)

internal fun operationFactoryOf(context: Context, notifications: AppNotificationFactory) =
    OperationNotificationFactory(context, notifications, OperationNotificationIntents(context), ProgressNotificationTexts(context))
