package com.todokanai.composepracticenew.usecase

import com.todokanai.composepracticenew.model.FileNameError
import com.todokanai.composepracticenew.repository.StorageNameRules

/**
 * 새 폴더·이름 변경·압축 파일명 등 사용자가 입력한 파일 이름의 규칙을 정의하는 UseCase.
 * 앱이 모든 저장소에 강제하는 공통 규칙은 [CommonNameRules]로, 길이 한도처럼 저장소의 파일 시스템이 정하는 제약은 [storageNames]로 판정한다.
 * @param storageNames 이름이 놓일 저장소의 제약을 판정하는 규칙 — 로컬·원격 화면마다 다루는 저장소의 규칙을 넘긴다
 */
class FileNameUseCase(private val storageNames: StorageNameRules) {

    /**
     * 파일 이름을 검증한다.
     * @param name 사용자가 입력한 이름(확장자 포함)
     * @param location 이름이 놓일 저장소의 경로 — 새 항목이면 만들 폴더, 이름 변경이면 그 항목 자신. 저장소의 제약을 고르는 데 쓴다
     * @param suffix 저장 시 이름 뒤에 덧붙는 문자열(예: 압축 파일의 ".zip"). 저장소의 제약은 [name]+[suffix] 기준으로 판정한다
     * @return 위반한 규칙의 집합(공통 규칙, 저장소의 제약 순서). 비어 있으면 유효한 이름이다
     */
    fun validate(name: String, location: String, suffix: String = ""): Set<FileNameError> =
        CommonNameRules.violationsOf(name) + storageNames.violationsOf(name + suffix, location)
}
