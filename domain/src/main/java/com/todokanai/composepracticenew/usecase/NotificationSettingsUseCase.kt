package com.todokanai.composepracticenew.usecase

import com.todokanai.composepracticenew.model.NoticeMessage
import com.todokanai.composepracticenew.model.NotificationKind
import com.todokanai.composepracticenew.model.StoredNotificationSettings
import com.todokanai.composepracticenew.repository.NotificationSettingsRepository
import com.todokanai.composepracticenew.repository.OperationNoticeReporter
import kotlinx.coroutines.flow.Flow

class NotificationSettingsUseCase(
    private val repo: NotificationSettingsRepository,
    private val notices: OperationNoticeReporter
) {
    val settings: Flow<StoredNotificationSettings> = repo.settings

    fun saveSound(kind: NotificationKind.Alerting, enabled: Boolean) = repo.saveSound(kind, enabled)

    fun saveLockScreen(kind: NotificationKind, shown: Boolean) = repo.saveLockScreen(kind, shown)

    fun reportSystemSettingsUnavailable() {
        notices.report(NoticeMessage.NotificationSettingsUnavailable)
    }
}
