package com.todokanai.composepracticenew.model

sealed interface NoticeMessage {

    data class Completed(val kind: OperationKind) : NoticeMessage

    data class Cancelled(val kind: OperationKind) : NoticeMessage

    data class OperationFailed(val kind: OperationKind, val failure: IoResult.Failure) : NoticeMessage

    /**
     * 작업의 질문 하나에 정해진 시간 동안 답이 없어 작업을 멈췄다. 남는 결과는 그 작업을 취소했을 때와 같다.
     * @param name 질문이 가리킨 이름
     */
    data class UnansweredQuestion(val operationType: FileOperationType, val kind: QuestionKind, val name: String, val waitHours: Long) : NoticeMessage

    /** @param name 거부한 이름(압축이면 확장자 포함) */
    data class InvalidName(val operation: NamingOperation, val name: String) : NoticeMessage

    data class DestinationInsideSource(val operation: RelocateOperation, val sourceName: String) : NoticeMessage

    data class SameDestination(val operation: RelocateOperation) : NoticeMessage

    data class UnsupportedArchiveFormat(val extension: String) : NoticeMessage

    data class OpenFailed(val reason: OpenFailure, val name: String) : NoticeMessage

    /** 목적지 폴더의 목록을 확인하지 못해 이름 충돌을 판정할 수 없어 작업을 실행하지 않았다. */
    data object DestinationUnverified : NoticeMessage

    /** 연결된 원격 세션이 없어 업로드를 시작하지 않았다. */
    data object NoRemoteSession : NoticeMessage

    /** 모든 파일 접근 권한을 허용하는 시스템 설정 화면을 열지 못했다. 권한은 허용되지 않은 상태다. */
    data object AllFilesAccessSettingsUnavailable : NoticeMessage

    /** 시스템의 알림 설정 화면을 열지 못했다. 알림 설정은 바뀌지 않았다. */
    data object NotificationSettingsUnavailable : NoticeMessage

    data class FolderUnreadable(val name: String, val failure: IoResult.Failure) : NoticeMessage

    /**
     * 결과로 돌려줄 수 없게 멈춘(취소 등) 쓰기의 쓰다 만 파일을 지우지 못해 남았을 수 있다.
     * @param path 쓰다 만 파일의 경로(로컬 파일 경로 또는 원격 경로)
     */
    data class Leftover(val path: String, val cause: LeftoverCause) : NoticeMessage
}

val NoticeMessage.kind: OperationNoticeKind
    get() = when (this) {
        is NoticeMessage.Completed, is NoticeMessage.Cancelled -> OperationNoticeKind.COMPLETION
        is NoticeMessage.OperationFailed,
        is NoticeMessage.UnansweredQuestion,
        is NoticeMessage.InvalidName,
        is NoticeMessage.DestinationInsideSource,
        is NoticeMessage.SameDestination,
        is NoticeMessage.UnsupportedArchiveFormat,
        is NoticeMessage.OpenFailed,
        NoticeMessage.DestinationUnverified,
        NoticeMessage.NoRemoteSession,
        NoticeMessage.AllFilesAccessSettingsUnavailable,
        NoticeMessage.NotificationSettingsUnavailable,
        is NoticeMessage.FolderUnreadable,
        is NoticeMessage.Leftover -> OperationNoticeKind.FAILURE
    }

enum class NamingOperation {
    RENAME,

    MAKE_FOLDER,

    COMPRESS,
}

enum class RelocateOperation {
    COPY,

    MOVE,
}

enum class OpenFailure {
    UNKNOWN_TYPE,

    NO_HANDLER,

    REFUSED,
}

/** 로컬 파일은 [LocalRemovalFailed]이고, 원격 이유([Refused], [SessionEnded])는 취소한 업로드의 받다 만 파일을 지우지 못한 것이다. */
sealed interface LeftoverCause {

    data class LocalRemovalFailed(val reason: FailureReason?) : LeftoverCause

    data class Refused(val reply: String) : LeftoverCause

    data object SessionEnded : LeftoverCause
}
