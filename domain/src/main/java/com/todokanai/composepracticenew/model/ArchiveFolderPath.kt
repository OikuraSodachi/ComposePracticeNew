package com.todokanai.composepracticenew.model

/**
 * 압축 파일 안의 폴더 위치. 그 폴더가 압축 파일에 있는지는 보장하지 않는다.
 * @param names 루트부터 그 폴더까지의 폴더 이름들. 비었으면 루트
 */
@JvmInline
value class ArchiveFolderPath(val names: List<String>) {

    val isRoot: Boolean get() = names.isEmpty()

    fun child(name: String): ArchiveFolderPath = ArchiveFolderPath(names + name)

    fun isSameOrInside(folder: ArchiveFolderPath): Boolean =
        names.size >= folder.names.size && names.subList(0, folder.names.size) == folder.names

    companion object {
        val ROOT = ArchiveFolderPath(emptyList())
    }
}
