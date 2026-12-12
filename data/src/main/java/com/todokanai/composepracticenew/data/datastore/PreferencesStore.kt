package com.todokanai.composepracticenew.data.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import com.todokanai.composepracticenew.di.ApplicationScope
import com.todokanai.composepracticenew.model.PreferenceFailure
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Preferences DataStore 접근의 실행 위치·재시도·실패 정책을 한 곳에서 정의하는 래퍼.
 * 파일 손상은 [corruptionReset]의 핸들러가 빈 설정으로 바꾸며, 교체가 쓰였음은 이 클래스의 읽기·편집 성공으로 확인해 알린다. 이 클래스는 I/O 실패를 처리한다 —
 * [data]의 읽기 실패는 기본값으로 대신하며 다시 읽고, 저장 실패는 이전 값을 남긴다. 어느 쪽이든 결과를 받는 호출부가 없으므로 [failures]로 알려, 실패가 기본값이나 "바뀌지 않음"으로만 보이지 않게 한다.
 * @param appScope 설정을 읽는 공유 수집과 저장 코루틴을 실행할 애플리케이션 수명 CoroutineScope
 * @param failures 읽기·저장 실패를 화면에 알리기 위해 넣는 알림 목록
 * @param corruptionReset 손상 파일 교체를 읽기·편집 성공 뒤에 알리는 곳
 */
@Singleton
class PreferencesStore @Inject constructor(
    private val dataStore: DataStore<Preferences>,
    @ApplicationScope private val appScope: CoroutineScope,
    private val failures: PreferenceFailureNotices,
    private val corruptionReset: CorruptionReset
) {
    companion object {
        private const val INITIAL_RETRY_DELAY_MS = 1_000L
        private const val MAX_RETRY_DELAY_MS = 30_000L
        private const val MAX_BACKOFF_SHIFT = 5
    }

    /**
     * 읽기 실패 뒤 재시도를 기다리는 [data]의 공유 수집은 이 값이 늘면 타이머를 기다리지 않고 다시 읽는다 — 성공했다면 DataStore가 이미 회복해 있어, 타이머가 끝날 때까지 이전 값을 보여 줄 이유가 없다. [data]보다 먼저 선언한다 — 공유 수집이 생성자에서 시작해 이 값을 읽는다.
     */
    private val accessSuccesses = MutableStateFlow(0L)

    /** DataStore의 읽기 실패는 소비자마다가 아니라 저장소 하나의 상태(캐시)이므로, 실패 처리도 이 수집 하나에서 한다. */
    val data: Flow<Preferences> = flow {
        /** retryWhen의 attempt는 수집 전체에서 세어 회복해도 0으로 돌아가지 않으므로 따로 센다. */
        var failuresSinceSuccess = 0L
        /** 기다림에서 깰 때마다 갱신해 같은 성공으로 거듭 깨지 않는다. */
        var seenSuccesses = accessSuccesses.value
        emitAll(
            dataStore.data
                .onEach {
                    failuresSinceSuccess = 0L
                    seenSuccesses = accessSuccesses.value
                    failures.readRecovered()
                    corruptionReset.onDataStoreAccessSucceeded()
                }
                .retryWhen { cause, _ ->
                    if (cause !is IOException) return@retryWhen false
                    if (failuresSinceSuccess == 0L) {
                        emit(emptyPreferences())
                        failures.report(PreferenceFailure.READ)
                    }
                    awaitRetry(retryDelayMillis(failuresSinceSuccess++), seenSuccesses)
                    seenSuccesses = accessSuccesses.value
                    true
                }
        )
    }.shareIn(appScope, SharingStarted.Eagerly, replay = 1)

    /** [launchEdit]가 일시 중단·실패 없이 호출 스레드에서 넣도록 용량을 두지 않는다. 소비자가 끝나면 그 원인으로 닫아(#211), 받기만 하고 반영되지 않는 저장이 남지 않게 한다. */
    private val pendingEdits = Channel<(MutablePreferences) -> Unit>(Channel.UNLIMITED)

    init {
        // 소비자는 하나뿐이고 앞선 edit이 끝나야 다음을 꺼내므로, 반영 순서가 대기열에 넣은 순서(= launchEdit 호출 순서)와 같다
        appScope.launch {
            try {
                for (transform in pendingEdits) applyEdit(transform)
            } catch (e: Throwable) {
                pendingEdits.close(e)
                throw e
            }
        }
    }

    /** 반영이 비동기이므로, 조건에 따라 값을 바꾸는 편집은 [transform] 안에서 현재 값을 확인한다 — 그래야 직전 편집이 반영된 값을 기준으로 판단한다. */
    fun launchEdit(transform: (MutablePreferences) -> Unit) {
        pendingEdits.trySend(transform).getOrThrow()
    }

    /** IOException이면 실패를 알리고 돌아와, 소비자 코루틴이 다음 편집을 계속 처리하게 한다. */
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

    private suspend fun awaitRetry(delayMillis: Long, seen: Long) {
        withTimeoutOrNull(delayMillis) { accessSuccesses.first { it != seen } }
    }

    private fun retryDelayMillis(attempt: Long): Long =
        minOf(INITIAL_RETRY_DELAY_MS shl attempt.coerceAtMost(MAX_BACKOFF_SHIFT.toLong()).toInt(), MAX_RETRY_DELAY_MS)
}
