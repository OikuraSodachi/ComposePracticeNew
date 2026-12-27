package com.todokanai.composepracticenew.data.ftp

import com.todokanai.composepracticenew.data.progress.PreparationProgressReporter
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.ProgressPhase
import com.todokanai.composepracticenew.model.map
import com.todokanai.composepracticenew.model.valueOr
import com.todokanai.composepracticenew.operation.forEachCollectingFailures
import com.todokanai.composepracticenew.repository.ProgressListener
import com.todokanai.fileexplorer.defaultDisplayName

class FtpRemoteDeletion internal constructor(
    private val treeCollector: FtpTreeCollector,
    private val commands: FtpCommandRunner
) {

    internal suspend fun delete(targets: List<RemoteDeletionTarget>, onProgress: ProgressListener): IoResult<Unit> {
        val preparation = PreparationProgressReporter(onProgress)
        val plans = targets.map { target -> target to deletionPlanOf(target, preparation).also { if (it is IoResult.ConnectionLost) return it } }
        val progress = DeletionProgress(plans.sumOf { (_, plan) -> (plan as? IoResult.Success)?.value?.itemCount ?: 0 }, onProgress)
        return forEachCollectingFailures(plans, nameOf = { (target, _) -> target.name }) { (target, plan) ->
            when (val planned = plan.valueOr { return@forEachCollectingFailures it }) {
                DeletionPlan.File -> deleteFile(target.path, progress)
                is DeletionPlan.Tree -> removeDirectoryRecursive(target.path, planned.items, progress)
            }
        }
    }

    private suspend fun deletionPlanOf(target: RemoteDeletionTarget, preparation: PreparationProgressReporter): IoResult<DeletionPlan> =
        if (target.isDirectory) {
            treeCollector.collectRemoteTree(target.path, preparation).map { DeletionPlan.Tree(it) }
        } else {
            preparation.onEntryFound(target.name)
            IoResult.Success(DeletionPlan.File)
        }

    private suspend fun deleteFile(path: FtpUri, progress: DeletionProgress): IoResult<Unit> {
        progress.beforeDeleting(defaultDisplayName(path.value))
        val ftpPath = path.serverPath
        return commands.run(FtpCommand.DELE) { it.deleteFile(ftpPath) }
    }

    private suspend fun removeDirectoryRecursive(path: FtpUri, allItems: List<ListedItem>, progress: DeletionProgress): IoResult<Unit> {
        val ftpPath = path.serverPath
        val outside = parentFtpPath(ftpPath)
        forEachCollectingFailures(
            allItems.reversed(),
            nameOf = { it.failurePath(path) },
            isBlockedBy = { item, failed -> item.isDirectoryEntry && item.occupiedPath.isAncestorOf(failed.occupiedPath) },
            onBlocked = { progress.passOver(it.progressName) }
        ) { item ->
            when (item) {
                is ListedItem.Unreadable -> {
                    progress.passOver(item.progressName)
                    IoResult.ItemFailed(item.failureReason)
                }
                is ListedItem.Entry -> {
                    progress.beforeDeleting(item.progressName)
                    val entryFtpPath = item.locationPath.serverPath
                    if (item.isDirectoryEntry) commands.run(FtpCommand.RMD, commands.leavingTarget(entryFtpPath, outside)) { it.removeDirectory(entryFtpPath) }
                    else commands.run(FtpCommand.DELE) { it.deleteFile(entryFtpPath) }
                }
            }
        }.valueOr { failure ->
            when (failure) {
                is IoResult.ItemFailed, is IoResult.PartiallyFailed -> progress.passOver(defaultDisplayName(path.value))
                is IoResult.ConnectionLost -> Unit
            }
            return failure
        }
        progress.beforeDeleting(defaultDisplayName(path.value))
        return commands.run(FtpCommand.RMD, commands.leavingTarget(ftpPath, outside)) { it.removeDirectory(ftpPath) }
    }
}

internal class RemoteDeletionTarget(val path: FtpUri, val name: String, val isDirectory: Boolean)

private sealed interface DeletionPlan {
    val itemCount: Int

    data object File : DeletionPlan {
        override val itemCount = 1
    }

    class Tree(val items: List<ListedItem>) : DeletionPlan {
        override val itemCount = items.size + 1
    }
}

private class DeletionProgress(private val total: Int, private val onProgress: ProgressListener) {
    private var processed = 0
    private var passedOver = 0

    fun beforeDeleting(name: String) {
        onProgress(phaseOf(name))
        processed++
    }

    fun passOver(name: String) {
        onProgress.afterItem(phaseOf(name))
        processed++
        passedOver++
    }

    private fun phaseOf(name: String) = ProgressPhase.Counted(processed, passedOver, total, name)
}
