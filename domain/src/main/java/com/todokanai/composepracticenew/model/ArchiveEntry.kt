package com.todokanai.composepracticenew.model

/** [sizeBytes]는 압축 해제 후 크기다. 링크는 항목에 담긴 내용(링크 대상 등)의 크기다. */
sealed interface ArchiveEntry : SortableEntry {

    val key: ArchiveEntryKey

    /** 폴더 항목이 없는 형식에서 안쪽 항목의 경로로 만든 폴더는 [lastModifiedMillis]가 null이다. */
    data class Folder(override val name: String, override val lastModifiedMillis: Long?, val contents: ArchiveFolder, override val key: ArchiveEntryKey.Folder) : ArchiveEntry {
        override val isDirectory: Boolean get() = true
        override val sizeBytes: Long? get() = null
    }

    data class File(override val name: String, override val sizeBytes: Long?, override val lastModifiedMillis: Long?, val isEncrypted: Boolean, override val key: ArchiveEntryKey.Item) : ArchiveEntry {
        override val isDirectory: Boolean get() = false
    }

    /** 심볼릭·하드 링크 항목. 압축 해제는 링크를 만들지 않고 실패로 알린다. */
    data class Link(override val name: String, override val sizeBytes: Long?, override val lastModifiedMillis: Long?, override val key: ArchiveEntryKey.Item) : ArchiveEntry {
        override val isDirectory: Boolean get() = false
    }

    /**
     * 압축 해제 위치 밖을 가리키는 경로(`..`·절대 경로·루트 자신)의 항목. 압축 해제는 풀지 않고 실패로 알린다. 숨기지 않고 루트에 원래 경로로 보인다.
     * @param name 압축 파일에 적힌 원래 경로
     */
    data class UnsafePath(override val name: String, override val sizeBytes: Long?, override val lastModifiedMillis: Long?, override val key: ArchiveEntryKey.UnsafePath) : ArchiveEntry {
        override val isDirectory: Boolean get() = false
    }
}

/** 한 폴더 안에서만 항목마다 다르고, 한 번 읽은 목록 안에서만 뜻이 있다 — 압축 파일이 바뀌면 같은 키가 다른 항목을 가리킬 수 있다. 키를 쓰는 쪽은 [ArchiveListingId]로 같은 목록인지 확인한다. */
sealed interface ArchiveEntryKey {

    /** 압축 해제 위치 안에 자리가 있는 항목의 키. */
    sealed interface Placed : ArchiveEntryKey

    /**
     * 폴더가 아닌 항목(파일·링크)의 키.
     * @param index 압축 파일 항목 목록에서의 순번(0부터, 담긴 순서)
     */
    data class Item(val index: Int) : Placed

    /** 폴더의 키. 같은 이름의 폴더는 합쳐 있어 한 폴더 안에서 이름마다 하나다. 다른 폴더의 같은 이름 폴더와는 구분하지 않으므로, 폴더 밖에서 쓰는 쪽은 그 폴더의 위치를 따로 갖는다. */
    data class Folder(val name: String) : Placed

    /**
     * [ArchiveEntry.UnsafePath]의 키.
     * @param index [Item.index]와 같은 순번
     */
    data class UnsafePath(val index: Int) : ArchiveEntryKey
}

/** @param entries 압축 파일에 담긴 순서다. 같은 이름의 폴더는 하나로 합쳐 있고, 폴더가 아닌 항목은 이름이 같아도 모두 있다 */
class ArchiveFolder(val entries: List<ArchiveEntry>) {

    fun folderAt(names: List<String>): ArchiveFolder? =
        names.fold(this as ArchiveFolder?) { folder, name -> folder?.childFolder(name) }

    private fun childFolder(name: String): ArchiveFolder? =
        entries.firstNotNullOfOrNull { entry -> (entry as? ArchiveEntry.Folder)?.takeIf { it.name == name }?.contents }
}
