package com.todokanai.composepracticenew.model

sealed interface FailureReason {

    /** 시스템이 프로세스 보호를 거부해 작업을 시작하지 않았다. */
    data object ProtectionRefused : FailureReason

    data class IoFailed(val detail: String) : FailureReason

    /** @param target 시스템이 알린 거부 대상의 경로(두 경로가 걸리면 `a -> b`). 알리지 않았으면 null */
    data class FileSystemRefused(val target: String?, val kind: FileSystemRefusal) : FailureReason

    /** @param location 읽지 못한 폴더의 자리. 실패 항목의 경로가 곧 자리이거나 읽으려던 폴더 자신이면 null */
    data class FolderNotListed(val kind: ListingRefusal, val location: String? = null) : FailureReason

    data class NotEnoughSpace(val neededBytes: Long, val freeBytes: Long) : FailureReason

    data object NoFreeSpace : FailureReason

    /**
     * 링크(심볼릭 링크, 압축 파일 안의 하드 링크)라 다루지 않았다(지원 범위 밖).
     * @param location 링크가 있는 자리. 실패 항목의 경로가 곧 자리면 null
     */
    data class UnsupportedLink(val location: String? = null) : FailureReason

    data object UnsafeArchiveEntryPath : FailureReason

    /** 폴더로 표시된 항목에 내용이 들어 있다. 폴더만 만들고 내용은 풀지 않았다(지원 범위 밖). */
    data object ArchiveFolderEntryHasContent : FailureReason

    /** @param name 형식을 알아본 이름(확장자나 파일 이름) */
    data class UnsupportedArchiveFormat(val name: String) : FailureReason

    /**
     * 분할 압축 파일의 볼륨 일부가 없어 열지 못했다.
     * @param archiveName 열려던 시작 볼륨의 파일 이름
     */
    data class MissingArchiveVolume(val archiveName: String, val volumeName: String) : FailureReason

    data class UnreadableArchive(val name: String) : FailureReason

    /** 지원하지 않는 압축 방식을 쓴 항목이 있어 압축 파일을 열지 못했다. */
    data class UnsupportedArchiveCompression(val name: String) : FailureReason

    /** 새로 만든 압축 파일을 앱이 다시 열 수 없어(항목이 너무 많은 경우 등) 압축하지 못했다. */
    data class CreatedArchiveNotReopenable(val name: String) : FailureReason

    /** 이 기기에서 압축 해제 라이브러리를 불러오지 못해 이 형식의 압축 파일을 열 수 없다. */
    data object ArchiveLibraryUnavailable : FailureReason

    data class ArchiveChangedWhileReading(val name: String) : FailureReason

    /** 내용 보기에서 항목을 고른 뒤 압축 파일의 항목 목록이 바뀌어, 아무것도 풀거나 바꾸지 않았다. */
    data class ArchiveChangedSinceViewed(val name: String) : FailureReason

    /** 항목을 추가하거나 고칠 수 없는 압축 파일이다(ZIP이 아니거나, 분할 압축이거나, 고치면 잃는 정보가 있거나, 고친 결과를 다시 열 수 없음). 압축 파일을 바꾸지 않았다. */
    data class ArchiveNotModifiable(val name: String) : FailureReason

    /**
     * 추가하거나 고친 뒤의 항목 경로가 앱이 다시 열 수 있는 길이를 넘는다. 압축 파일을 바꾸지 않았다.
     * @param limitBytes 경로 길이 한도(UTF-8 바이트)
     */
    data class ArchiveEntryPathTooLong(val entryPath: String, val limitBytes: Int) : FailureReason

    /** 이름을 UTF-8로 표시하지 않은 항목이라 ASCII 밖의 글자를 넣을 수 없다. 압축 파일을 바꾸지 않았다. */
    data class ArchiveEntryNameEncodingUnsupported(val name: String) : FailureReason

    /** 추가할 항목에 그 압축 파일 자신이 들어 있다(고른 항목 자신이거나 고른 폴더 안). 압축 파일을 바꾸지 않았다. */
    data class ArchiveAddedIntoItself(val name: String) : FailureReason

    /** 이름을 읽을 수 없는 항목(해석하지 못한 이름, 이름 없는 항목)이 있어 압축 파일의 목록을 읽지 못했다. 아무것도 풀거나 바꾸지 않았다. */
    data object ArchiveEntryNameUnreadable : FailureReason

    /** 압축 파일에서 확인한 비밀번호가 이 항목에 맞지 않아 풀지 못했다(한 압축 파일 안의 항목마다 다른 비밀번호는 지원 범위 밖). */
    data class ArchiveEntryPasswordMismatch(val entryName: String) : FailureReason

    /** 비밀번호를 확인할 내용이 있는 항목이 없는 암호화 압축 파일이라, 확인하지 않은 비밀번호로 풀지 않았다. */
    data object ArchivePasswordUnverifiable : FailureReason

    /**
     * 압축 해제 라이브러리가 항목을 풀지 못했다고 알렸다(손상, 지원하지 않는 압축 방식 등).
     * @param result 라이브러리가 알린 결과 이름(번역하지 않는 값)
     */
    data class UnreadableArchiveEntry(val entryName: String?, val result: String) : FailureReason

    data object NothingToCompress : FailureReason

    /** 이름이 `\`로 끝나는 파일이라 압축 파일에 담지 않았다(압축 형식이 폴더로 다뤄 내용을 잃는다). */
    data object FileNameEndsWithBackslash : FailureReason

