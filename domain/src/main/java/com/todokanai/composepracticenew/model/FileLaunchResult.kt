package com.todokanai.composepracticenew.model

sealed interface FileLaunchResult {
    data object Launched : FileLaunchResult

    /** 파일 형식을 알 수 없으면 열지 않는 것은 열 수 없는 앱에 넘기지 않기 위해서다. */
    data object UnknownType : FileLaunchResult

    data object NoHandler : FileLaunchResult

    /** 이 형식을 여는 앱이 있지만 이 앱이 여는 것을 허용하지 않았다(권한 요구·비공개 등). */
    data object Refused : FileLaunchResult
}
