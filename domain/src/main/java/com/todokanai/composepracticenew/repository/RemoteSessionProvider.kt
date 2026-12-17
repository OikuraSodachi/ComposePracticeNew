package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.model.RemoteSession

interface RemoteSessionProvider {

    /**
     * 잠금 없이 읽는다.
     * @return 연결된 세션의 표지. 연결돼 있지 않으면(연결 작업 중·끊김·종료됨) null
     */
    fun current(): RemoteSession?
}
