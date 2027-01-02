package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.ArchivePassword
import com.todokanai.composepracticenew.model.ArchivePasswordPrompt
import com.todokanai.composepracticenew.repository.ArchivePasswordProvider
import kotlinx.coroutines.Job
import kotlinx.coroutines.runBlocking

class ArchivePasswordSession(
    private val ask: (ArchivePasswordPrompt) -> ArchivePassword,
    val reportChecking: () -> Unit,
) {

    var verified: ArchivePassword? = null
        private set

    fun verifiedPassword(check: (ArchivePassword) -> PasswordCheck): ArchivePassword {
        verified?.let { return it }
        return askUntilAccepted(ask, check).also { verified = it }
    }
}

internal inline fun askUntilAccepted(ask: (ArchivePasswordPrompt) -> ArchivePassword, check: (ArchivePassword) -> PasswordCheck): ArchivePassword {
    var prompt = ArchivePasswordPrompt.FIRST
    while (true) {
        val candidate = ask(prompt)
        prompt = when (check(candidate)) {
            PasswordCheck.ACCEPTED -> return candidate
            PasswordCheck.WRONG -> ArchivePasswordPrompt.WRONG
            PasswordCheck.WRONG_OR_DAMAGED -> ArchivePasswordPrompt.WRONG_OR_DAMAGED
        }
    }
}

fun askingPasswordSession(archiveName: String, askPassword: ArchivePasswordProvider, job: Job, reportChecking: () -> Unit) = ArchivePasswordSession(
    ask = { prompt -> runBlocking(job) { askPassword.passwordFor(archiveName, prompt) } },
    reportChecking = reportChecking,
)

fun <T> passwordCheckEntryOf(encryptedFiles: List<T>, sizeOf: (T) -> Long?): T? =
    encryptedFiles.minWithOrNull(compareBy({ sizeOf(it) == 0L }, { sizeOf(it) ?: Long.MAX_VALUE }))

enum class PasswordCheck {
    ACCEPTED,
    WRONG,
    WRONG_OR_DAMAGED,
}
