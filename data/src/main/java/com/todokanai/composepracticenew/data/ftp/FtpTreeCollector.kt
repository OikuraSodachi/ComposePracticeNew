package com.todokanai.composepracticenew.data.ftp

import com.todokanai.composepracticenew.data.progress.PreparationProgressReporter
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.valueOr

private class DirectoryVisit(val listed: IdentifiedListing, val identity: String?) {
    val remaining: Iterator<ListedItem> = listed.items.iterator()
}

/** 받은 항목은 수집이 끝날 때까지 메모리에 남으므로, 받은 만큼이 수집이 쓰는 메모리다. 세지 않는 메모리가 있다 — 들어가 있는 디렉터리마다 그 목록의 식별값([IdentifiedListing.identities])이 남지만 더하지 않는다. 지원: 짧은 `unique`(장치 번호·inode 등 수십 자)를 보내는 서버. RFC 3659의 `unique`에는 길이 상한이 없어, 아주 긴 값을 보내는 서버에서는 깊이마다 쌓여 상한에 이르기 전에 메모리가 바닥날 수 있다. */
private class TreeMemoryBudget(private val limitBytes: Long) {
    private var usedBytes = 0L

    /** [admit]이 상한을 넘기면 수집이 끝나므로 음수가 되지 않는다. */
    val remainingBytes: Long get() = limitBytes - usedBytes

    fun admit(items: List<ListedItem>): Boolean {
        usedBytes += items.sumOf(::estimatedBytes)
        return usedBytes <= limitBytes
    }

    /**
     * 문자당 2바이트(UTF-16)로 세면 ASCII만인 문자열은 실제로 그 절반이므로, 어느 문자로 된 경로든 항목 자체의 실제 메모리가 추정치를 넘지 않는다(식별값은 세지 않는다 — [TreeMemoryBudget]). 해석하지 못한 줄의 디렉터리 경로는 그 디렉터리 항목과 같은 문자열을 가리키므로 세지 않는다.
     */
    private fun estimatedBytes(item: ListedItem): Long = ENTRY_OVERHEAD_BYTES + 2L * when (item) {
        is ListedItem.Entry -> item.entry.path.length + item.entry.name.length
        is ListedItem.Unreadable -> item.line.length
    }

    private companion object {
        /** 항목·문자열·크기 객체의 헤더와 필드, 목록의 참조를 센 값이다. JVM에서 경로 79자인 ASCII 항목 10만 개가 항목당 약 269바이트였다(문자 데이터 약 100바이트를 빼면 약 165바이트). */
        const val ENTRY_OVERHEAD_BYTES = 170L
    }
}

