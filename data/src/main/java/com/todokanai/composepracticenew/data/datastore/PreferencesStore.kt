package com.todokanai.composepracticenew.data.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import com.todokanai.composepracticenew.data.retry.retryOnFailure
import com.todokanai.composepracticenew.di.ApplicationScope
import com.todokanai.composepracticenew.model.PreferenceFailure
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PreferencesStore @Inject constructor(
    private val dataStore: DataStore<Preferences>,
    @ApplicationScope private val appScope: CoroutineScope,
    private val failures: PreferenceFailureNotices,
    private val corruptionReset: CorruptionReset
) {
    private val accessSuccesses = MutableStateFlow(0L)

    /** 읽기에 실패하면, 다시 읽을 때까지 null을 내보낸다. */
    val dataOrNull: Flow<Preferences?> = dataStore.data
        .onEach {
            failures.readRecovered()
            corruptionReset.onDataStoreAccessSucceeded()
        }
        .retryOnFailure<Preferences?>(accessSuccesses, isRecoverable = { it is IOException }) { _, isFirstSinceValue ->
            if (isFirstSinceValue) {
                emit(null)
                failures.report(PreferenceFailure.READ)
            }
        }
        .shareIn(appScope, SharingStarted.Eagerly, replay = 1)

    val data: Flow<Preferences> = dataOrNull.map { it ?: emptyPreferences() }

    private val pendingEdits = Channel<(MutablePreferences) -> Unit>(Channel.UNLIMITED)

    init {
        appScope.launch {
            try {
                for (transform in pendingEdits) applyEdit(transform)
            } catch (e: Throwable) {
                pendingEdits.close(e)
                throw e
            }
        }
    }

    fun launchEdit(transform: (MutablePreferences) -> Unit) {
        pendingEdits.trySend(transform).getOrThrow()
    }

    private suspend fun applyEdit(transform: (MutablePreferences) -> Unit) {
        try {
            dataStore.edit { transform(it) }
            onAccessSucceeded()
        } catch (_: IOException) {
            failures.report(PreferenceFailure.SAVE)
        }
    }

    private fun onAccessSucceeded() {
        accessSuccesses.update { it + 1 }
        corruptionReset.onDataStoreAccessSucceeded()
    }

}
