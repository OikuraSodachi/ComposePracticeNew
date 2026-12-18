package com.todokanai.composepracticenew.data.datastore

import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.todokanai.composepracticenew.model.PreferenceFailure
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CorruptionReset @Inject constructor(
    private val failures: PreferenceFailureNotices
) {

    private val replacing = AtomicBoolean(false)

    val handler: ReplaceFileCorruptionHandler<Preferences> = ReplaceFileCorruptionHandler {
        replacing.set(true)
        emptyPreferences()
    }

    fun onDataStoreAccessSucceeded() {
        if (replacing.compareAndSet(true, false)) failures.report(PreferenceFailure.RESET)
    }
}
