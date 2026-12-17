package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.model.RemoteStorageWriteFailureAlert

/** 저장된 원격 서버를 바꾸지 못한 실패를 화면이 꺼내 알리게 한다. 실패한 순간 받을 화면이 없어도 알림을 잃지 않도록 알림함으로 둔다. 넣는 쪽 계약은 [RemoteStorageWriteFailureReporter]다. */
interface RemoteStorageWriteFailureRepository : NoticeInbox<RemoteStorageWriteFailureAlert>
