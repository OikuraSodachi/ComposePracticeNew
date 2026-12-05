package com.todokanai.composepracticenew.datasource

/** [path]의 목록 정보. '/'로 끝나면 폴더다. */
internal fun entryInfo(path: String) = entryInfo(path, if (path.endsWith('/')) ArchiveEntryKind.FOLDER else ArchiveEntryKind.FILE)

/** 종류가 [kind]인 [path]의 목록 정보. */
internal fun entryInfo(path: String, kind: ArchiveEntryKind) = ArchiveEntryInfo(path, kind, size = 1, lastModifiedMillis = 0, isEncrypted = false)

/** 지우기 단계. */
internal fun removeStep(vararg names: String) = ZipEditStep.Remove(names.toList())
