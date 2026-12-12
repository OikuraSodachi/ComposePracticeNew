package com.todokanai.composepracticenew.data.ftp

import com.todokanai.composepracticenew.data.progress.PreparationProgressReporter
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.ProgressPhase
import com.todokanai.composepracticenew.model.map
import com.todokanai.composepracticenew.model.valueOr
import com.todokanai.composepracticenew.operation.forEachCollectingFailures
import com.todokanai.fileexplorer.defaultDisplayName

class FtpRemoteDeletion internal constructor(
    private val treeCollector: FtpTreeCollector,
    private val commands: FtpCommandRunner
) {

    internal suspend fun delete(targets: List<RemoteDeletionTarget>, onProgress: (ProgressPhase) -> Unit): IoResult<Unit> {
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

    /** 명령을 보내기 전에 진행을 보고한다 — 여러 파일을 지우는 작업이 파일마다 취소를 확인하도록. */
    private suspend fun deleteFile(path: FtpUri, progress: DeletionProgress): IoResult<Unit> {
        progress.beforeDeleting(defaultDisplayName(path.value))
        val ftpPath = path.serverPath
        return commands.run(FtpCommand.DELE) { it.deleteFile(ftpPath) }
    }

    /** 리프부터(reversed) 지워 RMD의 빈 디렉터리 조건을 충족한다. 실패한 항목을 품은 상위 디렉터리는 비울 수 없으므로 RMD를 보내지도, 실패로 세지도 않는다(GNU rm과 같은 방식). 트리 수집이 세션을 하위 폴더 안에 남기므로, RMD는 먼저 [path]의 상위 폴더로 나간 뒤 보낸다. 항목마다 명령을 보내기 전에 진행을 보고한다 — 보고가 취소를 확인하므로 지우는 동안에도 취소가 듣는다. */
    private suspend fun removeDirectoryRecursive(path: FtpUri, allItems: List<ListedItem>, progress: DeletionProgress): IoResult<Unit> {
        val ftpPath = path.serverPath
        val outside = parentFtpPath(ftpPath)
        forEachCollectingFailures(
            allItems.reversed(),
            nameOf = { it.failureName(path) },
            isBlockedBy = { item, failed -> item.isDirectoryEntry && isRemoteAncestorOf(item.occupiedPath, failed.occupiedPath) }
        ) { item ->
            progress.beforeDeleting(item.progressName)
            when (item) {
                is ListedItem.Unreadable -> IoResult.ItemFailed(item.failureReason)
                is ListedItem.Entry -> {
                    val entryFtpPath = item.locationPath.serverPath
                    if (item.isDirectoryEntry) commands.run(FtpCommand.RMD, commands.leavingTarget(entryFtpPath, outside)) { it.removeDirectory(entryFtpPath) }
                    else commands.run(FtpCommand.DELE) { it.deleteFile(entryFtpPath) }
                }
            }
        }.valueOr { return it }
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
        // 마지막에 지우는 디렉터리 자신도 센다
        override val itemCount = items.size + 1
    }
}

/**
 * 삭제 작업 하나의 진행을 지울 항목 전체([total]) 기준으로 보고한다.
 * 명령을 보내기 전에 보고하므로 마지막 명령 직전에도 100%(작업 끝)를 보고하지 않는다 — 진행 다이얼로그는 100%인 작업을 끝난 작업으로 본다.
 * @param total 작업 전체에서 지울 항목 수(디렉터리 대상 자신 포함)
 */
private class DeletionProgress(private val total: Int, private val onProgress: (ProgressPhase) -> Unit) {
    private var processed = 0

    /** 보고가 취소를 확인하므로 명령마다 취소가 듣는다. */
    fun beforeDeleting(name: String) {
        onProgress(ProgressPhase.Counted(processed, total, name))
        processed++
    }
}
