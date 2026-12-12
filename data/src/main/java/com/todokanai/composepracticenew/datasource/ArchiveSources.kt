package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.FailedItem
import java.io.File

internal class CollectedArchiveSources(val entries: List<ArchiveSource>, val skipped: List<FailedItem>)

/** 압축과 압축 파일에 추가가 같은 규칙으로 모으도록 한 곳에 둔다. */
internal fun collectArchiveSources(targetFiles: Collection<String>): CollectedArchiveSources {
    val entries = mutableListOf<ArchiveSource>()
    val skipped = mutableListOf<FailedItem>()
    // 위에서 아래로 순회하므로 폴더 항목이 항상 그 하위 항목보다 먼저 온다
    targetFiles.map(::File).forEach { root ->
        root.localTreeTopDown().forEach { entry ->
            when (entry.kind) {
                LocalTreeEntryKind.LINK -> skipped += unsupportedLinkUnder(root, entry.file)
                LocalTreeEntryKind.UNLISTED_DIRECTORY -> skipped += unlistedFolderUnder(root, entry.file)
                LocalTreeEntryKind.DIRECTORY, LocalTreeEntryKind.FILE -> entries += sourceOf(root, entry)
            }
        }
    }
    return CollectedArchiveSources(entries, skipped)
}

/**
 * 압축 파일에 넣는 트리 항목(나열한 폴더, 파일)을 아카이브 항목으로 만든다. 폴더인지와 파일 크기는 여기서 한 번만 정한다 — 진행 합계와 형식별 쓰기가 같은 값을 쓰도록.
 * @param root 사용자가 선택한 대상(파일 또는 폴더)
 * @param entry [root] 자신 또는 그 하위 항목
 * @return 폴더면 [ArchiveSource.Folder], 아니면 지금 크기를 담은 [ArchiveSource.Regular]
 */
private fun sourceOf(root: File, entry: LocalTreeEntry): ArchiveSource {
    val file = entry.file
    val name = entryNameOf(root, file)
    return if (entry.kind == LocalTreeEntryKind.DIRECTORY) ArchiveSource.Folder(name) else ArchiveSource.Regular(name, file, file.length())
}

private fun entryNameOf(root: File, file: File): String {
    // 부모가 없는 경우는 파일시스템 루트를 선택한 것뿐이므로 루트 자신을 기준으로 한다
    val base = root.absoluteFile.parentFile ?: root.absoluteFile
    return base.slashRelativePathOf(file.absoluteFile)
}
