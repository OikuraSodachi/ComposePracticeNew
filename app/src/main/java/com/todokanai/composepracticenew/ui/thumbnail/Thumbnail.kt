package com.todokanai.composepracticenew.ui.thumbnail

import coil.ComponentRegistry
import coil.map.Mapper
import coil.request.Options
import kotlinx.coroutines.CoroutineDispatcher
import java.io.File

sealed interface Thumbnail {

    data class Image(val path: String) : Thumbnail

    data class Video(val path: String, val lastModifiedMillis: Long) : Thumbnail
}

class ImageThumbnailMapper : Mapper<Thumbnail.Image, File> {
    override fun map(data: Thumbnail.Image, options: Options): File = File(data.path)
}

fun ComponentRegistry.Builder.addThumbnailComponents(ioDispatcher: CoroutineDispatcher): ComponentRegistry.Builder =
    add(ImageThumbnailMapper())
        .add(VideoThumbnailFetcher.Factory(ioDispatcher))
        .add(VideoThumbnailKeyer())
