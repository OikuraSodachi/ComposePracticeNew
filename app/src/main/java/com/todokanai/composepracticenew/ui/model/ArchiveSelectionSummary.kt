package com.todokanai.composepracticenew.ui.model

import com.todokanai.composepracticenew.model.ArchiveEntry
import com.todokanai.composepracticenew.model.FileNameParts
import com.todokanai.composepracticenew.tools.independent.readableFileSize_td
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.text.DateFormat

/** 압축 파일 안 위치를 보일 때 압축 파일 이름과 폴더 이름들 사이에 넣는 표시 전용 구분 표시. 압축 파일 안 경로의 구분자가 아니다. */
const val ARCHIVE_FOLDER_SEPARATOR = " › "

/**
 * 압축 파일 내용 보기에서 고른 항목들의 정보 다이얼로그 요약을 읽어 둔 목록으로 만든다. 압축 파일을 다시 읽지 않아, 화면에 보이는 목록과 같은 시점의 값이다.
 * 크기는 그 아래 모든 항목을 훑어야 해 여기서 구하지 않는다 — 계산 중 상태로 두고, [archiveSizeInfoOf]로 구해 채운다.
 * @param entries 고른 항목들(지금 폴더 안)
 * @param archiveName 압축 파일 이름
 * @param folderNames 지금 폴더(루트부터의 이름들)
 * @return 항목이 하나면 [SelectionSummary.Single], 아니면 [SelectionSummary.Multiple]. 크기는 [SizeInfo.Loading]이고 나머지는 정해진 상태다
 */
fun archiveSelectionSummaryOf(entries: List<ArchiveEntry>, archiveName: String, folderNames: List<String>): SelectionSummary {
    val size = SizeInfo.Loading
    val single = entries.singleOrNull() ?: return SelectionSummary.Multiple(count = entries.size, size = size)
    return SelectionSummary.Single(
        name = single.name,
        location = archiveLocationOf(archiveName, folderNames),
        attributes = AttributesInfo.Known(kind = kindOf(single), lastModified = single.lastModifiedMillis?.let(DateFormat.getDateTimeInstance()::format)),
        size = size,
        childCount = childCountOf(single)
    )
}

/** 압축 파일 이름부터 [folderNames]를 차례로 이은 위치 표시. */
private fun archiveLocationOf(archiveName: String, folderNames: List<String>): String =
    (listOf(archiveName) + folderNames).joinToString(separator = ARCHIVE_FOLDER_SEPARATOR)

/**
 * [entries]와 그 아래 모든 항목의 압축 해제 후 크기 합을 구한다. 폴더는 그 아래 모든 항목의 합이다.
 * 항목 수에 비례해 오래 걸릴 수 있어 메인 스레드에서 부르지 않는다. 항목마다 취소를 확인한다.
 * 재귀하지 않는다 — 깊이 중첩된 폴더에서 스택이 넘치지 않도록.
 * @param entries 크기를 더할 항목들
 * @return 정확한 합, 압축 파일이 크기를 알려주지 않은 항목이 있으면 그 수와 함께 하한([SizeInfo.AtLeastUnrecorded]), 합이 Long을 넘으면 [SizeInfo.TooLarge]
 */
suspend fun archiveSizeInfoOf(entries: List<ArchiveEntry>): SizeInfo {
    var bytes = 0L
    var unrecorded = 0
    val pending = ArrayDeque(entries)
    while (pending.isNotEmpty()) {
        currentCoroutineContext().ensureActive()
        when (val entry = pending.removeLast()) {
            is ArchiveEntry.Folder -> pending.addAll(entry.contents.entries)
            is ArchiveEntry.File, is ArchiveEntry.Link, is ArchiveEntry.UnsafePath -> {
                val size = entry.sizeBytes
                when {
                    size == null -> unrecorded++
                    // 압축 파일이 적은 크기는 검증되지 않아 합이 넘칠 수 있다
                    size > Long.MAX_VALUE - bytes -> return SizeInfo.TooLarge
                    else -> bytes += size
                }
            }
        }
    }
    val text = readableFileSize_td(bytes)
    return if (unrecorded == 0) SizeInfo.Exact(text) else SizeInfo.AtLeastUnrecorded(text, unrecorded)
}

/** 압축 파일 항목의 정보 다이얼로그 종류. 파일이면 이름에서 확장자를 나눈다. */
private fun kindOf(entry: ArchiveEntry): ItemKind = when (entry) {
    is ArchiveEntry.Folder -> ItemKind.Folder
    is ArchiveEntry.File -> ItemKind.File(FileNameParts.extensionOf(entry.name))
    is ArchiveEntry.Link -> ItemKind.Link
    is ArchiveEntry.UnsafePath -> ItemKind.UnsafePath
}

/** 폴더면 바로 아래 항목 수, 아니면 null. */
private fun childCountOf(entry: ArchiveEntry): ChildCountInfo? = when (entry) {
    is ArchiveEntry.Folder -> ChildCountInfo.Known(entry.contents.entries.size)
    is ArchiveEntry.File, is ArchiveEntry.Link, is ArchiveEntry.UnsafePath -> null
}
