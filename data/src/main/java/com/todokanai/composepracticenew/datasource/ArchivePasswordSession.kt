package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.ArchivePasswordPrompt
import com.todokanai.composepracticenew.repository.ArchivePasswordProvider
import kotlinx.coroutines.Job
import kotlinx.coroutines.runBlocking

/** 압축 파일마다 새로 만든다 — 다른 압축 파일에 앞 비밀번호를 쓰지 않도록. 비밀번호는 출력을 만들기 전에 확인한다 — 틀린 비밀번호로 쓴 파일을 되돌릴 일이 없도록. 형식별 추출기가 같은 규칙으로 묻고 다시 묻도록 한 곳에 둔다. 확인하는 동안 진행을 보고해 그 보고에서 취소를 확인한다(#418) — 확인할 항목 앞의 항목을 출력 없이 풀어야 하는 형식(solid RAR)은 오래 걸릴 수 있다. */
class ArchivePasswordSession(
    private val ask: (ArchivePasswordPrompt) -> String,
    val reportChecking: () -> Unit,
) {

    var verified: String? = null
        private set

    /**
     * @param check 후보 비밀번호로 내용을 풀어 보는 함수. 출력을 만들지 않아야 한다 — 틀린 비밀번호로 쓴 파일이 남지 않도록.
     */
    fun verifiedPassword(check: (String) -> PasswordCheck): String {
        verified?.let { return it }
        var prompt = ArchivePasswordPrompt.FIRST
        while (true) {
            val candidate = ask(prompt)
            prompt = when (check(candidate)) {
                PasswordCheck.ACCEPTED -> return candidate.also { verified = it }
                PasswordCheck.WRONG -> ArchivePasswordPrompt.WRONG
                PasswordCheck.WRONG_OR_DAMAGED -> ArchivePasswordPrompt.WRONG_OR_DAMAGED
            }
        }
    }
}

/** 추출 라이브러리의 콜백 안에서도 묻도록, 일시 중단하지 않고 [job]을 부모로 답을 기다린다. */
fun askingPasswordSession(archiveName: String, askPassword: ArchivePasswordProvider, job: Job, reportChecking: () -> Unit) = ArchivePasswordSession(
    ask = { prompt -> runBlocking(job) { askPassword.passwordFor(archiveName, prompt) } },
    reportChecking = reportChecking,
)

/** 형식별 추출기가 같은 기준으로 고르도록 한 곳에 둔다. 내용이 있는 항목 중 가장 작은 것을 고른다 — 0바이트 항목은 풀 내용이 없어 검증값이 없는 형식(RAR4)이나 짧은 형식(ZipCrypto 1바이트)에서 틀린 비밀번호도 통과시키고, 큰 항목은 확인과 추출에서 두 번 읽게 되므로. 모두 0바이트면 어떤 비밀번호로 풀어도 결과가 빈 파일로 같아 0바이트 항목을 골라도 된다. */
fun <T> passwordCheckEntryOf(encryptedFiles: List<T>, sizeOf: (T) -> Long?): T? =
    encryptedFiles.minWithOrNull(compareBy({ sizeOf(it) == 0L }, { sizeOf(it) ?: Long.MAX_VALUE }))

enum class PasswordCheck {
    ACCEPTED,
    WRONG,
    /** 풀어 본 내용의 검증(CRC·HMAC·데이터 오류)에 실패했다 — 틀린 비밀번호와 손상을 구분할 수 없다. */
    WRONG_OR_DAMAGED,
}
