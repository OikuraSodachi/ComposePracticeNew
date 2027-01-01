package com.todokanai.composepracticenew.data.datastore

import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import com.todokanai.composepracticenew.model.NotificationKind
import com.todokanai.composepracticenew.model.NotificationSettings
import com.todokanai.composepracticenew.model.StoredNotificationSettings
import com.todokanai.composepracticenew.repository.NotificationSettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class NotificationSettingsStore @Inject constructor(
    private val store: PreferencesStore
) : NotificationSettingsRepository {

    override val settings: Flow<StoredNotificationSettings> = store.dataOrNull
        .map { if (it == null) StoredNotificationSettings.Unreadable else StoredNotificationSettings.Loaded(it.toNotificationSettings()) }
        .distinctUntilChanged()

    override fun saveSound(kind: NotificationKind.Alerting, enabled: Boolean) = store.launchEdit { it[soundKeyOf(kind)] = enabled }

    override fun saveLockScreen(kind: NotificationKind, shown: Boolean) = store.launchEdit { it[lockScreenKeyOf(kind)] = shown }

    private fun Preferences.toNotificationSettings() = NotificationSettings(
        chosenSound = chosenValues(NotificationKind.Alerting.entries, ::soundKeyOf),
        chosenLockScreen = chosenValues(NotificationKind.all, ::lockScreenKeyOf),
    )

    private fun <K : NotificationKind> Preferences.chosenValues(kinds: List<K>, keyOf: (K) -> Preferences.Key<Boolean>): Map<K, Boolean> =
        kinds.mapNotNull { kind -> this[keyOf(kind)]?.let { kind to it } }.toMap()

    private fun soundKeyOf(kind: NotificationKind.Alerting) = booleanPreferencesKey("notification_sound_${kind.storedId}")

    private fun lockScreenKeyOf(kind: NotificationKind) = booleanPreferencesKey("notification_lock_screen_${kind.storedId}")
}

private val NotificationKind.storedId: String
    get() = when (this) {
        NotificationKind.Alerting.FINISHED -> "finished"
        NotificationKind.Alerting.NEEDS_ANSWER -> "needs_answer"
        NotificationKind.Alerting.CONNECTION_LOST -> "connection_lost"
        NotificationKind.Quiet.PROGRESS -> "progress"
        NotificationKind.Quiet.CONNECTION -> "connection"
    }
