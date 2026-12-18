package com.todokanai.composepracticenew.datasource

internal fun entryInfo(path: String) = entryInfo(path, if (path.endsWith('/')) ArchiveEntryKind.FOLDER else ArchiveEntryKind.FILE)

internal fun entryInfo(path: String, kind: ArchiveEntryKind) = ArchiveEntryInfo(path, kind, sizeBytes = 1, lastModifiedMillis = 0, isEncrypted = false)

internal fun removeStep(vararg names: String) = ZipEditStep.Remove(names.toList())
