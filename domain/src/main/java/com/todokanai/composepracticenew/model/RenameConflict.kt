package com.todokanai.composepracticenew.model

enum class RenameConflict {
    /** 같은 이름의 다른 항목이 없다(같을 수도 있는 이름의 다른 종류 항목만 있는 경우 포함). 덮어쓰지 않고 이름을 바꾼다. */
    NONE,
    /** 파일을 같은 이름의 기존 파일 위로 바꾼다. 확인 후 기존 파일을 덮어쓴다. */
    FILE,
    /** 폴더를 같은 이름의 기존 폴더 위로 바꾼다. 확인 후 두 폴더를 합친다(겹치는 항목은 덮어쓰고 나머지는 유지). */
    FOLDER,
    /** 파일과 폴더처럼 종류가 다른 항목이 정확히 같은 이름으로 있다. 이름을 바꿀 수 없다. */
    TYPE_MISMATCH,
}
