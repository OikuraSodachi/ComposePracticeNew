package com.todokanai.composepracticenew.model

sealed interface OperationQuestion {
    val id: Long

    val operationType: FileOperationType
}

enum class QuestionKind {
    CONFLICT,
    ARCHIVE_PASSWORD,
}

sealed class QuestionRequest<A : Any>(val kind: QuestionKind) {
    /** 질문이 가리키는 이름(충돌이면 겹친 항목, 비밀번호면 압축 파일). 답이 없어 멈출 때 알린다. */
    abstract val name: String

    data class Conflict(val conflict: WriteConflict) : QuestionRequest<ConflictAnswer>(QuestionKind.CONFLICT) {
        override val name: String get() = conflict.name
    }

    data class ArchivePassword(val archiveName: String, val prompt: ArchivePasswordPrompt) : QuestionRequest<PasswordAnswer>(QuestionKind.ARCHIVE_PASSWORD) {
        override val name: String get() = archiveName
    }
}

enum class ArchivePasswordPrompt {
    FIRST,
    /** 앞서 입력한 비밀번호가 틀렸다. 형식의 비밀번호 검증값으로 틀린 것을 확인했다. */
    WRONG,
    /**
     * 앞서 입력한 비밀번호로 풀었지만 내용 검증(CRC 등)에 실패했다. 틀린 비밀번호와 손상된 파일을 구분할 수 없는 형식(RAR4, ZipCrypto)이거나,
     * 검증값을 우연히 통과한 틀린 비밀번호다.
     */
    WRONG_OR_DAMAGED,
}

data class PasswordQuestion(
    override val id: Long,
    override val operationType: FileOperationType,
    val archiveName: String,
    val prompt: ArchivePasswordPrompt,
) : OperationQuestion

sealed interface PasswordAnswer {
    /**
     * 입력한 비밀번호로 푼다.
     * @param password 입력한 비밀번호(비어 있지 않다)
     */
    data class Enter(val password: String) : PasswordAnswer {
        init {
            require(password.isNotEmpty()) { "비밀번호는 비어 있을 수 없습니다" }
        }

        // 비밀번호가 로그·예외 메시지에 찍히지 않도록 내용을 숨긴다
        override fun toString(): String = "Enter(password=***)"
    }

    /** 작업을 취소한다. 이미 푼 항목은 그대로 둔다. */
    data object Cancel : PasswordAnswer
}
