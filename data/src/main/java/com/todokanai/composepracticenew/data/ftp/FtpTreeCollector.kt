package com.todokanai.composepracticenew.data.ftp

import com.todokanai.composepracticenew.data.progress.PreparationProgressReporter
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.valueOr

private class DirectoryVisit(val listed: IdentifiedListing, val identity: String?) {
    val remaining: Iterator<ListedItem> = listed.items.iterator()
}

private class TreeMemoryBudget(private val limitBytes: Long) {
    private var usedBytes = 0L

    val remainingBytes: Long get() = limitBytes - usedBytes

    fun admit(items: List<ListedItem>): Boolean {
        usedBytes += items.sumOf(::estimatedBytes)
        return usedBytes <= limitBytes
    }

    private fun estimatedBytes(item: ListedItem): Long = ENTRY_OVERHEAD_BYTES + 2L * when (item) {
        is ListedItem.Entry -> item.entry.path.length + item.entry.name.length
        is ListedItem.Unreadable -> item.line.length
    }

    private companion object {
        const val ENTRY_OVERHEAD_BYTES = 170L
    }
}

class FtpTreeCollector internal constructor(
    private val listing: FtpListingReader,
    private val treeMemoryLimitBytes: Long
) {

    init {
        require(treeMemoryLimitBytes > 0) { "treeMemoryLimitBytes must be positive: $treeMemoryLimitBytes" }
    }

    internal suspend fun collectRemoteTree(remoteDirPath: FtpUri, preparation: PreparationProgressReporter): IoResult<List<ListedItem>> {
        val result = mutableListOf<ListedItem>()
        val budget = TreeMemoryBudget(treeMemoryLimitBytes)
        val ancestorIdentities = HashSet<String>()
        var unidentifiedOnPath = 0
        val pending = ArrayDeque<DirectoryVisit>()
        pending.addLast(enterDirectory(remoteDirPath, identity = null, budget, cycleUndecidable = false).valueOr { return it })
        while (pending.isNotEmpty()) {
            val visit = pending.last()
            if (!visit.remaining.hasNext()) {
                pending.removeLast()
                if (visit.identity != null) ancestorIdentities.remove(visit.identity) else if (pending.isNotEmpty()) unidentifiedOnPath--
                continue
            }
            val item = visit.remaining.next()
            result.add(item)
            preparation.onEntryFound(item.progressName)
            val entry = (item as? ListedItem.Entry)?.entry?.takeIf { item.isDirectoryEntry } ?: continue
            val identity = visit.listed.identities[entry.path]
            if (identity == null) unidentifiedOnPath++
            descentRefusal(item.locationPath, identity, ancestorIdentities, cycleUndecidable = unidentifiedOnPath > 0)?.let { return it }
            pending.addLast(enterDirectory(item.locationPath, identity, budget, cycleUndecidable = unidentifiedOnPath > 0).valueOr { return it })
            identity?.let(ancestorIdentities::add)
        }
        return IoResult.Success(result)
    }

    private suspend fun enterDirectory(
        dirPath: FtpUri,
        identity: String?,
        budget: TreeMemoryBudget,
        cycleUndecidable: Boolean
    ): IoResult<DirectoryVisit> {
        val tooMany = IoResult.ItemFailed(FailureReason.TooManyEntries(dirPath.serverPath, cycleUndecidable))
        val listed = listing.list(dirPath, withIdentities = true, ListingLimit(budget.remainingBytes, tooMany)).valueOr { return it }
        if (!budget.admit(listed.items)) return tooMany
        return IoResult.Success(DirectoryVisit(listed, identity))
    }

    private fun cycleRefusal(path: FtpUri): IoResult.ItemFailed =
        IoResult.ItemFailed(FailureReason.FolderCycle(path.serverPath))

    private fun descentRefusal(path: FtpUri, identity: String?, ancestorIdentities: Set<String>, cycleUndecidable: Boolean): IoResult.ItemFailed? = when {
        identity != null && identity in ancestorIdentities -> cycleRefusal(path)
        exceedsPathMax(path) -> IoResult.ItemFailed(FailureReason.PathTooLong(path.serverPath, PATH_MAX_BYTES, cycleUndecidable))
        else -> null
    }

    private fun exceedsPathMax(path: FtpUri): Boolean = path.serverPath.toByteArray(Charsets.UTF_8).size >= PATH_MAX_BYTES

    companion object {
        private const val PATH_MAX_BYTES = 4096
        internal const val TREE_MEMORY_LIMIT_BYTES = 32L * 1024 * 1024
    }
}
