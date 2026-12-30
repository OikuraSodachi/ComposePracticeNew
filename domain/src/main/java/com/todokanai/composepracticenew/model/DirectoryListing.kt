package com.todokanai.composepracticenew.model

sealed interface DirectoryListing {

    data object NoPath : DirectoryListing

    /** @param stale 같은 경로를 다시 조회하기 전의 목록. 화면이 비지 않도록 표시하는 데만 쓰며, 현재 목록으로 확인된 것이 아니다 */
    data class Loading(val request: ListingRequest, val stale: Loaded? = null) : DirectoryListing

    /**
     * [items]가 비어 있으면 저장소가 드러내는 항목이 없는 폴더다. 저장소가 목록에서 숨기는 항목은 [items]에 빠질 수 있으며, 이 값으로는 알 수 없다(지원 범위 밖).
     * @param items 정렬된 항목
     * @param unreadable 저장소가 보냈지만 읽지 못해 [items]에서 뺀 항목(해석하지 못한 목록 줄 등)마다의 원인
     */
    data class Loaded(val request: ListingRequest, val items: List<FileHolderItem>, val unreadable: List<FailureReason>) : DirectoryListing {
        val isComplete: Boolean get() = unreadable.isEmpty()
    }

    /** @param failure 저장소가 돌려준 실패. 조회가 결과 대신 예외로 끝났으면 null */
    data class Failed(val request: ListingRequest, val failure: IoResult.Failure?) : DirectoryListing {
        val reason: ListingFailureReason get() = when (failure) {
            is IoResult.ConnectionLost -> ListingFailureReason.CONNECTION_LOST
            is IoResult.ItemFailed, is IoResult.PartiallyFailed -> ListingFailureReason.UNREADABLE
            null -> ListingFailureReason.UNEXPECTED
        }
    }
}

enum class ListingFailureReason {
    /** 서버나 파일 시스템이 목록 조회를 거부했다(없는 경로·권한 없음 등). */
    UNREADABLE,
    /** 원격 서버와 연결되어 있지 않거나 연결이 끊겼다. */
    CONNECTION_LOST,
    /** 입출력 실패가 아닌 예상하지 못한 오류로 조회하지 못했다. 원인은 로그로 남긴다. */
    UNEXPECTED
}
