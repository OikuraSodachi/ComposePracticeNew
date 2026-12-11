package com.todokanai.composepracticenew.model

sealed interface RemoteProtocolSettings {

    /**
     * FTP 접속 설정.
     * @param encoding 제어 연결의 문자 인코딩 (예: UTF-8, EUC-KR)
     */
    data class Ftp(val encoding: String) : RemoteProtocolSettings
}
