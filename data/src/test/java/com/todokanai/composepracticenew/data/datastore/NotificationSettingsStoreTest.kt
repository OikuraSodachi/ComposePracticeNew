package com.todokanai.composepracticenew.data.datastore

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import com.todokanai.composepracticenew.model.NotificationKind
import com.todokanai.composepracticenew.model.NotificationSettings
import com.todokanai.composepracticenew.model.StoredNotificationSettings
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class NotificationSettingsStoreTest {

    @get:Rule
    val storeScopes = StoreScopeRule()

    private val dataStore = FakePreferencesDataStore(emptyPreferences())

    @Test
    fun `저장한 값이 없으면 종류별 기본값을 쓴다`() = runTest {
        val settings = storeOf().loadedSettings()

        assertEquals(NotificationSettings(), settings)
        assertTrue(settings.hasSound(NotificationKind.Alerting.FINISHED))
        assertTrue(settings.hasSound(NotificationKind.Alerting.NEEDS_ANSWER))
        assertFalse(settings.hasSound(NotificationKind.Alerting.CONNECTION_LOST))
        NotificationKind.all.forEach { assertTrue(settings.isShownOnLockScreen(it)) }
    }

    @Test
    fun `한 종류의 소리를 바꿔도 다른 종류와 잠금화면 표시는 그대로다`() = runTest {
        val store = storeOf()

        store.saveSound(NotificationKind.Alerting.FINISHED, false)
        runCurrent()

        val settings = store.loadedSettings()
        assertFalse(settings.hasSound(NotificationKind.Alerting.FINISHED))
        assertTrue(settings.hasSound(NotificationKind.Alerting.NEEDS_ANSWER))
        NotificationKind.all.forEach { assertTrue(settings.isShownOnLockScreen(it)) }
    }

    @Test
    fun `각 종류의 잠금화면 표시는 그 종류만 바꾼다`() = runTest {
        NotificationKind.all.forEach { changed ->
            val store = storeOf(FakePreferencesDataStore(emptyPreferences()))

            store.saveLockScreen(changed, false)
            runCurrent()

            val settings = store.loadedSettings()
            assertEquals(listOf(changed), NotificationKind.all.filterNot(settings::isShownOnLockScreen))
        }
    }

    @Test
    fun `이전에 저장한 키로 소리와 잠금화면 표시를 읽는다`() = runTest {
        val soundKeys = mapOf(
            NotificationKind.Alerting.FINISHED to "notification_sound_finished",
            NotificationKind.Alerting.NEEDS_ANSWER to "notification_sound_needs_answer",
            NotificationKind.Alerting.CONNECTION_LOST to "notification_sound_connection_lost",
        )
        val lockScreenKeys = mapOf(
            NotificationKind.Alerting.FINISHED to "notification_lock_screen_finished",
            NotificationKind.Alerting.NEEDS_ANSWER to "notification_lock_screen_needs_answer",
            NotificationKind.Alerting.CONNECTION_LOST to "notification_lock_screen_connection_lost",
            NotificationKind.Quiet.PROGRESS to "notification_lock_screen_progress",
            NotificationKind.Quiet.CONNECTION to "notification_lock_screen_connection",
        )
        dataStore.edit { stored ->
            soundKeys.forEach { (kind, key) -> stored[booleanPreferencesKey(key)] = !kind.soundByDefault }
            lockScreenKeys.values.forEach { stored[booleanPreferencesKey(it)] = false }
        }

        val expected = NotificationSettings(
            chosenSound = NotificationKind.Alerting.entries.associateWith { !it.soundByDefault },
            chosenLockScreen = NotificationKind.all.associateWith { false },
        )
        assertEquals(expected, storeOf().loadedSettings())
    }

    @Test
    fun `저장한 값은 저장소를 새로 만들어도 남는다`() = runTest {
        storeOf().saveSound(NotificationKind.Alerting.CONNECTION_LOST, true)
        runCurrent()

        assertTrue(storeOf().loadedSettings().hasSound(NotificationKind.Alerting.CONNECTION_LOST))
    }

    @Test
    fun `설정을 읽지 못하는 동안은 읽지 못했다고 알리고, 다시 읽으면 저장한 값을 쓴다`() = runTest {
        storeOf().saveLockScreen(NotificationKind.Quiet.PROGRESS, false)
        runCurrent()
        val store = storeOf(FakePreferencesDataStore(dataStore.state.value, failingReads = 1))

        runCurrent()
        assertEquals(StoredNotificationSettings.Unreadable, store.settings.first())

        advanceTimeBy(1_000 + 1)
        runCurrent()
        val recovered = store.loadedSettings()
        assertTrue(recovered.hasSound(NotificationKind.Alerting.FINISHED))
        assertEquals(listOf(NotificationKind.Quiet.PROGRESS), NotificationKind.all.filterNot(recovered::isShownOnLockScreen))
    }

    private suspend fun NotificationSettingsStore.loadedSettings(): NotificationSettings =
        (settings.first() as StoredNotificationSettings.Loaded).settings

    private fun TestScope.storeOf(fake: FakePreferencesDataStore = dataStore): NotificationSettingsStore {
        val failures = PreferenceFailureNotices { _, _ -> }
        return NotificationSettingsStore(PreferencesStore(fake, storeScopes.scopeFor(this), failures, CorruptionReset(failures)))
    }
}
