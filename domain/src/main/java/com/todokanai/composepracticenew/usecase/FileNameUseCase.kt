package com.todokanai.composepracticenew.usecase

import com.todokanai.composepracticenew.model.FileNameError
import com.todokanai.composepracticenew.repository.StorageNameRules

/**
 * 사용자가 입력한 파일 이름의 규칙을 정의하는 UseCase.
 * 앱이 모든 저장소에 강제하는 공통 규칙은 [CommonNameRules]로, 길이 한도처럼 저장소의 파일 시스템이 정하는 제약은 [storageNames]로 판정한다.
 * @param storageNames 이름이 놓일 저장소의 제약을 판정하는 규칙 — 로컬·원격 화면마다 다루는 저장소의 규칙을 넘긴다
 */
class FileNameUseCase(private val storageNames: StorageNameRules) {

    fun validate(name: String, location: String, suffix: String = ""): Set<FileNameError> =
        CommonNameRules.violationsOf(name) + storageNames.violationsOf(name + suffix, location)
}
