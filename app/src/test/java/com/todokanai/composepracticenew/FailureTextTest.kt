package com.todokanai.composepracticenew

import com.todokanai.composepracticenew.ui.model.noticeTextOf
import com.todokanai.composepracticenew.model.ListingRefusal
import com.todokanai.composepracticenew.model.NoticeMessage
import com.todokanai.composepracticenew.model.FailedItem
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.FileOperationType
import com.todokanai.composepracticenew.model.FileSystemRefusal
import com.todokanai.composepracticenew.model.InstantOperation
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.OperationKind
import com.todokanai.composepracticenew.model.RemoteStep
import com.todokanai.composepracticenew.ui.model.UiText
import com.todokanai.composepracticenew.ui.model.failureReasonTextOf
import com.todokanai.composepracticenew.ui.model.failureTextOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FailureTextTest {

    private val denied = FailureReason.IoFailed("권한 없음")

    private val rename = OperationKind.Instant(InstantOperation.RENAME, "b.txt")

    private val makeFolder = OperationKind.Instant(InstantOperation.MAKE_FOLDER, "new")

    private val deleteHeading = UiText.Resource(R.string.failure_partial_heading_delete)

    @Test
    fun `서버 응답이 있는 전송 실패는 원인과 응답을 함께 보인다`() {
        assertEquals(
            UiText.Resource(R.string.failure_with_server_reply, listOf(UiText.Raw("Broken pipe"), "552 Quota exceeded")),
            failureTextOf(IoResult.ItemFailed(FailureReason.TransferFailed("Broken pipe", "552 Quota exceeded")), null)
        )
    }

    @Test
    fun `열지 못한 폴더는 이름과 이유를 함께 보인다`() {
        val denied = IoResult.ItemFailed(FailureReason.FolderNotListed(ListingRefusal.ACCESS_DENIED))

        assertEquals(
            UiText.Resource(R.string.notice_folder_unreadable, listOf("music", UiText.Resource(R.string.failure_listing_access_denied))),
            noticeTextOf(NoticeMessage.FolderUnreadable("music", denied))
        )
    }

    @Test
    fun `원인을 모르는 항목 실패는 문구가 없다`() {
        assertNull(failureTextOf(IoResult.ItemFailed(FailureReason.Unknown), OperationKind.Tracked(FileOperationType.COPY)))
    }

    @Test
    fun `항목 실패는 원인 문구만 보인다`() {
        assertEquals(UiText.Raw("권한 없음"), failureTextOf(IoResult.ItemFailed(denied), OperationKind.Tracked(FileOperationType.COPY)))
    }

    @Test
    fun `읽지 못한 목록 줄은 원인마다 다른 문구와 받은 줄을 보인다`() {
        assertEquals(withReceivedLine(R.string.failure_unreadable_listing_entry, "?"), failureReasonTextOf(FailureReason.UnreadableListingEntry("?")))
        assertEquals(withReceivedLine(R.string.failure_undecodable_listing_entry, "?"), failureReasonTextOf(FailureReason.UndecodableListingEntry("?")))
        assertEquals(withReceivedLine(R.string.failure_unusable_listing_entry_name, "?"), failureReasonTextOf(FailureReason.UnusableListingEntryName("?")))
        assertEquals(withReceivedLine(R.string.failure_duplicated_listing_entry, "?"), failureReasonTextOf(FailureReason.DuplicatedListingEntry("?")))
    }

    @Test
    fun `읽지 못한 목록 줄이 여럿이면 받은 줄이 달라도 한 원인으로 세고 줄마다 나온 폴더와 함께 보인다`() {
        val reasonsByText = mapOf<Int, (String) -> FailureReason>(
            R.string.failure_unreadable_listing_entry to FailureReason::UnreadableListingEntry,
            R.string.failure_undecodable_listing_entry to FailureReason::UndecodableListingEntry,
            R.string.failure_unusable_listing_entry_name to FailureReason::UnusableListingEntryName,
            R.string.failure_duplicated_listing_entry to FailureReason::DuplicatedListingEntry
        )

        reasonsByText.forEach { (textRes, reasonOf) ->
            val failures = listOf(FailedItem("r", reasonOf("줄1")), FailedItem("r/sub", reasonOf("줄2")))
            val listed = UiText.Listed(listOf(listedLine("r", "줄1"), listedLine("r/sub", "줄2")))

            assertEquals(
                UiText.Resource(R.string.failure_partial_multiple, listOf(deleteHeading, 2, UiText.Resource(textRes), listed)),
                failureTextOf(IoResult.PartiallyFailed(failures), OperationKind.Tracked(FileOperationType.REMOTE_DELETE))
            )
        }
    }

    @Test
    fun `읽지 못한 목록 줄과 보통 경로가 섞이면 줄에만 서버가 보낸 줄임을 밝힌다`() {
        val failures = listOf(FailedItem("r", FailureReason.UnreadableListingEntry("줄1")), FailedItem("r/c.txt", denied))
        val summary = UiText.Resource(R.string.failure_reason_summary_mixed, listOf(UiText.Resource(R.string.failure_unreadable_listing_entry), 1, 1, 1))
        val listed = UiText.Listed(listOf(listedLine("r", "줄1"), UiText.Raw("r/c.txt")))

        assertEquals(
            UiText.Resource(R.string.failure_partial_multiple, listOf(deleteHeading, 2, summary, listed)),
            failureTextOf(IoResult.PartiallyFailed(failures), OperationKind.Tracked(FileOperationType.REMOTE_DELETE))
        )
    }

    @Test
    fun `읽지 못한 목록 줄 하나만 실패하면 나온 폴더와 받은 줄을 한 번씩 보인다`() {
        val expected = UiText.Resource(
            R.string.failure_with_cause,
            listOf(UiText.Resource(R.string.failure_at, listOf(deleteHeading, "r")), withReceivedLine(R.string.failure_unreadable_listing_entry, "줄1"))
        )

        assertEquals(
            expected,
            failureTextOf(
                IoResult.PartiallyFailed(listOf(FailedItem("r", FailureReason.UnreadableListingEntry("줄1")))),
                OperationKind.Tracked(FileOperationType.REMOTE_DELETE)
            )
        )
    }

    @Test
    fun `쓸 수 없는 이름과 겹친 이름이 섞이면 받은 줄이 아니라 원인마다 센다`() {
        val failures = listOf(
            FailedItem("r", FailureReason.UnusableListingEntryName("줄1")),
            FailedItem("r", FailureReason.DuplicatedListingEntry("줄2")),
            FailedItem("r", FailureReason.UnusableListingEntryName("줄3")),
            FailedItem("r", FailureReason.DuplicatedListingEntry("줄4")),
            FailedItem("r", FailureReason.UnusableListingEntryName("줄5"))
        )
        val summary = UiText.Resource(
            R.string.failure_reason_summary_mixed,
            listOf(UiText.Resource(R.string.failure_unusable_listing_entry_name), 3, 1, 2)
        )

        val listed = UiText.Listed(listOf(listedLine("r", "줄1"), listedLine("r", "줄2"), listedLine("r", "줄3")))

        assertEquals(
            UiText.Resource(
                R.string.failure_partial_multiple,
                listOf(deleteHeading, 5, summary, UiText.Resource(R.string.failure_listed_paths_omitted, listOf(listed, 2)))
            ),
            failureTextOf(IoResult.PartiallyFailed(failures), OperationKind.Tracked(FileOperationType.REMOTE_DELETE))
        )
    }

    @Test
    fun `이름 변경 실패는 새 이름과 저장소의 원인을 함께 보인다`() {
        val expected = UiText.Resource(
            R.string.failure_with_cause,
            listOf(UiText.Resource(R.string.failure_at, listOf(UiText.Resource(R.string.notice_failure_prefix_rename), "b.txt")), UiText.Raw("550"))
        )

        assertEquals(expected, failureTextOf(IoResult.ConnectionLost(FailureReason.IoFailed("550")), rename))
    }

    @Test
    fun `이름 변경을 서버가 거부하면 머리말과 겹치는 단계 이름 없이 응답만 보인다`() {
        val expected = UiText.Resource(
            R.string.failure_with_cause,
            listOf(UiText.Resource(R.string.failure_at, listOf(UiText.Resource(R.string.notice_failure_prefix_rename), "b.txt")), UiText.Raw("550 denied"))
        )
        val reason = FailureReason.ServerRefused(RemoteStep.RENAME, "550 denied")

        assertEquals(expected, failureTextOf(IoResult.ItemFailed(reason), rename))
    }

    @Test
    fun `머리말과 다른 단계의 서버 거부는 단계 이름을 남긴다`() {
        val refused = UiText.Resource(R.string.failure_remote_step, listOf(UiText.Resource(R.string.remote_step_open_folder), UiText.Raw("550 no")))
        val expected = UiText.Resource(
            R.string.failure_with_cause,
            listOf(UiText.Resource(R.string.failure_at, listOf(UiText.Resource(R.string.notice_failure_prefix_make_folder), "new")), refused)
        )
        val reason = FailureReason.ServerRefused(RemoteStep.OPEN_FOLDER, "550 no")

        assertEquals(expected, failureTextOf(IoResult.ItemFailed(reason), makeFolder))
    }

    @Test
    fun `다운로드 부분 실패는 다운로드 단계 거부를 응답만으로 보인다`() {
        val refused = FailureReason.ServerRefused(RemoteStep.DOWNLOAD, "550 gone")
        val heading = UiText.Resource(R.string.failure_partial_heading_download)
        val single = UiText.Resource(R.string.failure_with_cause, listOf(UiText.Resource(R.string.failure_at, listOf(heading, "a.txt")), UiText.Raw("550 gone")))
        val multiple = UiText.Resource(R.string.failure_partial_multiple, listOf(heading, 2, UiText.Raw("550 gone"), listedPaths("a.txt", "b.txt")))

        assertEquals(single, failureTextOf(IoResult.PartiallyFailed(listOf(FailedItem("a.txt", refused))), OperationKind.Tracked(FileOperationType.DOWNLOAD)))
        assertEquals(
            multiple,
            failureTextOf(IoResult.PartiallyFailed(listOf(FailedItem("a.txt", refused), FailedItem("b.txt", refused))), OperationKind.Tracked(FileOperationType.DOWNLOAD))
        )
    }

    @Test
    fun `원인을 모르는 폴더 생성 실패는 이름만 보인다`() {
        val expected = UiText.Resource(R.string.failure_at, listOf(UiText.Resource(R.string.notice_failure_prefix_make_folder), "new"))

        assertEquals(expected, failureTextOf(IoResult.ItemFailed(FailureReason.Unknown), makeFolder))
    }

    @Test
    fun `보호 거부는 거부 문구로 보인다`() {
        assertEquals(UiText.Resource(R.string.error_protection_refused), failureTextOf(IoResult.ItemFailed(FailureReason.ProtectionRefused), null))
    }

    @Test
    fun `실패 하나면 작업 종류의 머리말과 경로와 원인을 보인다`() {
        val expected = UiText.Resource(R.string.failure_with_cause, listOf(UiText.Resource(R.string.failure_at, listOf(deleteHeading, "a/b/x")), denied.asText()))

        assertEquals(expected, failureTextOf(IoResult.PartiallyFailed(listOf(FailedItem("a/b/x", denied))), OperationKind.Tracked(FileOperationType.DELETE)))
    }

    @Test
    fun `작업 대상 자신이 원인 없이 실패하면 머리말만 보인다`() {
        assertEquals(deleteHeading, failureTextOf(IoResult.PartiallyFailed(listOf(FailedItem("", FailureReason.Unknown))), OperationKind.Tracked(FileOperationType.DELETE)))
    }

    @Test
    fun `작업이 아닌 조회의 부분 실패는 일반 머리말을 쓴다`() {
        val expected = UiText.Resource(R.string.failure_at, listOf(UiText.Resource(R.string.failure_partial_heading_generic), "a"))

        assertEquals(expected, failureTextOf(IoResult.PartiallyFailed(listOf(FailedItem("a", FailureReason.Unknown))), null))
    }

    @Test
    fun `순간 작업의 부분 실패는 그 작업의 머리말을 쓴다`() {
        val expected = UiText.Resource(R.string.failure_at, listOf(UiText.Resource(R.string.notice_failure_prefix_rename), "a"))

        assertEquals(expected, failureTextOf(IoResult.PartiallyFailed(listOf(FailedItem("a", FailureReason.Unknown))), rename))
    }

    @Test
    fun `여러 항목이 원인 모르게 실패하면 개수와 경로 셋을 보이고 나머지는 줄인다`() {
        val failures = listOf("a", "b", "c", "d", "e").map { FailedItem(it, FailureReason.Unknown) }
        val expected = UiText.Resource(
            R.string.failure_partial_multiple,
            listOf(
                UiText.Resource(R.string.failure_partial_heading_upload),
                5,
                UiText.Resource(R.string.failure_reason_unknown),
                UiText.Resource(R.string.failure_listed_paths_omitted, listOf(listedPaths("a", "b", "c"), 2))
            )
        )

        assertEquals(expected, failureTextOf(IoResult.PartiallyFailed(failures), OperationKind.Tracked(FileOperationType.UPLOAD)))
    }

    @Test
    fun `여러 항목이 같은 원인으로 실패하면 그 원인과 경로를 모두 보인다`() {
        val failures = listOf(FailedItem("a", denied), FailedItem("b", denied))
        val expected = UiText.Resource(
            R.string.failure_partial_multiple,
            listOf(UiText.Resource(R.string.failure_partial_heading_upload), 2, denied.asText(), listedPaths("a", "b"))
        )

        assertEquals(expected, failureTextOf(IoResult.PartiallyFailed(failures), OperationKind.Tracked(FileOperationType.UPLOAD)))
    }

    @Test
    fun `원인이 여러 종류면 가장 많은 원인과 나머지 원인의 종류와 항목 수를 보인다`() {
        val failures = listOf(
            FailedItem("a", denied),
            FailedItem("b", FailureReason.IoFailed("공간 부족")),
            FailedItem("c", denied),
            FailedItem("d", FailureReason.Unknown)
        )
        val summary = UiText.Resource(R.string.failure_reason_summary_mixed, listOf(denied.asText(), 2, 2, 2))
        val expected = UiText.Resource(
            R.string.failure_partial_multiple,
            listOf(UiText.Resource(R.string.failure_partial_heading_copy), 4, summary, UiText.Resource(R.string.failure_listed_paths_omitted, listOf(listedPaths("a", "b", "c"), 1)))
        )

        assertEquals(expected, failureTextOf(IoResult.PartiallyFailed(failures), OperationKind.Tracked(FileOperationType.COPY)))
    }

    @Test
    fun `가장 많은 원인이 여럿이면 먼저 나온 원인을 쓰고 원인 모름도 한 종류로 센다`() {
        val failures = listOf(FailedItem("a.txt", FailureReason.Unknown), FailedItem("dir/sub/x.txt", denied))
        val summary = UiText.Resource(R.string.failure_reason_summary_mixed, listOf(UiText.Resource(R.string.failure_reason_unknown), 1, 1, 1))
        val expected = UiText.Resource(R.string.failure_partial_multiple, listOf(deleteHeading, 2, summary, listedPaths("a.txt", "dir/sub/x.txt")))

        assertEquals(expected, failureTextOf(IoResult.PartiallyFailed(failures), OperationKind.Tracked(FileOperationType.DELETE)))
    }

    @Test
    fun `서버 거부는 단계 이름과 응답을 보이고 숨은 항목 가능성이 있으면 그 설명을 붙인다`() {
        val step = UiText.Resource(R.string.remote_step_remove_folder)
        val expected = UiText.Resource(
            R.string.failure_remote_step,
            listOf(step, UiText.Resource(R.string.failure_hidden_entries_note, listOf("550 Not empty")))
        )

        val reason = FailureReason.ServerRefused(RemoteStep.REMOVE_FOLDER, "550 Not empty", mayHaveHiddenEntries = true)
        assertEquals(expected, failureTextOf(IoResult.ItemFailed(reason), null))
    }

    @Test
    fun `숨은 항목 가능성이 없는 서버 거부는 응답만 보인다`() {
        val expected = UiText.Resource(R.string.failure_remote_step, listOf(UiText.Resource(R.string.remote_step_download), UiText.Raw("550 No such file")))

        assertEquals(expected, failureTextOf(IoResult.ItemFailed(FailureReason.ServerRefused(RemoteStep.DOWNLOAD, "550 No such file")), null))
    }

    @Test
    fun `공간 부족은 필요한 양과 여유를 KB로 보인다`() {
        val expected = UiText.Resource(R.string.failure_not_enough_space, listOf(2L, 1L))

        assertEquals(expected, failureTextOf(IoResult.ItemFailed(FailureReason.NotEnoughSpace(neededBytes = 2048, freeBytes = 1500)), null))
    }

    @Test
    fun `파일 시스템 거부는 항목과 거부 종류를 보이고 항목을 모르면 종류만 보인다`() {
        val denied = UiText.Resource(R.string.failure_fs_access_denied)

        assertEquals(
            UiText.Resource(R.string.failure_at, listOf("/a", denied)),
            failureTextOf(IoResult.ItemFailed(FailureReason.FileSystemRefused("/a", FileSystemRefusal.AccessDenied)), null)
        )
        assertEquals(denied, failureTextOf(IoResult.ItemFailed(FailureReason.FileSystemRefused(null, FileSystemRefusal.AccessDenied)), null))
    }

    @Test
    fun `이름 변경을 끝내지 못한 원인은 이름 변경 실패와 새 이름 뒤에 보인다`() {
        val expected = UiText.Resource(
            R.string.failure_with_cause,
            listOf(
                UiText.Resource(R.string.failure_at, listOf(UiText.Resource(R.string.notice_failure_prefix_rename), "b.txt")),
                UiText.Resource(R.string.failure_name_taken, listOf("b.txt"))
            )
        )

        assertEquals(expected, failureTextOf(IoResult.ItemFailed(FailureReason.NameTaken("b.txt")), rename))
    }

    @Test
    fun `자리가 있는 링크 실패는 자리를 괄호로 붙인다`() {
        val expected = UiText.Resource(R.string.failure_with_cause, listOf(UiText.Resource(R.string.failure_unsupported_link), "d/x"))

        assertEquals(expected, failureTextOf(IoResult.ItemFailed(FailureReason.UnsupportedLink("d/x")), null))
    }

    @Test
    fun `순환을 판별할 수 없는 경로 한도 실패는 그 설명을 붙인다`() {
        val tooLong = UiText.Resource(R.string.failure_path_too_long, listOf(4096, "/deep"))

        assertEquals(
            UiText.Resource(R.string.failure_cycle_undecidable, listOf(tooLong)),
            failureTextOf(IoResult.ItemFailed(FailureReason.PathTooLong("/deep", 4096, cycleUndecidable = true)), null)
        )
        assertEquals(tooLong, failureTextOf(IoResult.ItemFailed(FailureReason.PathTooLong("/deep", 4096, cycleUndecidable = false)), null))
    }

    @Test
    fun `메시지 없는 전송 실패는 기본 문구를 보인다`() {
        assertEquals(UiText.Resource(R.string.failure_transfer_failed), failureTextOf(IoResult.ItemFailed(FailureReason.TransferFailed(null)), null))
        assertEquals(UiText.Raw("reset"), failureTextOf(IoResult.ItemFailed(FailureReason.TransferFailed("reset")), null))
    }

    @Test
    fun `남은 파일을 지우지 못한 실패는 원래 원인 뒤에 지우지 못한 원인을 보이고 머리말과 겹치는 단계 이름은 뺀다`() {
        val refused = FailureReason.ServerRefused(RemoteStep.DOWNLOAD, "550 gone")
        val leftover = FailureReason.LeftoverNotRemoved(refused, denied)
        val heading = UiText.Resource(R.string.failure_partial_heading_download)
        val leftoverText = UiText.Resource(R.string.failure_leftover_not_removed, listOf(UiText.Raw("550 gone"), denied.asText()))

        assertEquals(
            UiText.Resource(R.string.failure_with_cause, listOf(UiText.Resource(R.string.failure_at, listOf(heading, "a.txt")), leftoverText)),
            failureTextOf(IoResult.PartiallyFailed(listOf(FailedItem("a.txt", leftover))), OperationKind.Tracked(FileOperationType.DOWNLOAD))
        )
        assertEquals(
            UiText.Resource(R.string.failure_leftover_not_removed, listOf(UiText.Resource(R.string.failure_reason_unknown), UiText.Resource(R.string.failure_reason_unknown))),
            failureTextOf(IoResult.ItemFailed(FailureReason.LeftoverNotRemoved(FailureReason.Unknown, FailureReason.Unknown)), null)
        )
    }

    private fun FailureReason.IoFailed.asText(): UiText = UiText.Raw(detail)

    private fun listedPaths(vararg paths: String) = UiText.Listed(paths.map(UiText::Raw))

    private fun listedLine(folder: String, line: String) = UiText.Resource(R.string.failure_with_received_line, listOf(folder, line))

    private fun withReceivedLine(textRes: Int, line: String) =
        UiText.Resource(R.string.failure_with_received_line, listOf(UiText.Resource(textRes), line))

    @Test
    fun `경로만 다른 파일 시스템 거부는 한 원인으로 묶어 경로 없이 보인다`() {
        val failures = listOf("a", "b").map { FailedItem(it, FailureReason.FileSystemRefused("/dir/$it", FileSystemRefusal.AccessDenied)) }
        val expected = UiText.Resource(R.string.failure_partial_multiple, listOf(deleteHeading, 2, UiText.Resource(R.string.failure_fs_access_denied), listedPaths("a", "b")))

        assertEquals(expected, failureTextOf(IoResult.PartiallyFailed(failures), OperationKind.Tracked(FileOperationType.DELETE)))
    }

    @Test
    fun `시스템이 알린 이유가 있는 거부는 항목과 그 이유를 보인다`() {
        val reason = FailureReason.FileSystemRefused("/a", FileSystemRefusal.Reported("Read-only file system"))

        assertEquals(UiText.Resource(R.string.failure_at, listOf("/a", UiText.Raw("Read-only file system"))), failureTextOf(IoResult.ItemFailed(reason), null))
    }

    @Test
    fun `합친 뒤 지우지 못한 원래 폴더는 지우지 못한 원인을 붙인다`() {
        val reason = FailureReason.MergedSourceNotRemoved("src", FailureReason.FileSystemRefused(null, FileSystemRefusal.AccessDenied))
        val expected = UiText.Resource(
            R.string.failure_with_cause,
            listOf(UiText.Resource(R.string.failure_merged_source_not_removed, listOf("src")), UiText.Resource(R.string.failure_fs_access_denied))
        )

        assertEquals(expected, failureTextOf(IoResult.ItemFailed(reason), null))
    }

    @Test
    fun `합친 뒤 지우지 못한 원래 폴더의 원인을 모르면 원인 없이 보인다`() {
        val failures = listOf("a", "b").map { FailedItem(it, FailureReason.MergedSourceNotRemoved(it, FailureReason.Unknown)) }
        val cause = UiText.Resource(R.string.failure_merged_source_not_removed_without_name)
        val expected = UiText.Resource(R.string.failure_partial_multiple, listOf(UiText.Resource(R.string.notice_failure_prefix_rename), 2, cause, listedPaths("a", "b")))

        assertEquals(
            UiText.Resource(R.string.failure_merged_source_not_removed, listOf("a")),
            failureTextOf(IoResult.ItemFailed(failures.first().reason), null)
        )
        assertEquals(expected, failureTextOf(IoResult.PartiallyFailed(failures), rename))
    }

    @Test
    fun `합친 뒤 지우지 못한 폴더가 여럿이면 이름과 경로가 달라도 한 원인으로 묶어 이름 없이 보인다`() {
        val failures = listOf("a", "b").map {
            FailedItem(it, FailureReason.MergedSourceNotRemoved(it, FailureReason.FileSystemRefused("/src/$it", FileSystemRefusal.AccessDenied)))
        }
        val cause = UiText.Resource(
            R.string.failure_with_cause,
            listOf(UiText.Resource(R.string.failure_merged_source_not_removed_without_name), UiText.Resource(R.string.failure_fs_access_denied))
        )
        val expected = UiText.Resource(R.string.failure_partial_multiple, listOf(UiText.Resource(R.string.notice_failure_prefix_rename), 2, cause, listedPaths("a", "b")))

        assertEquals(expected, failureTextOf(IoResult.PartiallyFailed(failures), rename))
    }

    @Test
    fun `하위 항목을 모으다 멈춘 폴더가 여럿이면 원인마다 묶어 경로 없이 보이고 멈춘 폴더의 경로를 목록에 보인다`() {
        val textsByReason = listOf<Pair<(String) -> FailureReason, UiText>>(
            { path: String -> FailureReason.TooManyEntries(path, cycleUndecidable = false) } to
                UiText.Resource(R.string.failure_too_many_entries_without_path),
            { path: String -> FailureReason.FolderCycle(path) } to
                UiText.Resource(R.string.failure_folder_cycle_without_path),
            { path: String -> FailureReason.PathTooLong(path, 4096, cycleUndecidable = false) } to
                UiText.Resource(R.string.failure_path_too_long_without_path, listOf(4096))
        )

        textsByReason.forEach { (reasonAt, text) ->
            val failures = listOf("a", "b").map { FailedItem(it, reasonAt("/home/$it/sub")) }
            val expected = UiText.Resource(R.string.failure_partial_multiple, listOf(deleteHeading, 2, text, listedPaths("/home/a/sub", "/home/b/sub")))

            assertEquals(expected, failureTextOf(IoResult.PartiallyFailed(failures), OperationKind.Tracked(FileOperationType.REMOTE_DELETE)))
        }
    }

    @Test
    fun `순환을 판별할 수 있는지가 다르면 같은 항목 초과라도 다른 원인으로 센다`() {
        val failures = listOf(true, true, false).mapIndexed { index, undecidable ->
            FailedItem("f$index", FailureReason.TooManyEntries("/f$index", undecidable))
        }
        val top = UiText.Resource(R.string.failure_cycle_undecidable, listOf(UiText.Resource(R.string.failure_too_many_entries_without_path)))
        val summary = UiText.Resource(R.string.failure_reason_summary_mixed, listOf(top, 2, 1, 1))
        val expected = UiText.Resource(R.string.failure_partial_multiple, listOf(deleteHeading, 3, summary, listedPaths("/f0", "/f1", "/f2")))

        assertEquals(expected, failureTextOf(IoResult.PartiallyFailed(failures), OperationKind.Tracked(FileOperationType.REMOTE_DELETE)))
    }

    @Test
    fun `하위 항목을 모으다 멈춘 폴더가 하나면 고른 폴더와 멈춘 폴더의 경로를 함께 보인다`() {
        val failure = FailedItem("a", FailureReason.FolderCycle("/home/a/sub"))
        val expected = UiText.Resource(
            R.string.failure_with_cause,
            listOf(
                UiText.Resource(R.string.failure_at, listOf(deleteHeading, "a")),
                UiText.Resource(R.string.failure_folder_cycle, listOf("/home/a/sub"))
            )
        )

        assertEquals(expected, failureTextOf(IoResult.PartiallyFailed(listOf(failure)), OperationKind.Tracked(FileOperationType.REMOTE_DELETE)))
    }

    @Test
    fun `읽지 못한 폴더와 링크가 여럿이면 자리가 달라도 한 원인으로 묶고 자리를 목록에 보인다`() {
        val textsByReason = listOf<Pair<(String?) -> FailureReason, UiText>>(
            { location: String? -> FailureReason.FolderNotListed(ListingRefusal.ACCESS_DENIED, location) } to
                UiText.Resource(R.string.failure_listing_access_denied),
            { location: String? -> FailureReason.UnsupportedLink(location) } to
                UiText.Resource(R.string.failure_unsupported_link)
        )

        textsByReason.forEach { (reasonAt, text) ->
            val failures = listOf(FailedItem("a", reasonAt("a/sub")), FailedItem("b", reasonAt(null)))
            val expected = UiText.Resource(R.string.failure_partial_multiple, listOf(deleteHeading, 2, text, listedPaths("a/sub", "b")))

            assertEquals(expected, failureTextOf(IoResult.PartiallyFailed(failures), OperationKind.Tracked(FileOperationType.DELETE)))
        }
    }

    @Test
    fun `여럿이 같은 원격 단계에서 실패하면 머리말과 겹치는 단계 이름만 뺀다`() {
        val cause = FailureReason.ConnectionClosed
        val causeText = UiText.Resource(R.string.failure_connection_closed)
        val textsByStep = listOf(
            RemoteStep.DOWNLOAD to causeText,
            RemoteStep.LIST_FOLDER to
                UiText.Resource(R.string.failure_remote_step, listOf(UiText.Resource(R.string.remote_step_list_folder), causeText))
        )

        textsByStep.forEach { (step, text) ->
            val failures = listOf("a", "b").map { FailedItem(it, FailureReason.RemoteStepFailed(step, cause)) }
            val expected = UiText.Resource(
                R.string.failure_partial_multiple,
                listOf(UiText.Resource(R.string.failure_partial_heading_download), 2, text, listedPaths("a", "b"))
            )

            assertEquals(expected, failureTextOf(IoResult.PartiallyFailed(failures), OperationKind.Tracked(FileOperationType.DOWNLOAD)))
        }
    }

    @Test
    fun `감싼 원인의 경로만 다른 실패도 한 원인으로 묶는다`() {
        val failures = listOf("a", "b").map {
            FailedItem(it, FailureReason.LeftoverNotRemoved(FailureReason.ConnectionClosed, FailureReason.FileSystemRefused("/$it", FileSystemRefusal.AccessDenied)))
        }
        val cause = UiText.Resource(
            R.string.failure_leftover_not_removed,
            listOf(UiText.Resource(R.string.failure_connection_closed), UiText.Resource(R.string.failure_fs_access_denied))
        )
        val expected = UiText.Resource(R.string.failure_partial_multiple, listOf(deleteHeading, 2, cause, listedPaths("a", "b")))

        assertEquals(expected, failureTextOf(IoResult.PartiallyFailed(failures), OperationKind.Tracked(FileOperationType.DELETE)))
    }

    @Test
    fun `감싼 원인 안에 자리가 있으면 문구에서 빼고 목록에 보인다`() {
        val link = { location: String -> FailureReason.UnsupportedLink(location) }
        val linkText = UiText.Resource(R.string.failure_unsupported_link)
        val unknown = UiText.Resource(R.string.failure_reason_unknown)
        val textsByReason = listOf<Pair<(String) -> FailureReason, UiText>>(
            { location: String -> FailureReason.LeftoverNotRemoved(link(location), FailureReason.Unknown) } to
                UiText.Resource(R.string.failure_leftover_not_removed, listOf(linkText, unknown)),
            { location: String -> FailureReason.LeftoverNotRemoved(FailureReason.Unknown, link(location)) } to
                UiText.Resource(R.string.failure_leftover_not_removed, listOf(unknown, linkText)),
            { location: String -> FailureReason.LeftoverNotRemoved(link(location), link("leftover")) } to
                UiText.Resource(R.string.failure_leftover_not_removed, listOf(linkText, linkText)),
            { location: String -> FailureReason.MergedSourceNotRemoved("src", link(location)) } to
                UiText.Resource(R.string.failure_with_cause, listOf(UiText.Resource(R.string.failure_merged_source_not_removed_without_name), linkText)),
            { location: String -> FailureReason.RemoteStepFailed(RemoteStep.LIST_FOLDER, link(location)) } to
                UiText.Resource(R.string.failure_remote_step, listOf(UiText.Resource(R.string.remote_step_list_folder), linkText))
        )

        textsByReason.forEach { (reasonAt, text) ->
            val failures = listOf("a", "b").map { FailedItem(it, reasonAt("$it/sub")) }
            val expected = UiText.Resource(R.string.failure_partial_multiple, listOf(deleteHeading, 2, text, listedPaths("a/sub", "b/sub")))

            assertEquals(expected, failureTextOf(IoResult.PartiallyFailed(failures), OperationKind.Tracked(FileOperationType.DELETE)))
        }
    }
}
