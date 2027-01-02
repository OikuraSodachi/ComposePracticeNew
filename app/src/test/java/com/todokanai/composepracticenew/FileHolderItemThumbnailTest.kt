package com.todokanai.composepracticenew

import com.todokanai.composepracticenew.ui.model.FileHolderItem
import com.todokanai.composepracticenew.ui.model.StorageKind
import com.todokanai.composepracticenew.ui.thumbnail.Thumbnail
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FileHolderItemThumbnailTest {

    @Test
    fun `로컬 이미지는 경로로 이미지 썸네일을 요청한다`() {
        assertEquals(Thumbnail.Image("/d/photo.jpg"), item("/d/photo.jpg", storage = StorageKind.LOCAL).thumbnail)
    }

    @Test
    fun `로컬 동영상은 경로와 수정 시각으로 동영상 썸네일을 요청한다`() {
        assertEquals(Thumbnail.Video("/d/clip.mp4", 42L), item("/d/clip.mp4", storage = StorageKind.LOCAL).thumbnail)
    }

    @Test
    fun `원격 이미지와 동영상은 썸네일이 없다`() {
        assertNull(item("/d/photo.jpg", storage = StorageKind.REMOTE).thumbnail)
        assertNull(item("/d/clip.mp4", storage = StorageKind.REMOTE).thumbnail)
    }

    @Test
    fun `이미지와 동영상이 아닌 종류는 썸네일이 없다`() {
        assertNull(item("/d/notes.txt", storage = StorageKind.LOCAL).thumbnail)
        assertNull(item("/d/clip.mp4", storage = StorageKind.LOCAL, isDirectory = true).thumbnail)
    }

    private fun item(path: String, storage: StorageKind, isDirectory: Boolean = false) = FileHolderItem(
        path = path,
        isDirectory = isDirectory,
        name = path.substringAfterLast('/'),
        size = null,
        lastModified = "",
        sizeBytes = null,
        lastModifiedMillis = 42L,
        storage = storage
    )
}
