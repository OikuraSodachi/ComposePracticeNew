package com.todokanai.composepracticenew.data.ftp

import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.map
import com.todokanai.composepracticenew.data.FileEntry
import com.todokanai.composepracticenew.data.ftp.ListedItem.Unreadable.Cause
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.apache.commons.net.ftp.FTPFile
import org.apache.commons.net.ftp.FTPFileEntryParser
import org.apache.commons.net.ftp.parser.MLSxEntryParser
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream

/** 트리 수집이 순환을 판별하는 데 쓴다. */
internal data class IdentifiedListing(val items: List<ListedItem>, val identities: Map<String, String>)

private data class ReceivedEntry(val file: FTPFile, val identity: String?)

internal class ListingLimit(val estimatedPeakBytes: Long, val exceeded: IoResult.ItemFailed)

/** 데이터 연결의 실패로 전파되어 연결을 중단으로 닫게 한다. */
private class ListingTooLargeException : IOException("목록이 메모리 상한을 넘었습니다")

/** 목록 해석기는 받은 줄을 모두 들고 있다가 항목으로 바꾸므로, 끝까지 받은 뒤에 세면 한 폴더의 항목이 아주 많거나 서버가 목록을 끝없이 보낼 때 세기 전에 메모리가 바닥난다. 데이터가 조금씩이라도 계속 오면 읽기 상한에도 걸리지 않는다. */
private class BoundedListingStream(
    stream: InputStream,
    private val estimatedPeakBytes: Long,
    entryPathPrefixLength: Int
) : FilterInputStream(stream) {
    // 변환한 항목의 경로는 조회한 디렉터리의 경로를 앞부분으로 가지지만 받은 데이터에는 그 앞부분이 없으므로, 줄마다 앞부분의 길이를 문자당
    // 2바이트로 더한다 — 세지 않으면 깊은 폴더(앞부분 수천 자)의 큰 목록은 받는 동안의 추정치보다 수십 배의 메모리를 받은 뒤의 추정 전에 쓴다
    private val lineOverheadBytes = LINE_OVERHEAD_BYTES + 2L * entryPathPrefixLength
    private var receivedBytes = 0L
    // 줄 끝은 해석기(BufferedReader.readLine)와 같은 규칙으로 센다. LF만 세면 줄을 CR로만 끝내는 목록(LIST는 binary로 받아 서버 시스템의 줄 끝이 온다)에서
    // 줄마다의 메모리가 빠지고, CR·LF를 따로 세면 CRLF 목록(MLSD, RFC 3659 data-response)의 추정치가 두 배 가까이 부풀어 상한 안의 트리를 실패시킨다
    private var receivedLines = 0L
    /** CRLF를 줄 끝 하나로 세려고 읽기 사이에도 남긴다. */
    private var afterCarriageReturn = false

    override fun read(): Int {
        val b = super.read()
        if (b >= 0) count(1, if (endsLine(b)) 1 else 0)
        return b
    }

    override fun read(b: ByteArray, off: Int, len: Int): Int {
        val n = super.read(b, off, len)
        if (n > 0) count(n.toLong(), (off until off + n).count { endsLine(b[it].toInt()) }.toLong())
        return n
    }

    private fun endsLine(byte: Int): Boolean {
        val ends = byte == CARRIAGE_RETURN || (byte == LINE_FEED && !afterCarriageReturn)
        afterCarriageReturn = byte == CARRIAGE_RETURN
        return ends
    }

    private fun count(bytes: Long, lines: Long) {
        receivedBytes += bytes
        receivedLines += lines
        if (lineOverheadBytes * receivedLines + BYTE_FACTOR * receivedBytes > estimatedPeakBytes) throw ListingTooLargeException()
    }

    private companion object {
        const val LINE_FEED = '\n'.code
        const val CARRIAGE_RETURN = '\r'.code
        /** 줄 하나를 받고 해석하는 동안 문자 데이터와 별도로 드는 메모리: 줄 문자열·해석한 항목·변환한 항목의 객체와 목록의 참조. (이어지는 `//` 측정 근거 두 줄은 그대로) */
        // JVM에서 줄 10만 개를 받아 해석·변환한 뒤 모두 들고 있으니 줄마다 236~372바이트였다(LIST·MLSD, 줄 17~88바이트).
        // 이 값과 BYTE_FACTOR로 낸 추정치(250 + 4 × 줄 바이트)는 네 경우 모두 측정값의 1.4배 이상이다
        const val LINE_OVERHEAD_BYTES = 250L
        /**
         * 받은 바이트 하나당 드는 메모리(바이트). 줄 문자열(ASCII는 바이트당 1, 그 밖은 문자당 2)과 변환한 항목의 이름·경로의 이름 부분을 함께 들고,
         * 줄바꿈 없이 긴 줄은 읽는 동안 버퍼가 두 배씩 자라므로 넉넉히 잡는다.
         */
        const val BYTE_FACTOR = 4L
    }
}