class FtpTreeCollector internal constructor(
    private val listing: FtpListingReader,
    private val treeMemoryLimitBytes: Long
) {

    init {
        // 0 이하는 상한이 아니다 — 어떤 목록도 받을 수 없어 빈 시작 폴더 말고는 모두 실패한다
        require(treeMemoryLimitBytes > 0) { "treeMemoryLimitBytes must be positive: $treeMemoryLimitBytes" }
    }

    /** 끝나는지를 목록의 정확성에 맡기지 않는다 — 서버가 무엇을 보여주든(디렉터리로 보고된 링크, 서버 오류) 받은 목록의 추정 메모리가 [treeMemoryLimitBytes]를 넘으면 멈춘다([TreeMemoryBudget]). 방문한 디렉터리도 모두 받은 항목이므로 이 상한이 방문 수(목록 조회 횟수)도 막는다(#257). 순환과 큰 트리를 구분할 수 없어 시간 상한을 두지 않으므로, 받은 항목마다 [preparation]에 알려 진행을 보이고 그 보고에서 취소를 받는다(#284). 지원: 받은 목록의 추정 메모리가 상한 안인 트리 — 넘는 트리는 일부만 처리하지 않고 실패로 알린다. 순환 감지는 같은 대상에 어느 경로로든 같은 식별값을 주는 서버(RFC 3659 §7.5.2)만 지원한다 — 경로마다 다른 값을 주는 서버의 순환은 큰 트리와 구분할 수 없어 상한·경로 한도의 실패로 끝난다. 알려진 한계: 서버가 목록에서 숨긴 항목([FtpListingReader.identifiedListing])은 트리에서도 빠지지만 수집은 성공으로 끝난다. */
    internal suspend fun collectRemoteTree(remoteDirPath: FtpUri, preparation: PreparationProgressReporter): IoResult<List<ListedItem>> {
        val result = mutableListOf<ListedItem>()
        val budget = TreeMemoryBudget(treeMemoryLimitBytes)
        // 거쳐 온 디렉터리의 식별값 — 이미 있는 값이면 내려가지 않으므로 같은 값이 두 번 들어가지 않아, 그 디렉터리를 나올 때 빼도 된다
        val ancestorIdentities = HashSet<String>()
        // 들어가 있는 하위 디렉터리 중 식별값을 모르는 것의 수(시작 디렉터리 제외) — 순환은 지금 경로 위에서만 일어나므로,
        // 0보다 크면 지금 경로가 순환하는지 식별값으로 판별할 수 없다. 끝낸 형제 디렉터리는 순환이 아니었으므로 세지 않는다
        var unidentifiedOnPath = 0
        // 깊이는 경로 한도까지 수천 단계가 될 수 있어 재귀 대신 쌓아 둔다 — 스레드 스택 깊이에 기대지 않는다.
        val pending = ArrayDeque<DirectoryVisit>()
        pending.addLast(enterDirectory(remoteDirPath, identity = null, budget, cycleUndecidable = false).valueOr { return it })
        while (pending.isNotEmpty()) {
            val visit = pending.last()
            if (!visit.remaining.hasNext()) {
                pending.removeLast()
                // 스택이 비었으면 방금 나온 것은 시작 디렉터리다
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

    /** 목록을 받는 동안에도 남은 상한을 넘으면 받기를 멈춘다([ListingLimit]) — 끝까지 받은 뒤에만 세면 목록 하나가 상한을 넘겨도 막지 못한다. */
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

    /** 경로가 [PATH_MAX_BYTES]에 이르면 식별값과 무관하게 멈춘다 — 그보다 깊은 항목은 내려받아도 로컬에 만들 수 없다. */
    private fun descentRefusal(path: FtpUri, identity: String?, ancestorIdentities: Set<String>, cycleUndecidable: Boolean): IoResult.ItemFailed? = when {
        identity != null && identity in ancestorIdentities -> cycleRefusal(path)
        exceedsPathMax(path) -> IoResult.ItemFailed(FailureReason.PathTooLong(path.serverPath, PATH_MAX_BYTES, cycleUndecidable))
        else -> null
    }

    /**
     * 한도는 Android 파일 이름 인코딩(UTF-8) 기준이다.
     */
    private fun exceedsPathMax(path: FtpUri): Boolean = path.serverPath.toByteArray(Charsets.UTF_8).size >= PATH_MAX_BYTES

    companion object {
        /** 트리 수집이 내려갈 수 있는 경로 길이의 한도(바이트, 끝의 NUL 포함). Linux(Android)의 PATH_MAX다. */
        private const val PATH_MAX_BYTES = 4096
        /**
         * 트리 수집 하나가 받은 목록에 쓸 수 있는 메모리의 추정 상한(바이트, [TreeMemoryBudget]). 받은 항목은 수집이 끝날 때까지 메모리에 남는다.
         * 흔한 앱 힙(약 256MB, 기기마다 다름)의 일부로, 경로 80자인 항목이면 약 9만 개, 경로가 [PATH_MAX_BYTES]에 이르는 항목이면 약 4천 개다.
         */
        internal const val TREE_MEMORY_LIMIT_BYTES = 32L * 1024 * 1024
    }
}
