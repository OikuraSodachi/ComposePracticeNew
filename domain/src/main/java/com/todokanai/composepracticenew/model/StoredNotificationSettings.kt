package com.todokanai.composepracticenew.model

sealed interface StoredNotificationSettings {
    data class Loaded(val settings: NotificationSettings) : StoredNotificationSettings

    data object Unreadable : StoredNotificationSettings
}
