package com.todokanai.composepracticenew.compose.holder

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.stringResource
import com.todokanai.composepracticenew.R
import com.todokanai.composepracticenew.ui.model.ArchiveEntryRow
import com.todokanai.composepracticenew.ui.model.ArchiveEntryRowKind
import com.todokanai.composepracticenew.ui.model.FileType

/**
 * 압축 파일 안의 항목은 저장소 경로가 없어 파일 목록 행([FileHolder])의 모델(경로로 썸네일을 불러오는 FileHolderItem)을 쓰지 않는다.
 */
@Composable
fun ArchiveEntryHolder(
    modifier: Modifier,
    row: ArchiveEntryRow,
    isSelected: Boolean,
    clickEnabled: Boolean,
    typeIcons: Map<FileType, Painter>,
    onClick: () -> Unit
) {
    SelectableFileRow(
        modifier = modifier,
        isSelected = isSelected,
        clickEnabled = clickEnabled,
        onClick = onClick,
        amount = row.size
    ) {
        FileIconAndName(name = row.name, icon = typeIcons.getValue(row.fileType), thumbnail = null, isHidden = row.isHidden) {
            FileRowSubtitle(text = subtitleOf(row))
        }
    }
}

@Composable
private fun subtitleOf(row: ArchiveEntryRow): String {
    val mark = markRes(row.kind)?.let { stringResource(it) } ?: return row.lastModified
    return if (row.lastModified.isEmpty()) mark else "$mark · ${row.lastModified}"
}

@StringRes
private fun markRes(kind: ArchiveEntryRowKind): Int? = when (kind) {
    ArchiveEntryRowKind.FOLDER, ArchiveEntryRowKind.FILE -> null
    ArchiveEntryRowKind.ENCRYPTED_FILE -> R.string.archive_entry_encrypted
    ArchiveEntryRowKind.LINK -> R.string.archive_entry_link
    ArchiveEntryRowKind.UNSAFE_PATH -> R.string.archive_entry_unsafe_path
}
