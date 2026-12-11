package com.todokanai.composepracticenew.service

import android.content.Context
import android.content.Intent
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 파일 작업 보호 서비스의 시작 계약. 보호를 요청하는 [FileOperationProtection]만 이 인터페이스로 서비스를 시작한다.
 * 멈추는 쪽은 없다 — 서비스가 진행 중인 작업이 없어진 것을 보고 스스로 멈춘다([SelfStoppingForegroundService]).
 */
interface FileOperationServiceController {
    /** 이미 실행 중이면 onStartCommand만 다시 불린다. */
    fun start(requestId: Int): Boolean
}

@Singleton
class FileOperationServiceControllerImpl @Inject constructor(
    @ApplicationContext private val context: Context
) : FileOperationServiceController {

    override fun start(requestId: Int): Boolean {
        val intent = Intent(context, FileOperationForegroundService::class.java).apply {
            putExtra(FileOperationForegroundService.EXTRA_REQUEST_ID, requestId)
        }
        return context.startForegroundServiceUnlessRefused(intent)
    }
}
