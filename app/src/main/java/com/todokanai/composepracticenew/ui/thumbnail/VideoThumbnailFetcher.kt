package com.todokanai.composepracticenew.ui.thumbnail

import android.graphics.Bitmap
import android.media.ThumbnailUtils
import android.os.CancellationSignal
import android.util.Size
import androidx.core.graphics.drawable.toDrawable
import coil.ImageLoader
import coil.decode.DataSource
import coil.decode.ImageSource
import coil.disk.DiskCache
import coil.fetch.DrawableResult
import coil.fetch.FetchResult
import coil.fetch.Fetcher
import coil.fetch.SourceResult
import coil.key.Keyer
import coil.request.Options
import coil.size.Dimension
import coil.size.pxOrElse
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import coil.size.Size as CoilSize

class VideoThumbnailFetcher(
    private val data: Thumbnail.Video,
    private val options: Options,
    private val diskCache: Lazy<DiskCache?>,
    private val generation: VideoThumbnailGeneration
) : Fetcher {

    override suspend fun fetch(): FetchResult {
        val key = videoThumbnailKey(data, options.size)
        readFromDiskCache(key)?.let { return it }
        val bitmap = generation.generate(data, targetSize())
        writeToDiskCache(key, bitmap)
        return DrawableResult(
            drawable = bitmap.toDrawable(options.context.resources),
            isSampled = isBounded(),
            dataSource = DataSource.DISK
        )
    }

    private fun targetSize(): Size =
        Size(options.size.width.pxOrElse { Int.MAX_VALUE }, options.size.height.pxOrElse { Int.MAX_VALUE })

    private fun isBounded(): Boolean = options.size.width is Dimension.Pixels || options.size.height is Dimension.Pixels

    private fun readFromDiskCache(key: String): SourceResult? {
        if (!options.diskCachePolicy.readEnabled) return null
        val cache = diskCache.value ?: return null
        val snapshot = cache[key] ?: return null
        return SourceResult(
            source = ImageSource(snapshot.data, cache.fileSystem, key, snapshot),
            mimeType = STORED_MIME_TYPE,
            dataSource = DataSource.DISK
        )
    }

    private fun writeToDiskCache(key: String, bitmap: Bitmap) {
        if (!options.diskCachePolicy.writeEnabled) return
        val cache = diskCache.value ?: return
        val editor = cache.edit(key) ?: return
        try {
            val written = cache.fileSystem.write(editor.data) {
                bitmap.compress(Bitmap.CompressFormat.WEBP_LOSSY, WEBP_QUALITY, outputStream())
            }
            if (written) editor.commit() else editor.abort()
        } catch (e: IOException) {
            editor.abort()
        }
    }

    class Factory(ioDispatcher: CoroutineDispatcher) : Fetcher.Factory<Thumbnail.Video> {

        private val generation = VideoThumbnailGeneration(ioDispatcher)

        override fun create(data: Thumbnail.Video, options: Options, imageLoader: ImageLoader): Fetcher =
            VideoThumbnailFetcher(data, options, lazy { imageLoader.diskCache }, generation)
    }

    private companion object {
        const val STORED_MIME_TYPE = "image/webp"

        const val WEBP_QUALITY = 80
    }
}

class VideoThumbnailGeneration(private val ioDispatcher: CoroutineDispatcher) {

    private val permits = Semaphore(MAX_PARALLELISM)

    private val failures: MutableSet<String> = ConcurrentHashMap.newKeySet()

    suspend fun generate(video: Thumbnail.Video, size: Size): Bitmap {
        val failureKey = "${video.path}:${video.lastModifiedMillis}"
        if (failureKey in failures) throw IOException("이전에 썸네일을 만들지 못한 동영상: ${video.path}")
        return permits.withPermit {
            try {
                withContext(ioDispatcher) { createCancellable(File(video.path), size) }
            } catch (e: IOException) {
                currentCoroutineContext().ensureActive()
                failures += failureKey
                throw e
            }
        }
    }

    private suspend fun createCancellable(file: File, size: Size): Bitmap = coroutineScope {
        val signal = CancellationSignal()
        val watcher = launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                awaitCancellation()
            } finally {
                signal.cancel()
            }
        }
        try {
            ThumbnailUtils.createVideoThumbnail(file, size, signal)
        } finally {
            watcher.cancel()
        }
    }

    private companion object {
        const val MAX_PARALLELISM = 4
    }
}

class VideoThumbnailKeyer : Keyer<Thumbnail.Video> {
    override fun key(data: Thumbnail.Video, options: Options): String = videoThumbnailKey(data, options.size)
}

internal fun videoThumbnailKey(data: Thumbnail.Video, size: CoilSize): String =
    "video:${data.path}:${data.lastModifiedMillis}:${size.width}x${size.height}"
