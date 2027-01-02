package com.todokanai.composepracticenew.compose.holder

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.stringResource
import com.todokanai.composepracticenew.R
import com.todokanai.composepracticenew.ui.model.ChildCountInfo
import com.todokanai.composepracticenew.ui.model.FileHolderItem
import com.todokanai.composepracticenew.ui.model.FileType

@Composable
fun FileHolder(
    modifier: Modifier,
    file: FileHolderItem,
    isSelected: Boolean,
    typeIcons: Map<FileType, Painter>,
    childCount: ChildCountInfo?,
    onClick: () -> Unit
) {
    SelectableFileRow(
        modifier = modifier,
        isSelected = isSelected,
        clickEnabled = true,
        onClick = onClick,
        amount = amountText(file, childCount)
    ) {
        FileIconAndName(item = file, typeIcons = typeIcons) {
            FileRowSubtitle(text = file.lastModified)
        }
    }
}

@Composable
private fun amountText(file: FileHolderItem, childCount: ChildCountInfo?): String? = when (childCount) {
    null -> file.size
    ChildCountInfo.Loading -> null
    is ChildCountInfo.Known -> stringResource(R.string.child_count, childCount.count)
    is ChildCountInfo.Failed -> stringResource(R.string.read_failed)
}
