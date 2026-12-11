package com.todokanai.composepracticenew.myobjects

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.todokanai.composepracticenew.ui.model.RemoteProtocolSettings

object AppConstants {

    /** 파일 목록 썸네일 표시 크기. FileHolder 레이아웃 폭과 ImageHolder 디코딩 타깃이 이 값을 공유한다. */
    val THUMBNAIL_SIZE_DP: Dp = 50.dp

    /** 원격 스토리지 접속 정보 입력 시 선택 가능한 파일명 인코딩 목록. 기본값([RemoteProtocolSettings.Ftp.DEFAULT_ENCODING])을 언제나 고를 수 있도록 맨 앞에 둔다. */
    val REMOTE_ENCODING_OPTIONS: List<String> = listOf(RemoteProtocolSettings.Ftp.DEFAULT_ENCODING, "EUC-KR", "ISO-8859-1")
}
