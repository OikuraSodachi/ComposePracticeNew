package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.ArchivePassword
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

internal interface FailureRecordingCallback {
    val failure: Throwable?
}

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

internal class SevenZipOpenCallback(
    private val password: ArchivePassword?,
    private val volumes: SevenZipVolumeSource,
) : IArchiveOpenCallback, ICryptoGetTextPassword, IArchiveOpenVolumeCallback {

    override fun getProperty(propID: PropID): Any? = if (propID == PropID.NAME) volumes.currentVolumeName else null

    override fun getStream(filename: String): IInStream? = volumes.open(filename)

    var passwordRequested = false
        private set

    override fun cryptoGetTextPassword(): String {
        passwordRequested = true
        return password?.value ?: throw SevenZipException("비밀번호가 필요한 압축 파일입니다")
    }

    override fun setTotal(files: Long?, bytes: Long?) {}
    override fun setCompleted(files: Long?, bytes: Long?) {}
}

internal class SevenZipPasswordCheckCallback(
    private val candidate: ArchivePassword,
    private val reportChecking: () -> Unit,
) : IArchiveExtractCallback, ICryptoGetTextPassword, FailureRecordingCallback {

    private val recorder = FailureRecorder()

    override val failure: Throwable? get() = recorder.failure

    var result: PasswordCheck? = null
        private set

    override fun cryptoGetTextPassword(): String = candidate.value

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

internal fun passwordCheckOf(result: ExtractOperationResult): PasswordCheck? = when (result) {
    ExtractOperationResult.OK -> PasswordCheck.ACCEPTED
    ExtractOperationResult.WRONG_PASSWORD -> PasswordCheck.WRONG
    ExtractOperationResult.DATAERROR, ExtractOperationResult.CRCERROR -> PasswordCheck.WRONG_OR_DAMAGED
    else -> null
}
