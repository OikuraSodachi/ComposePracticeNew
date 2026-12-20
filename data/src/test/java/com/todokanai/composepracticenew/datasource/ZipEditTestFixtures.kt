package com.todokanai.composepracticenew.datasource

internal fun entryInfo(path: String) = entryInfo(path, if (path.endsWith('/')) ArchiveEntryKind.FOLDER else ArchiveEntryKind.FILE)

internal fun entryInfo(path: String, kind: ArchiveEntryKind) = ArchiveEntryInfo(path, kind, sizeBytes = 1, lastModifiedMillis = 0, isEncrypted = false)

internal fun ZipEditPlan.changesOf(paths: List<String>): Map<String, String?> {
    require(paths.distinct().size == paths.size) { "이름이 같은 항목은 이름으로 구별할 수 없다: $paths" }
    return paths.zip(edits).filter { (_, edit) -> edit != ZipEntryEdit.Keep }.associate { (path, edit) -> path to (edit as? ZipEntryEdit.Rename)?.path }
}