    data class NameTaken(val name: String) : FailureReason

    data class KindConflict(val location: String) : FailureReason

    /** @param removal 원래 폴더를 지우지 못한 원인 */
    data class MergedSourceNotRemoved(val name: String, val removal: FailureReason) : FailureReason

    /**
     * 실패한 쓰기가 남긴 파일을 지우지 못해 쓰다 만 파일이 남았다.
     * @param cause 쓰기가 실패한 원인
     * @param removal 남은 파일을 지우지 못한 원인
     */
    data class LeftoverNotRemoved(val cause: FailureReason, val removal: FailureReason) : FailureReason

    /**
     * @param reply 서버가 보낸 응답(앞뒤 공백을 뺀 문자열)
     * @param mayHaveHiddenEntries 목록에 보이지 않는 항목이 남아 거부됐을 수 있는지
     */
    data class ServerRefused(val step: RemoteStep, val reply: String, val mayHaveHiddenEntries: Boolean = false) : FailureReason

    data class RemoteStepFailed(val step: RemoteStep, val cause: FailureReason) : FailureReason

    /**
     * 데이터를 다 주고받았지만 서버가 전송 완료를 확인하지 않았다.
     * @param reply 서버가 보낸 응답(앞뒤 공백을 뺀 문자열)
     */
    data class TransferUnconfirmed(val reply: String) : FailureReason

    /**
     * @param detail 시스템이 알린 메시지(없으면 null)
     * @param reply 서버가 전송 실패로 보낸 응답(앞뒤 공백을 뺀 문자열). 로컬 파일 쪽 실패이거나 서버가 완료로 응답했으면 null
     */
    data class TransferFailed(val detail: String?, val reply: String? = null) : FailureReason

    /** @param detail 시스템이 알린 메시지(없으면 예외 종류) */
    data class DataConnectionFailed(val detail: String) : FailureReason

    data object NotConnected : FailureReason

    data object ConnectionClosed : FailureReason

    /**
     * 원격 서버 응답을 받지 못해 연결을 종료했다.
     * @param detail 시스템이 알린 메시지(없으면 예외 종류)
     */
    data class NoResponse(val detail: String) : FailureReason

    /** 원격 서버의 목록 형식을 알 수 없어(시스템 종류를 알려주지 않거나 해석할 수 없는 형식) 그 서버의 목록을 읽을 수 없다. */
    data object ListingFormatUnknown : FailureReason

    /** 원격 목록에서 읽지 못한 항목. 서버가 보낸 줄([line], 표시용)로 구분한다. */
    sealed interface ListingEntryFailure : FailureReason {
        val line: String
    }

    data class UnreadableListingEntry(override val line: String) : ListingEntryFailure

    /**
     * 원격 목록 항목의 이름을 연결에 설정한 문자 인코딩으로 읽지 못했다.
     * @param line 그 이름이 나온 줄(표시용, 읽지 못한 문자는 U+FFFD로 바뀌어 있다)
     */
    data class UndecodableListingEntry(override val line: String) : ListingEntryFailure

    data class UnusableListingEntryName(override val line: String) : ListingEntryFailure

    data class DuplicatedListingEntry(override val line: String) : ListingEntryFailure

    /** 원격 연결에 설정한 문자 인코딩([encoding])으로 적을 수 없는 글자가 있어, 서버에 명령을 보내지 않았다. */
    data class UnencodableText(val encoding: String) : FailureReason

    /** 원격 폴더의 하위 항목을 모으다 멈췄다. [path]는 멈춘 폴더의 서버 경로로, 작업 대상으로 고른 폴더의 하위 폴더일 수 있다. */
    sealed interface FolderTreeRefused : FailureReason {
        val path: String
    }

    data class TooManyEntries(override val path: String, val cycleUndecidable: Boolean) : FolderTreeRefused

    data class FolderCycle(override val path: String) : FolderTreeRefused

    data class PathTooLong(override val path: String, val limitBytes: Int, val cycleUndecidable: Boolean) : FolderTreeRefused

    /** 실패했지만 시스템이 원인을 알리지 않았다. */
    data object Unknown : FailureReason

    /** 예상하지 못한 오류(구현 오류)로 작업이 끝났다. */
    data object Unexpected : FailureReason
}

sealed interface FileSystemRefusal {

    data object AlreadyExists : FileSystemRefusal

    data object AccessDenied : FileSystemRefusal

    data object NotFound : FileSystemRefusal

    data object NotEmpty : FileSystemRefusal

    data object NotFolder : FileSystemRefusal

    /** @param detail 시스템이 알린 이유(번역하지 않는 값) */
    data class Reported(val detail: String) : FileSystemRefusal

    data class Other(val exceptionName: String) : FileSystemRefusal
}

enum class ListingRefusal {
    NOT_FOLDER,

    ACCESS_DENIED,

    NOT_FOUND,
}

/** 프로토콜의 명령이 아니라 무엇을 하던 중이었는지로 나눈다. */
enum class RemoteStep {
    OPEN_FOLDER,

    LIST_FOLDER,

    RENAME,

    DELETE_FILE,

    MAKE_FOLDER,

    REMOVE_FOLDER,

    DOWNLOAD,

    UPLOAD,

    PREPARE_TRANSFER,

    /** 작업용 연결 열기 — 진행 표시가 있는 원격 작업이 자기 연결을 열어 로그인하는 단계. */
    OPEN_SESSION,
}
