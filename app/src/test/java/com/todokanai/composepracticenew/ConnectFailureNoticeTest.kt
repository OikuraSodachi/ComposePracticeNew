package com.todokanai.composepracticenew

import com.todokanai.composepracticenew.model.ConnectFailureAlert
import com.todokanai.composepracticenew.model.ConnectFailureReason
import com.todokanai.composepracticenew.repository.ConnectFailureAlertReporter
import com.todokanai.composepracticenew.ui.model.ConnectFailureDialog
import com.todokanai.composepracticenew.usecase.ConnectFailureReportUseCase
import com.todokanai.composepracticenew.viewmodel.ConnectFailureNotice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ConnectFailureNoticeTest {

    private val reporter = RecordingConnectFailureAlerts()
    private val notice = ConnectFailureNotice(ConnectFailureReportUseCase(reporter))

    @Test
    fun `접속 실패는 다이얼로그 없이 알림함에 맡긴다`() {
        notice.report(ConnectFailureReason.ConnectionFailed)

        assertEquals(listOf(ConnectFailureAlert.ConnectionFailed), reporter.reported)
        assertNull(notice.dialog.value)
    }

    @Test
    fun `원인을 아는 접속 실패는 그 원인의 알림으로 알림함에 맡긴다`() {
        notice.report(ConnectFailureReason.TimedOut)
        notice.report(ConnectFailureReason.HostNotFound)
        notice.report(ConnectFailureReason.Unreachable)
        notice.report(ConnectFailureReason.ServiceUnavailable("421 Busy"))
        notice.report(ConnectFailureReason.LoginRefused("530 Too many users"))

        val expected = listOf(ConnectFailureAlert.TimedOut, ConnectFailureAlert.HostNotFound, ConnectFailureAlert.Unreachable, ConnectFailureAlert.ServiceUnavailable("421 Busy"), ConnectFailureAlert.LoginRefused("530 Too many users"))
        assertEquals(expected, reporter.reported)
        assertNull(notice.dialog.value)
    }

    @Test
    fun `목록을 읽을 수 없는 서버는 알림함에 맡기지 않고 닫을 때까지 다이얼로그 상태로 남는다`() {
        assertDialogUntilDismissed(ConnectFailureReason.ListingFormatUnknown, ConnectFailureDialog.UnreadableServer)
    }

    @Test
    fun `바이너리 전송을 거부한 서버는 알림함에 맡기지 않고 닫을 때까지 다이얼로그 상태로 남는다`() {
        assertDialogUntilDismissed(ConnectFailureReason.BinaryTypeRefused("504 No"), ConnectFailureDialog.BinaryTypeRefused("504 No"))
    }

    @Test
    fun `범위 밖 포트는 알림함에 맡기지 않고 닫을 때까지 다이얼로그 상태로 남는다`() {
        assertDialogUntilDismissed(ConnectFailureReason.InvalidPort, ConnectFailureDialog.InvalidPort)
    }

    @Test
    fun `적을 수 없는 로그인 정보는 알림함에 맡기지 않고 닫을 때까지 다이얼로그 상태로 남는다`() {
        assertDialogUntilDismissed(ConnectFailureReason.CredentialsUnencodable, ConnectFailureDialog.CredentialsUnencodable)
    }

    @Test
    fun `다이얼로그를 닫기 전에 다시 실패하면 마지막 실패의 다이얼로그로 바뀐다`() {
        notice.report(ConnectFailureReason.InvalidPort)
        notice.report(ConnectFailureReason.BinaryTypeRefused("504 No"))

        assertEquals(ConnectFailureDialog.BinaryTypeRefused("504 No"), notice.dialog.value)
    }

    private fun assertDialogUntilDismissed(reason: ConnectFailureReason, expected: ConnectFailureDialog) {
        notice.report(reason)

        assertEquals(expected, notice.dialog.value)
        assertEquals(emptyList<ConnectFailureAlert>(), reporter.reported)

        notice.dismissDialog()

        assertNull(notice.dialog.value)
    }

    private class RecordingConnectFailureAlerts : ConnectFailureAlertReporter {
        val reported = mutableListOf<ConnectFailureAlert>()

        override fun report(alert: ConnectFailureAlert) {
            reported += alert
        }
    }
}
