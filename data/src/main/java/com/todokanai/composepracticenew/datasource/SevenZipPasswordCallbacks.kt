package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.FailureReason
import net.sf.sevenzipjbinding.ExtractAskMode
import net.sf.sevenzipjbinding.ExtractOperationResult
import net.sf.sevenzipjbinding.IArchiveExtractCallback
import net.sf.sevenzipjbinding.IArchiveOpenCallback
import net.sf.sevenzipjbinding.IArchiveOpenVolumeCallback
import net.sf.sevenzipjbinding.ICryptoGetTextPassword
import net.sf.sevenzipjbinding.IInStream
import net.sf.sevenzipjbinding.ISequentialOutStream
import net.sf.sevenzipjbinding.PropID
import net.sf.sevenzipjbinding.SevenZipException

/** 라이브러리에 넘긴 콜백이 처음 던진 예외를 보관하는 콜백. 라이브러리는 콜백의 예외를 자기 예외로 감싸므로, 호출부가 원래 예외로 알리도록 꺼낸다. */
internal interface FailureRecordingCallback {
    val failure: Throwable?
}

/**
 * 여러 7-Zip 콜백이 같은 규칙으로 실패를 다루도록 한 곳에 둔다.
 */
internal class FailureRecorder {

    var failure: Throwable? = null
        private set

    fun <T> record(block: () -> T): T {
        failure?.let { throw it }
        return try {
            block()
        } catch (t: Throwable) {
            failure = t
            throw t
        }
    }
}

/**
 * 아카이브를 열 때 넘기는 콜백. 항목 목록까지 암호화한 아카이브를 열 때만 라이브러리가 비밀번호를 묻는다.
 * 줄 비밀번호가 없으면 열기를 멈추게 하고, 비밀번호를 물었다는 사실을 남겨 호출부가 비밀번호 때문에 열지 못했는지 가리게 한다.
 * 분할 압축을 열 때 라이브러리가 묻는 다른 볼륨은 [volumes]에서 받는다. 라이브러리는 마지막으로 받은 볼륨의 이름(NAME)으로 다음 볼륨의 이름을 계산한다.
 * @param password 줄 비밀번호. 없으면 null
 */
internal class SevenZipOpenCallback(
    private val password: String?,
    private val volumes: SevenZipVolumeSource,
) : IArchiveOpenCallback, ICryptoGetTextPassword, IArchiveOpenVolumeCallback {

    override fun getProperty(propID: PropID): Any? = if (propID == PropID.NAME) volumes.currentVolumeName else null

    override fun getStream(filename: String): IInStream? = volumes.open(filename)

    var passwordRequested = false
        private set

    override fun cryptoGetTextPassword(): String {
        passwordRequested = true
        return password ?: throw SevenZipException("비밀번호가 필요한 압축 파일입니다")
    }

    override fun setTotal(files: Long?, bytes: Long?) {}
    override fun setCompleted(files: Long?, bytes: Long?) {}
}

/** 실제 추출과 같은 길로 풀어(시험 모드가 아님) 내용 검증까지 거친다. 라이브러리가 진행을 알릴 때도 비밀번호 확인 단계의 진행을 보고한다 — 진행 보고가 작업 취소를 확인하는데, solid RAR은 확인할 항목에 닿기까지 앞 항목을 출력 없이 모두 풀며 그동안 내용 없이 진행([setCompleted])만 알리므로(#418). */
internal class SevenZipPasswordCheckCallback(
    private val candidate: String,
    private val reportChecking: () -> Unit,
) : IArchiveExtractCallback, ICryptoGetTextPassword, FailureRecordingCallback {

    private val recorder = FailureRecorder()

    override val failure: Throwable? get() = recorder.failure

    var result: PasswordCheck? = null
        private set

    override fun cryptoGetTextPassword(): String = candidate

    override fun getStream(index: Int, extractAskMode: ExtractAskMode): ISequentialOutStream? = recorder.record {
        if (extractAskMode != ExtractAskMode.EXTRACT) return@record null
        ISequentialOutStream { data -> recorder.record { reportChecking(); data.size } }
    }

    override fun prepareOperation(extractAskMode: ExtractAskMode) {}

    override fun setOperationResult(extractOperationResult: ExtractOperationResult) = recorder.record {
        result = passwordCheckOf(extractOperationResult) ?: throw LocalFailureException(FailureReason.UnreadableArchiveEntry(null, extractOperationResult.name))
    }

    override fun setTotal(total: Long) {}
    override fun setCompleted(complete: Long) = recorder.record { reportChecking() }
}

/** 데이터·CRC 오류는 틀렸거나 손상으로 본다 — RAR4는 비밀번호 검증값이 없어 틀린 비밀번호가 이 오류로만 드러난다. */
internal fun passwordCheckOf(result: ExtractOperationResult): PasswordCheck? = when (result) {
    ExtractOperationResult.OK -> PasswordCheck.ACCEPTED
    ExtractOperationResult.WRONG_PASSWORD -> PasswordCheck.WRONG
    ExtractOperationResult.DATAERROR, ExtractOperationResult.CRCERROR -> PasswordCheck.WRONG_OR_DAMAGED
    else -> null
}
