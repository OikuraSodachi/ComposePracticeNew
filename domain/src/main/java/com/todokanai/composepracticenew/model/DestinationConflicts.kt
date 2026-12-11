package com.todokanai.composepracticenew.model

/** 실행할 목적지를 판정에 쓴 목록의 경로로 고정해, 판정한 폴더와 실행하는 폴더가 달라지지 않게 한다. */
data class DestinationConflicts<T>(val destinationPath: String, val conflicts: List<T>)
