package com.todokanai.composepracticenew.model

/** 실패하면 연결은 남지 않는다. */
sealed interface ConnectResult {

    /** 연결과 로그인을 마쳐 서버를 탐색할 수 있다. */
    data object Connected : ConnectResult

    /** 연결하지 못했거나, 연결했지만 쓸 수 없어 종료했다. */
    data class Failed(val reason: ConnectFailureReason) : ConnectResult
}

sealed interface ConnectFailureReason {
    /** 아래 이유로 나눌 수 없는 연결 실패(서버가 접속을 닫음·여는 사이 종료 요청 등). 다시 시도하면 될 수 있다. */
    data object ConnectionFailed : ConnectFailureReason

    /** 서버가 접속이나 응답을 제한 시간 안에 주지 않았다. 다시 시도하면 될 수 있다. */
    data object TimedOut : ConnectFailureReason

    /**
     * 서버가 지금은 서비스할 수 없다고 응답하고 접속을 닫았다. 다시 시도하면 될 수 있다.
     * @param reply 서버가 보낸 응답(앞뒤 공백을 뺀 문자열)
     */
    data class ServiceUnavailable(val reply: String) : ConnectFailureReason

    data object HostNotFound : ConnectFailureReason

    /** 서버에 접속할 수 없다(포트가 닫혔거나 네트워크에 닿지 않음). 서버의 거부와 네트워크 문제는 나누지 않는다. */
    data object Unreachable : ConnectFailureReason

    /** @param reply 서버가 보낸 응답(앞뒤 공백을 뺀 문자열). 계정이 틀린 것 말고 접속자 수 초과 같은 이유일 수도 있다 */
    data class LoginRefused(val reply: String) : ConnectFailureReason

    /** 아이디나 비밀번호에 서버 설정의 인코딩으로 적을 수 없는 글자가 있어 로그인하지 않았다. 다시 시도해도 되지 않으며, 인코딩이나 아이디·비밀번호를 고쳐야 한다. */
    data object CredentialsUnencodable : ConnectFailureReason

    /** 접속과 로그인은 됐지만 서버가 파일 목록 형식을 알려주지 않거나 해석할 수 없는 형식이어서, 어느 폴더도 볼 수 없어 연결을 종료했다. */
    data object ListingFormatUnknown : ConnectFailureReason

    /**
     * 접속과 로그인은 됐지만 서버가 바이너리 전송 방식을 거부해, 파일을 손상 없이 주고받을 수 없어 연결을 종료했다. 다시 시도해도 되지 않는다.
     * @param reply 서버가 보낸 응답(앞뒤 공백을 뺀 문자열)
     */
    data class BinaryTypeRefused(val reply: String) : ConnectFailureReason

    /** 저장된 접속 정보의 포트가 [RemoteStorageItem.PORT_RANGE]를 벗어나 연결을 시도하지 않았다. 다시 시도해도 되지 않으며, 포트를 고쳐야 한다. */
    data object InvalidPort : ConnectFailureReason
}
