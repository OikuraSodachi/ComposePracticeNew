package com.todokanai.composepracticenew.myobjects

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.todokanai.composepracticenew.ui.model.RemoteProtocolSettings

object AppConstants {

    val THUMBNAIL_SIZE_DP: Dp = 50.dp

    val REMOTE_ENCODING_OPTIONS: List<String> = listOf(RemoteProtocolSettings.Ftp.DEFAULT_ENCODING, "EUC-KR", "ISO-8859-1")
}
