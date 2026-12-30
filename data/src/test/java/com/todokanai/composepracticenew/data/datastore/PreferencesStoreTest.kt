package com.todokanai.composepracticenew.data.datastore

import androidx.datastore.core.CorruptionException
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.preferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import com.todokanai.composepracticenew.model.PreferenceFailure
import com.todokanai.composepracticenew.usecase.PreferenceFailureUseCase
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class PreferencesStoreTest {

    private val key = stringPreferencesKey("k")
    private val stored = preferencesOf(key to "v")

    @get:Rule
    val storeScopes = StoreScopeRule()

    private val recorded = mutableListOf<Pair<PreferenceFailure, Throwable>>()

    private val failures = PreferenceFailureNotices { failure, cause -> recorded += failure to cause }

    private val corruptionReset = CorruptionReset(failures)

    @Test
    fun `읽기 IOException 시 기본값을 한 번 방출하고 재시도 후 실제 값을 방출한다`() = runTest {
        val store = storeOf(FakePreferencesDataStore(stored, failingReads = 2))
        val emitted = mutableListOf<Preferences>()
        val job = launch { store.data.take(2).toList(emitted) }

        runCurrent()
        assertEquals(listOf(emptyPreferences()), emitted)

        advanceTimeBy(1_000 + 2_000 + 1)
        runCurrent()
        assertEquals(listOf(emptyPreferences(), stored), emitted)
        job.join()
    }

    @Test
    fun `읽기 실패는 여러 곳이 수집해도 실패가 이어지는 동안 한 번만 알린다`() = runTest {
        val store = storeOf(FakePreferencesDataStore(stored, failingReads = 3))
        val reported = collectFailures()
        val first = launch { store.data.take(2).toList() }
        val second = launch { store.data.take(2).toList() }

        advanceUntilIdle()

        assertEquals(listOf(PreferenceFailure.READ), reported)
        first.join()
        second.join()
    }

    @Test
    fun `재시도를 기다리는 동안 편집이 성공하면 타이머를 기다리지 않고 다시 읽는다`() = runTest {
        val store = storeOf(FakePreferencesDataStore(stored, failingReads = 2))
        val emitted = mutableListOf<Preferences>()
        val job = launch { store.data.take(2).toList(emitted) }

        advanceTimeBy(1_000 + 500)
        runCurrent()
        store.launchEdit { it[key] = "w" }
        runCurrent()

        assertEquals(listOf(emptyPreferences(), preferencesOf(key to "w")), emitted)
        job.join()
    }

    @Test
    fun `같은 수집 안에서 회복한 뒤 다시 실패해도 기본값을 방출하고 다시 알리며, 대기는 처음부터 시작한다`() = runTest {
        val fake = FakePreferencesDataStore(stored, failingReads = 3)
        val store = storeOf(fake)
        val reported = collectFailures()
        val emitted = mutableListOf<Preferences>()
        val job = launch { store.data.take(4).toList(emitted) }

        advanceTimeBy(1_000 + 2_000 + 4_000 + 1)
        runCurrent()
        assertEquals(listOf(emptyPreferences(), stored), emitted)

        fake.failActiveCollections(nextReads = 0)
        runCurrent()
        assertEquals(listOf(emptyPreferences(), stored, emptyPreferences()), emitted)

        advanceTimeBy(1_000 + 1)
        runCurrent()
        assertEquals(listOf(emptyPreferences(), stored, emptyPreferences(), stored), emitted)
        assertEquals(listOf(PreferenceFailure.READ, PreferenceFailure.READ), reported)
        job.join()
    }

    @Test
    fun `알리기 전에 읽기가 회복하면 읽기 실패는 알리지 않는다`() = runTest {
        storeOf(FakePreferencesDataStore(stored, failingReads = 1))
        advanceTimeBy(1_000 + 1)
        runCurrent()

        val reported = collectFailures()
        runCurrent()

        assertEquals(emptyList<PreferenceFailure>(), reported)
    }

    @Test
    fun `읽기 실패가 이어지는 동안 수집을 시작하면 읽기 실패를 알린다`() = runTest {
        storeOf(FakePreferencesDataStore(stored, failingReads = 3))
        advanceTimeBy(500)
        runCurrent()

        val reported = collectFailures()
        runCurrent()

        assertEquals(listOf(PreferenceFailure.READ), reported)
    }

    @Test
    fun `수집하지 않는 동안 일어난 저장 실패는 수집을 시작하면 알린다`() = runTest {
        val store = storeOf(FakePreferencesDataStore(stored, failingWrites = 1))
        store.launchEdit { it[key] = "w" }
        advanceUntilIdle()

        val reported = collectFailures()
        runCurrent()

        assertEquals(listOf(PreferenceFailure.SAVE), reported)
    }

    @Test
    fun `재시도 성공 후에도 Flow가 유지되어 이후 저장을 반영한다`() = runTest {
        val fake = FakePreferencesDataStore(stored, failingReads = 1)
        val store = storeOf(fake)
        val emitted = mutableListOf<Preferences>()
        val job = launch { store.data.take(3).toList(emitted) }

        advanceTimeBy(1_001)
        runCurrent()
        store.launchEdit { it[key] = "w" }
        advanceUntilIdle()

        assertEquals(listOf(emptyPreferences(), stored, preferencesOf(key to "w")), emitted)
        job.join()
    }

    @Test
    fun `IOException이 아닌 읽기 예외는 공유 수집을 끝내고 스코프로 전파된다`() = runTest {
        storeOf(FakePreferencesDataStore(stored, failingReads = 1, readError = IllegalStateException("x")))
        runCurrent()
        assertTrue(storeScopes.takeUncaught().single() is IllegalStateException)
    }

    @Test
    fun `IOException이 아닌 편집 예외는 소비자를 끝내 스코프로 전파되고, 그 뒤의 편집은 그 예외로 실패한다`() = runTest {
        val store = storeOf(FakePreferencesDataStore(stored))

        store.launchEdit { throw IllegalStateException("x") }
        runCurrent()

        assertTrue(storeScopes.takeUncaught().single() is IllegalStateException)
        assertTrue(runCatching { store.launchEdit { it[key] = "w" } }.exceptionOrNull() is IllegalStateException)
    }

    @Test
    fun `소비자가 끝나기 전에 넣은 편집은 반영되지 않는다`() = runTest {
        val fake = FakePreferencesDataStore(stored)
        val store = storeOf(fake)

        store.launchEdit { throw IllegalStateException("x") }
        store.launchEdit { it[key] = "w" }
        runCurrent()

        assertTrue(storeScopes.takeUncaught().single() is IllegalStateException)
        assertEquals(stored, fake.state.value)
        assertEquals(1, fake.writeCount)
    }

    @Test
    fun `저장 IOException이면 기존 값이 유지되고 저장 실패를 알리며 원인을 기록한다`() = runTest {
        val error = IOException("write")
        val fake = FakePreferencesDataStore(stored, writeError = error)
        val store = storeOf(fake)
        val reported = collectFailures()

        store.launchEdit { it[key] = "w" }
        advanceUntilIdle()

        assertEquals(stored, fake.state.value)
        assertEquals(listOf(PreferenceFailure.SAVE), reported)
        assertEquals(listOf(PreferenceFailure.SAVE to error), recorded)
    }

    @Test
    fun `저장 성공 시 값이 반영되고 실패를 알리지 않는다`() = runTest {
        val fake = FakePreferencesDataStore(stored)
        val store = storeOf(fake)
        val reported = collectFailures()

        store.launchEdit { it[key] = "w" }
        advanceUntilIdle()

        assertEquals(preferencesOf(key to "w"), fake.state.value)
        assertEquals(emptyList<PreferenceFailure>(), reported)
    }

    @Test
    fun `앞선 편집이 반영 중일 때 들어온 편집은 그 뒤에 반영된다`() = runTest {
        val fake = FakePreferencesDataStore(stored, writeDelays = mutableListOf(100L, 0L))
        val store = storeOf(fake)

        store.launchEdit { it[key] = "first" }
        runCurrent()
        store.launchEdit { it[key] = "second" }
        advanceUntilIdle()

        assertEquals(preferencesOf(key to "second"), fake.state.value)
        assertEquals(2, fake.writeCount)
    }

    @Test
    fun `대기열에 함께 쌓인 편집도 하나씩 넣은 순서대로 반영되고, 저장 실패는 그 편집에만 해당한다`() = runTest {
        val fake = FakePreferencesDataStore(stored, failingWrites = 1)
        val store = storeOf(fake)
        val reported = collectFailures()

        store.launchEdit { it[key] = "lost" }
        store.launchEdit { it[key] = it[key] + "b" }
        store.launchEdit { it[key] = it[key] + "c" }
        advanceUntilIdle()

        assertEquals(preferencesOf(key to "vbc"), fake.state.value)
        assertEquals(3, fake.writeCount)
        assertEquals(listOf(PreferenceFailure.SAVE), reported)
    }

    @Test
    fun `손상 파일 교체는 핸들러가 불릴 때가 아니라 그 뒤 읽기가 성공할 때 한 번 알린다`() = runTest {
        val fake = FakePreferencesDataStore(stored)
        storeOf(fake)
        val reported = collectFailures()
        runCurrent()

        corruptionReset.handler.handleCorruption(CorruptionException("corrupt"))
        runCurrent()
        assertEquals(emptyList<PreferenceFailure>(), reported)

        fake.state.value = emptyPreferences()
        runCurrent()
        fake.state.value = stored
        runCurrent()
        assertEquals(listOf(PreferenceFailure.RESET), reported)
    }

    @Test
    fun `교체 파일을 쓰지 못해 핸들러가 거듭 불려도 읽기가 실패하는 동안은 초기화를 알리지 않고, 교체 뒤 한 번만 알린다`() = runTest {
        val fake = FakePreferencesDataStore(stored)
        storeOf(fake)
        val reported = collectFailures()
        runCurrent()

        repeat(2) { corruptionReset.handler.handleCorruption(CorruptionException("corrupt")) }
        fake.failActiveCollections(1)
        advanceTimeBy(1_000 + 1)
        runCurrent()
        assertEquals(listOf(PreferenceFailure.READ), reported)

        advanceTimeBy(2_000)
        runCurrent()
        assertEquals(listOf(PreferenceFailure.READ, PreferenceFailure.RESET), reported)
    }

    @Test
    fun `손상 파일 교체 뒤 편집이 성공해도 초기화를 알린다`() = runTest {
        val store = storeOf(FakePreferencesDataStore(stored))
        val reported = collectFailures()
        runCurrent()

        corruptionReset.handler.handleCorruption(CorruptionException("corrupt"))
        store.launchEdit { it[key] = "w" }
        advanceUntilIdle()

        assertEquals(listOf(PreferenceFailure.RESET), reported)
    }

    private fun TestScope.storeOf(fake: FakePreferencesDataStore) = PreferencesStore(fake, storeScopes.scopeFor(this), failures, corruptionReset)

    private fun TestScope.collectFailures(): List<PreferenceFailure> =
        mutableListOf<PreferenceFailure>().also { reported -> storeScopes.scopeFor(this).launch { PreferenceFailureUseCase(failures).deliver { reported += it } } }

    @Test
    fun `읽기 실패가 이어지면 첫 실패의 원인만 기록한다`() = runTest {
        val error = IOException("read")
        storeOf(FakePreferencesDataStore(stored, failingReads = 3, readError = error))

        advanceUntilIdle()

        assertEquals(listOf(PreferenceFailure.READ to error), recorded)
    }
}
