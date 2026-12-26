package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.model.NotificationKind
import com.todokanai.composepracticenew.model.NotificationSettings
import kotlinx.coroutines.flow.Flow

interface NotificationSettingsRepository {
    /** 저장된 설정을 읽지 못하면, 다시 읽을 때까지 [NotificationSettings.Unreadable]을 내보낸다. */
    val settings: Flow<NotificationSettings>

    fun saveSound(kind: NotificationKind.Alerting, enabled: Boolean)

    fun saveLockScreen(kind: NotificationKind, shown: Boolean)
}
