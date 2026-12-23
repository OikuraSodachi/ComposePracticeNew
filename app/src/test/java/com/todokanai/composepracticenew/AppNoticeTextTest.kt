package com.todokanai.composepracticenew

import com.todokanai.composepracticenew.model.RemoteStorageStoreFailure
import com.todokanai.composepracticenew.model.RemoteStorageWriteAction
import com.todokanai.composepracticenew.ui.model.AppNotice
import com.todokanai.composepracticenew.ui.model.UiText
import com.todokanai.composepracticenew.ui.model.appNoticeTextOf
import org.junit.Assert.assertEquals
import org.junit.Test

class AppNoticeTextTest {

    @Test
    fun `원격 스토리지 저장 실패 알림은 저장 문구와 원인을 함께 보인다`() {
        val notice = AppNotice.RemoteStorageWriteFailed(RemoteStorageWriteAction.SAVE, RemoteStorageStoreFailure.STORAGE_FULL)

        assertEquals(
            UiText.Resource(R.string.toast_remote_storage_save_failed, listOf(UiText.Resource(R.string.remote_storage_store_full))),
            appNoticeTextOf(notice)
        )
    }

    @Test
    fun `원격 스토리지 삭제 실패 알림은 삭제 문구와 원인을 함께 보인다`() {
        val notice = AppNotice.RemoteStorageWriteFailed(RemoteStorageWriteAction.DELETE, RemoteStorageStoreFailure.DISK_IO)

        assertEquals(
            UiText.Resource(R.string.toast_remote_storage_delete_failed, listOf(UiText.Resource(R.string.remote_storage_store_disk_io))),
            appNoticeTextOf(notice)
        )
    }
}
