package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.ArchiveEntry
import com.todokanai.composepracticenew.model.ArchiveEntryKey
import com.todokanai.composepracticenew.model.ArchiveFolder

/** 항목의 위치는 압축 해제([ExtractionRoot.targetOf])와 같은 판정([extractionSegmentsOf])으로 정한다 — 내용 보기와 압축 해제가 어긋나지 않도록. 재귀하지 않는다 — 깊이 중첩된 경로에서 스택이 넘치지 않도록. */
internal fun archiveTreeOf(entries: List<ArchiveEntryInfo>): ArchiveFolder {
    val root = FolderNode(name = "", lastModifiedMillis = null)
    // 만든 순서 — 하위 폴더는 항상 상위 폴더보다 뒤에 만들어지므로, 거꾸로 변환하면 하위가 먼저 끝난다
    val created = mutableListOf(root)
    entries.forEachIndexed { index, entry ->
        val key = ArchiveEntryKey.Item(index)
        val segments = extractionSegmentsOf(entry.path)
        if (segments == null) {
            root.items += Item.Leaf(ArchiveEntry.UnsafePath(entry.path, entry.sizeBytes, entry.lastModifiedMillis, key))
            return@forEachIndexed
        }
        val parent = segments.dropLast(1).fold(root) { folder, name -> folder.childFolder(name, created) }
        val name = segments.last()
        when (entry.kind) {
            ArchiveEntryKind.FOLDER -> parent.childFolder(name, created).apply { lastModifiedMillis = entry.lastModifiedMillis ?: lastModifiedMillis }
            ArchiveEntryKind.FILE -> parent.items += Item.Leaf(ArchiveEntry.File(name, entry.sizeBytes, entry.lastModifiedMillis, entry.isEncrypted, key))
            ArchiveEntryKind.LINK -> parent.items += Item.Leaf(ArchiveEntry.Link(name, entry.sizeBytes, entry.lastModifiedMillis, key))
        }
    }
    for (node in created.asReversed()) node.result = ArchiveFolder(node.items.map(Item::toEntry))
    return checkNotNull(root.result)
}

private class FolderNode(val name: String, var lastModifiedMillis: Long?) {
    val items = mutableListOf<Item>()

    /** 이름별 바로 아래 폴더 — 같은 이름의 폴더를 합친다. */
    private val folders = HashMap<String, FolderNode>()

    var result: ArchiveFolder? = null

    fun childFolder(name: String, created: MutableList<FolderNode>): FolderNode =
        folders.getOrPut(name) {
            FolderNode(name, lastModifiedMillis = null).also {
                items += Item.Sub(it)
                created += it
            }
        }
}

private sealed interface Item {
    fun toEntry(): ArchiveEntry

    class Leaf(val entry: ArchiveEntry) : Item {
        override fun toEntry(): ArchiveEntry = entry
    }

    class Sub(val node: FolderNode) : Item {
        override fun toEntry(): ArchiveEntry = ArchiveEntry.Folder(
            node.name,
            node.lastModifiedMillis,
            checkNotNull(node.result) { "하위 폴더가 먼저 변환되지 않았다" },
            ArchiveEntryKey.Folder(node.name)
        )
    }
}
