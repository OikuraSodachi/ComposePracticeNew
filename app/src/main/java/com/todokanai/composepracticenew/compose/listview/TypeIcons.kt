package com.todokanai.composepracticenew.compose.listview

import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.painterResource
import com.todokanai.composepracticenew.R
import com.todokanai.composepracticenew.ui.model.FileType

@DrawableRes
private fun FileType.iconRes(): Int = when (this) {
    FileType.Folder -> R.drawable.ic_baseline_folder_24
    FileType.Image -> R.drawable.ic_file_image
    FileType.Video -> R.drawable.ic_file_video
    FileType.Audio -> R.drawable.ic_file_audio
    FileType.Document -> R.drawable.ic_file_document
    FileType.Pdf -> R.drawable.ic_pdf
    FileType.Archive -> R.drawable.ic_file_archive
    FileType.Apk -> R.drawable.ic_file_apk
    FileType.Other -> R.drawable.ic_baseline_insert_drive_file_24
}

@Composable
fun rememberTypeIcons(): Map<FileType, Painter> {
    val typePainters = FileType.entries.map { painterResource(it.iconRes()) }
    return remember(*typePainters.toTypedArray()) { FileType.entries.zip(typePainters).toMap() }
}
