package com.todokanai.composepracticenew.model

/** 같은 경로라도 이동·새로고침·재연결·공유 재시작마다 [generation]이 달라 서로 다른 요청이 된다. */
data class ListingRequest(val path: String, val generation: Long)
