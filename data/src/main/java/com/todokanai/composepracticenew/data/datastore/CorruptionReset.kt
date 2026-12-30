package com.todokanai.composepracticenew.data.datastore

import androidx.datastore.core.CorruptionException
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.todokanai.composepracticenew.model.PreferenceFailure
import java.util.concurrent.atomic.AtomicReference
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CorruptionReset @Inject constructor(
    private val failures: PreferenceFailureNotices
) {

    private val replacedFor = AtomicReference<CorruptionException?>(null)

    val handler: ReplaceFileCorruptionHandler<Preferences> = ReplaceFileCorruptionHandler { corruption ->
        replacedFor.set(corruption)
        emptyPreferences()
    }

    fun onDataStoreAccessSucceeded() {
        replacedFor.getAndSet(null)?.let { failures.report(PreferenceFailure.RESET, it) }
    }
}
