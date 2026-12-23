package com.todokanai.composepracticenew.model

/** [EXISTS_AS_OTHER_TYPE]은 폴더의 현재 내용에, [TOO_LONG]·[NOT_ENCODABLE]·[UNVERIFIABLE_LOCATION]은 이름이 놓일 위치의 저장소에 따라 정해지며, 나머지는 이름 자체만으로 정해진다. */
enum class FileNameError {
    BLANK,

    LEADING_OR_TRAILING_WHITESPACE,

    /** 경로 구분자('/' 또는 '\')를 포함한다. */
    CONTAINS_PATH_SEPARATOR,

    /** 화면에 보이지 않는 제어 문자를 포함한다: 제어 문자(C0·DEL·C1), 글자 방향 제어 문자(Unicode Bidi_Control), 줄·문단 구분자(U+2028·U+2029). */
    CONTAINS_CONTROL_CHAR,

    /** 이름 전체가 현재·상위 디렉터리를 뜻하는 예약 이름('.' 또는 '..')이다. */
    RESERVED_NAME,

    /** UTF-8 인코딩 길이가 [com.todokanai.composepracticenew.repository.StorageNameRules]가 정한 이름 길이 한도(바이트)를 넘는다. */
    TOO_LONG,

    /** 지금 연결된 원격 서버에 설정한 문자 인코딩으로 적을 수 없는 글자를 포함한다. 연결돼 있지 않으면 판정하지 않는다. */
    NOT_ENCODABLE,

    /** 같은 폴더에 종류가 다른 항목(파일↔폴더)이 같은 이름으로 있다 — 이름 변경으로 덮어쓸 수 없다. */
    EXISTS_AS_OTHER_TYPE,

    /** 이름이 놓일 위치를 처리하는 저장소가 없어 저장소의 제약을 확인할 수 없다 — 확인하지 못한 이름을 유효로 보고하지 않는다. */
    UNVERIFIABLE_LOCATION
}
