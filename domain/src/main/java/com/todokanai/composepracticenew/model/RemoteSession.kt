package com.todokanai.composepracticenew.model

/**
 * 작업은 이 표지의 세션·서버에서만 실행되고, 그 사이 다른 서버에 접속해도 옮겨 가지 않는다.
 * 서버 접속 정보(비밀번호 포함)를 담으므로 메모리에만 두고, 저장소나 화면 저장 상태(`rememberSaveable`)에 넣지 않는다.
 * 같은 세션인지는 [id]로만 판단한다.
 * @param id 연결할 때마다 새로 발급되는 세션 식별값
 */
class RemoteSession(val id: Long, val server: RemoteStorageItem)
