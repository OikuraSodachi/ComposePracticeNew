package com.todokanai.composepracticenew.ui.model

import android.os.Parcelable
import androidx.compose.runtime.Immutable
import com.todokanai.composepracticenew.model.FileHolderItem as DomainFileHolderItem
import com.todokanai.composepracticenew.model.FileNameParts
import com.todokanai.composepracticenew.tools.independent.readableFileSize_td
import com.todokanai.composepracticenew.ui.thumbnail.Thumbnail
import kotlinx.parcelize.IgnoredOnParcel
import kotlinx.parcelize.Parcelize
import java.text.DateFormat

@Immutable
@Parcelize
data class FileHolderItem(
    val path: String,
    val isDirectory: Boolean,
    val name: String,
    val size: String,
    val lastModified: String,
    val sizeBytes: Long?,
    val lastModifiedMillis: Long,
    val storage: StorageKind = StorageKind.REMOTE
) : Parcelable {

    @IgnoredOnParcel
    val fileType: FileType = FileType.of(name, isDirectory)

    @IgnoredOnParcel
    val isHidden: Boolean = FileNameParts.isHidden(name)

    @IgnoredOnParcel
    val thumbnail: Thumbnail? = when (storage) {
        StorageKind.LOCAL -> localThumbnail()
        StorageKind.REMOTE -> null
    }

    private fun localThumbnail(): Thumbnail? = when (fileType) {
        FileType.Image -> Thumbnail.Image(path)
        FileType.Video -> Thumbnail.Video(path, lastModifiedMillis)
        FileType.Folder, FileType.Audio, FileType.Document, FileType.Pdf, FileType.Archive, FileType.Apk, FileType.Other -> null
    }

    companion object {
        fun fromList(domains: List<DomainFileHolderItem>, storage: StorageKind): List<FileHolderItem> {
            val dateFormat = DateFormat.getDateTimeInstance()
            return domains.map { from(it, storage, dateFormat) }
        }

        private fun from(
            domain: DomainFileHolderItem,
            storage: StorageKind,
            dateFormat: DateFormat
        ) = FileHolderItem(
            path = domain.path,
            isDirectory = domain.isDirectory,
            name = domain.name,
            size = domain.sizeBytes?.let(::readableFileSize_td) ?: "",
            lastModified = dateFormat.format(domain.lastModifiedMillis),
            sizeBytes = domain.sizeBytes,
            lastModifiedMillis = domain.lastModifiedMillis,
            storage = storage
        )
    }

    fun toDomain() = DomainFileHolderItem(
        path = path,
        isDirectory = isDirectory,
        name = name,
        sizeBytes = sizeBytes,
        lastModifiedMillis = lastModifiedMillis
    )
}
