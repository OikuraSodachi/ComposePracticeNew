package com.todokanai.composepracticenew.data.datastore

import androidx.datastore.preferences.core.emptyPreferences
import com.todokanai.composepracticenew.model.StoredTransferLimits
import com.todokanai.composepracticenew.model.TransferDirection
import com.todokanai.composepracticenew.model.TransferLimits
import com.todokanai.composepracticenew.model.TransferRateLimit
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TransferLimitStoreTest {

    @get:Rule
    val storeScopes = StoreScopeRule()

    private val dataStore = FakePreferencesDataStore(emptyPreferences())

    @Test
    fun `저장한 값이 없으면 제한하지 않는다`() = runTest {
        assertEquals(StoredTransferLimits.Loaded(TransferLimits()), storeOf().limits.first())
    }

    @Test
    fun `방향마다 따로 저장하고 저장소를 새로 만들어도 남는다`() = runTest {
        val store = storeOf()
        store.save(TransferDirection.UPLOAD, UPLOAD)
        store.save(TransferDirection.DOWNLOAD, DOWNLOAD)
        runCurrent()

        assertEquals(StoredTransferLimits.Loaded(TransferLimits(UPLOAD, DOWNLOAD)), storeOf().limits.first())
    }

    @Test
    fun `한 방향의 제한을 풀어도 다른 방향은 그대로다`() = runTest {
        val store = storeOf()
        store.save(TransferDirection.UPLOAD, UPLOAD)
        store.save(TransferDirection.DOWNLOAD, DOWNLOAD)
        store.save(TransferDirection.UPLOAD, TransferRateLimit.Unlimited)
        runCurrent()

        assertEquals(StoredTransferLimits.Loaded(TransferLimits(download = DOWNLOAD)), store.limits.first())
    }

    @Test
    fun `설정을 읽지 못하는 동안은 읽지 못했다고 알리고, 다시 읽으면 저장한 값을 쓴다`() = runTest {
        storeOf().save(TransferDirection.UPLOAD, UPLOAD)
        runCurrent()
        val store = storeOf(FakePreferencesDataStore(dataStore.state.value, failingReads = 1))

        runCurrent()
        assertEquals(StoredTransferLimits.Unreadable, store.limits.first())

        advanceTimeBy(1_000 + 1)
        runCurrent()
        assertEquals(StoredTransferLimits.Loaded(TransferLimits(upload = UPLOAD)), store.limits.first())
    }

    private fun TestScope.storeOf(fake: FakePreferencesDataStore = dataStore): TransferLimitStore {
        val failures = PreferenceFailureNotices { _, _ -> }
        return TransferLimitStore(PreferencesStore(fake, storeScopes.scopeFor(this), failures, CorruptionReset(failures)))
    }

    private companion object {
        val UPLOAD = TransferRateLimit.BytesPerSecond(256 * 1024)
        val DOWNLOAD = TransferRateLimit.BytesPerSecond(1024 * 1024)
    }
}
