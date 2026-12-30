package com.todokanai.composepracticenew

import com.todokanai.composepracticenew.model.DirectoryListing
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.ListingFailureReason
import com.todokanai.composepracticenew.model.ListingRequest
import org.junit.Assert.assertEquals
import org.junit.Test

class DirectoryListingFailureReasonTest {

    @Test
    fun `연결이 끊긴 실패는 연결 끊김이다`() {
        assertEquals(ListingFailureReason.CONNECTION_LOST, reasonOf(IoResult.ConnectionLost(FailureReason.IoFailed("끊김"))))
    }

    @Test
    fun `저장소가 거부한 실패는 읽을 수 없음이다`() {
        assertEquals(ListingFailureReason.UNREADABLE, reasonOf(IoResult.ItemFailed(FailureReason.IoFailed("550"))))
    }

    @Test
    fun `저장소가 돌려준 실패가 없으면 예상하지 못한 오류다`() {
        assertEquals(ListingFailureReason.UNEXPECTED, reasonOf(null))
    }

    private fun reasonOf(failure: IoResult.Failure?): ListingFailureReason =
        DirectoryListing.Failed(ListingRequest("/a", 1L), failure).reason
}