/** 화면 목록([listFiles])과 트리 수집([FtpTreeCollector])이 같은 조회를 써서 둘이 보는 항목과 응답 해석이 같다. */
class FtpListingReader internal constructor(
    private val session: FtpCommandSession,
    private val dataCommands: DataCommandRunner
) {

    internal suspend fun listFiles(path: FtpUri): IoResult<List<ListedItem>> = list(path, withIdentities = false).map { it.items }

    /** MLST를 알리는 서버는 MLSD도 지원한다(RFC 3659 §7.8). */
    internal suspend fun list(path: FtpUri, withIdentities: Boolean, limit: ListingLimit? = null): IoResult<IdentifiedListing> {
        val ftpPath = path.serverPath
        return session.withConnectedClient { client ->
            withContext(Dispatchers.IO) {
                if (FtpListingFormat.usesMlsd(client)) listWithMlsd(client, ftpPath, path, withIdentities, limit)
                else listWithList(client, ftpPath, path, limit)
            }
        }
    }

    /** 목록 해석기는 연결할 때 [FtpListingFormat.isReadable]로 확인했으므로 여기서 해석기를 고르지 못해 실패하지 않는다. `-a` 같은 비표준 옵션은 붙이지 않으므로 서버가 숨긴 항목은 목록에 없다. 디렉터리로 이동한 뒤 인자 없는 `LIST`로 조회한다(RFC 959, curl과 같은 방식) — LIST 인자를 옵션으로도 읽는 서버(ProFTPD 등)가 있어 경로 인자의 해석이 서버마다 갈릴 수 있다. 세션이 조회한 폴더 안에 남으므로 그 폴더나 상위 폴더를 지우거나 옮기는 명령은 먼저 밖으로 나간다([FtpCommandRunner.leavingTarget]). LIST 목록에는 항목을 식별할 값이 없다. */
    private suspend fun listWithList(client: FtpCommandClient, ftpPath: String, path: FtpUri, limit: ListingLimit?): IoResult<IdentifiedListing> {
        if (!client.changeDirectory(ftpPath)) return FtpReplyRules.refusal(FtpCommand.CWD, client.getReplyString())
        return receiveListing(DataStreamRequest.List, client, FtpListingFormat.listParser(client), path, limit) { file ->
            ReceivedEntry(file, identity = null).takeIf { file.name != "." && file.name != ".." }
        }
    }

    private suspend fun listWithMlsd(
        client: FtpCommandClient,
        ftpPath: String,
        path: FtpUri,
        withIdentities: Boolean,
        limit: ListingLimit?
    ): IoResult<IdentifiedListing> =
        receiveListing(DataStreamRequest.Mlsd(ftpPath), client, MLSxEntryParser.getInstance(), path, limit) { file ->
            receivedMlsdEntry(file, withIdentities)
        }

    /** 목록 조회 명령을 전송과 같은 규칙([DataCommandRunner])으로 실행한다. 데이터를 받다 실패해도 완료 응답까지 읽었으므로 세션은 유지된다. */
    private suspend fun receiveListing(
        request: DataStreamRequest<InputStream>,
        client: FtpCommandClient,
        parser: FTPFileEntryParser,
        path: FtpUri,
        limit: ListingLimit?,
        received: (FTPFile) -> ReceivedEntry?
    ): IoResult<IdentifiedListing> {
        var lines = emptyList<String>()
        val outcome = dataCommands.run(client, request) { stream ->
            val bounded = limit?.let { BoundedListingStream(stream, it.estimatedPeakBytes, path.childPrefix.length) } ?: stream
            lines = FtpListingFormat.readLines(bounded, client.getControlEncoding(), parser)
        }
        return when (outcome) {
            is DataCommandOutcome.Refused -> FtpReplyRules.dataCommandRefusal(outcome.step, client.getReplyString())
            is DataCommandOutcome.DataFailed ->
                if (limit != null && outcome.cause is ListingTooLargeException) limit.exceeded
                else IoResult.ItemFailed(FailureReason.RemoteStepFailed(request.command.step, FailureReason.IoFailed(outcome.cause.message ?: outcome.cause.javaClass.simpleName)))
            is DataCommandOutcome.NotConnected -> IoResult.ItemFailed(FailureReason.RemoteStepFailed(request.command.step, dataConnectionFailure(outcome.cause)))
            is DataCommandOutcome.Finished ->
                if (FtpReplyRules.isListingCompleted(client.getReplyCode())) IoResult.Success(identifiedListing(lines, parser, received, path))
                else FtpReplyRules.dataCommandRefusal(request.command.step, client.getReplyString())
        }
    }

    /** 표준을 따르지 않는 서버의 이름(`/`·`..` 등)을 받아들이면 다운로드가 고른 폴더 밖에 쓰고 삭제가 엉뚱한 경로에 명령을 보낸다(#423). 목록 안의 항목 경로는 하나씩만 있어야 한다(화면 목록의 행 키, 작업 대상이 이 경로로 항목을 가린다, #605). 알려진 한계: 목록은 서버가 드러내는 항목뿐이라(RFC 3659 §7.1, 유닉스 계열 LIST의 `.` 항목 등) 서버가 숨긴 항목이 빠져도 폴더의 목록으로 보고한다. 표준 명령으로는 항목이 없음을 증명할 수 없어(MLST·SIZE의 550은 없음과 거부를 구분하지 않는다) 없앨 수 없다. */
    private fun identifiedListing(
        lines: List<String>,
        parser: FTPFileEntryParser,
        received: (FTPFile) -> ReceivedEntry?,
        path: FtpUri
    ): IdentifiedListing {
        val identities = HashMap<String, String>()
        val itemsByLine = lines.mapNotNull { line ->
            val file = FtpListingFormat.parsedEntry(parser, line) ?: return@mapNotNull line to ListedItem.Unreadable(path, line, Cause.UNINTERPRETABLE)
            val entry = received(file) ?: return@mapNotNull null
            if (!FtpListingFormat.isDecodedName(entry.file.name)) return@mapNotNull line to ListedItem.Unreadable(path, line, Cause.UNDECODABLE)
            if (!FtpListingFormat.isEntryName(entry.file.name)) return@mapNotNull line to ListedItem.Unreadable(path, line, Cause.UNINTERPRETABLE)
            val converted = toFileEntry(entry.file, path)
            entry.identity?.let { identities[converted.path] = it }
            line to ListedItem.Entry(converted)
        }
        val duplicatedPaths = duplicatedEntryPaths(itemsByLine.map { it.second })
        identities.keys.removeAll(duplicatedPaths)
        val items = itemsByLine.map { (line, item) ->
            if (item is ListedItem.Entry && item.entry.path in duplicatedPaths) ListedItem.Unreadable(path, line, Cause.UNINTERPRETABLE) else item
        }
        return IdentifiedListing(items, identities)
    }

    /**
     * 겹친 항목은 어느 것이 그 경로의 항목인지 정할 수 없다.
     */
    private fun duplicatedEntryPaths(items: List<ListedItem>): Set<String> =
        items.mapNotNull { (it as? ListedItem.Entry)?.entry?.path }.groupingBy { it }.eachCount().filterValues { it > 1 }.keys

    /** 자신·상위 항목을 걸러내지 않으면 트리 수집이 자기 자신을 하위 디렉터리로 보고 내려간다. */
    private fun receivedMlsdEntry(file: FTPFile, withIdentities: Boolean): ReceivedEntry? {
        val facts = FtpListingFormat.mlsdFacts(file)
        return if (FtpListingFormat.isMlsdSelfOrParent(facts)) null
        else ReceivedEntry(file, if (withIdentities) FtpListingFormat.mlsdIdentity(facts) else null)
    }

    private fun toFileEntry(file: FTPFile, path: FtpUri): FileEntry = FileEntry(
        name = file.name,
        path = path.child(file.name).value,
        isDirectory = file.isDirectory,
        // 디렉터리는 자기 크기가 없고, FTPFile.size는 목록에 크기가 없으면 -1이다
        size = file.size.takeUnless { file.isDirectory || it < 0 },
        lastModifiedMillis = file.timestamp?.timeInMillis ?: 0L
    )
}
