package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.data.ftp.FtpUri
import com.todokanai.composepracticenew.model.NavigateResult
import com.todokanai.composepracticenew.model.RemoteServer

internal class FtpRootNavigator(private val nav: PathNavigator) : RemoteRootNavigator {

    override suspend fun navigateToRoot(server: RemoteServer) {
        val root = FtpUri.of(server.address).value
        check(nav.navigate(root) == NavigateResult.Navigated) { "연결한 서버의 루트 경로를 원격 탐색 저장소가 다루지 않는다(배선 오류): $root" }
    }
}
