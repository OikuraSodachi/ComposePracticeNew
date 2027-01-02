package com.todokanai.composepracticenew.data.ftp

import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.map
import com.todokanai.composepracticenew.data.FileEntry
import com.todokanai.composepracticenew.data.ftp.ListedItem.Unreadable.Cause
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import org.apache.commons.net.ftp.FTPFile
import org.apache.commons.net.ftp.FTPFileEntryParser
import org.apache.commons.net.ftp.parser.MLSxEntryParser
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream

internal data class IdentifiedListing(val items: List<ListedItem>, val identities: Map<String, String>)

private data class ReceivedEntry(val file: FTPFile, val identity: String?)

internal class ListingLimit(val estimatedPeakBytes: Long, val exceeded: IoResult.ItemFailed)

private class ListingTooLargeException : IOException("목록이 메모리 상한을 넘었습니다")

private class BoundedListingStream(
    stream: InputStream,
    private val estimatedPeakBytes: Long,
    entryPathPrefixLength: Int
) : FilterInputStream(stream) {
    private val lineOverheadBytes = LINE_OVERHEAD_BYTES + 2L * entryPathPrefixLength
    private var receivedBytes = 0L
    private var receivedLines = 0L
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
        const val LINE_OVERHEAD_BYTES = 250L
        const val BYTE_FACTOR = 4L
    }
}

class FtpListingReader internal constructor(
    private val session: FtpCommandSession,
    private val dataCommands: DataCommandRunner,
    private val ioDispatcher: CoroutineDispatcher
) {

    internal suspend fun listFiles(path: FtpUri): IoResult<List<ListedItem>> = list(path, withIdentities = false).map { it.items }

    internal suspend fun list(path: FtpUri, withIdentities: Boolean, limit: ListingLimit? = null): IoResult<IdentifiedListing> {
        val ftpPath = path.serverPath
        return session.withConnectedClient { client ->
            withContext(ioDispatcher) {
                if (FtpListingFormat.usesMlsd(client)) listWithMlsd(client, ftpPath, path, withIdentities, limit)
                else listWithList(client, ftpPath, path, limit)
            }
        }
    }

    private suspend fun listWithList(client: FtpCommandClient, ftpPath: String, path: FtpUri, limit: ListingLimit?): IoResult.SingleResult<IdentifiedListing> {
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
    ): IoResult.SingleResult<IdentifiedListing> =
        receiveListing(DataStreamRequest.Mlsd(ftpPath), client, MLSxEntryParser.getInstance(), path, limit) { file ->
            receivedMlsdEntry(file, withIdentities)
        }

    private suspend fun receiveListing(
        request: DataStreamRequest<InputStream>,
        client: FtpCommandClient,
        parser: FTPFileEntryParser,
        path: FtpUri,
        limit: ListingLimit?,
        received: (FTPFile) -> ReceivedEntry?
    ): IoResult.SingleResult<IdentifiedListing> {
        var lines = emptyList<String>()
        val outcome = dataCommands.run(client, request) { stream ->
            val bounded = limit?.let { BoundedListingStream(stream, it.estimatedPeakBytes, path.childPrefix.length) } ?: stream
            lines = FtpListingFormat.readLines(bounded, client.getControlEncoding(), parser)
        }
        return when (outcome) {
            is DataCommandOutcome.Refused -> FtpReplyRules.dataCommandRefusal(outcome.step, client.getReplyString())
            is DataCommandOutcome.DataFailed ->
                if (limit != null && outcome.cause is ListingTooLargeException) limit.exceeded
                else IoResult.ItemFailed(FailureReason.RemoteStepFailed(request.command.step, FailureReason.TransferFailed(outcome.cause.message ?: outcome.cause.javaClass.simpleName, outcome.refusal)))
            is DataCommandOutcome.NotConnected -> IoResult.ItemFailed(FailureReason.RemoteStepFailed(request.command.step, dataConnectionFailure(outcome.cause)))
            is DataCommandOutcome.Finished ->
                if (FtpReplyRules.isListingCompleted(client.getReplyCode())) IoResult.Success(identifiedListing(lines, parser, received, path))
                else FtpReplyRules.dataCommandRefusal(request.command.step, client.getReplyString())
        }
    }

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
            if (!FtpListingFormat.isEntryName(entry.file.name)) return@mapNotNull line to ListedItem.Unreadable(path, line, Cause.UNUSABLE_NAME)
            val converted = toFileEntry(entry.file, path)
            entry.identity?.let { identities[converted.path] = it }
            line to ListedItem.Entry(converted)
        }
        val duplicatedPaths = duplicatedEntryPaths(itemsByLine.map { it.second })
        identities.keys.removeAll(duplicatedPaths)
        val items = itemsByLine.map { (line, item) ->
            if (item is ListedItem.Entry && item.entry.path in duplicatedPaths) ListedItem.Unreadable(path, line, Cause.DUPLICATED_PATH) else item
        }
        return IdentifiedListing(items, identities)
    }

    private fun duplicatedEntryPaths(items: List<ListedItem>): Set<String> =
        items.mapNotNull { (it as? ListedItem.Entry)?.entry?.path }.groupingBy { it }.eachCount().filterValues { it > 1 }.keys

    private fun receivedMlsdEntry(file: FTPFile, withIdentities: Boolean): ReceivedEntry? {
        val facts = FtpListingFormat.mlsdFacts(file)
        return if (FtpListingFormat.isMlsdSelfOrParent(facts)) null
        else ReceivedEntry(file, if (withIdentities) FtpListingFormat.mlsdIdentity(facts) else null)
    }

    private fun toFileEntry(file: FTPFile, path: FtpUri): FileEntry = FileEntry(
        name = file.name,
        path = path.child(file.name).value,
        isDirectory = file.isDirectory,
        size = file.size.takeUnless { file.isDirectory || it < 0 },
        lastModifiedMillis = file.timestamp?.timeInMillis ?: 0L
    )
}
