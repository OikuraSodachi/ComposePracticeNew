package com.todokanai.composepracticenew.model

sealed interface RemoteConnectionState {
    /** 연결되지 않았거나 앱이 연결을 종료했다. 다른 서버로 다시 연결하는 중도 여기에 해당한다. */
    data object Disconnected : RemoteConnectionState

    /**
     * 서버 연결과 로그인이 완료됐다.
     * @param serverName 연결할 때 쓴 접속 정보의 이름
     */
    data class Connected(val serverName: String) : RemoteConnectionState

    /** 연결된 세션이 사용자의 요청 없이 끝났다(서버 종료·응답 없음·시스템의 백그라운드 실행 한도 등). 다음 연결 시도나 종료 요청까지 유지된다. */
    data object Lost : RemoteConnectionState
}
