package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.model.NotificationKind
import com.todokanai.composepracticenew.model.NotificationSettings
import kotlinx.coroutines.flow.Flow

interface NotificationSettingsRepository {
    val settings: Flow<NotificationSettings>

    fun saveSound(kind: NotificationKind.Alerting, enabled: Boolean)

    fun saveLockScreen(kind: NotificationKind, shown: Boolean)
}
