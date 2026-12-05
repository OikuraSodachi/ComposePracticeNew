package com.todokanai.composepracticenew.model

/** 원격 스토리지 접속 정보를 표현하는 도메인 모델. */
data class RemoteStorageItem(
    val id: Long = 0,
    val name: String,
    val address: String,
    val port: Int,
    val userId: String,
    val password: String,
    val settings: RemoteProtocolSettings
) {
    companion object {
        /** TCP 포트로 허용하는 범위. 0은 예약 포트라 제외한다. 입력 검증과 연결 전 검사가 같은 범위를 쓴다. */
        val PORT_RANGE = 1..65535
    }
}
