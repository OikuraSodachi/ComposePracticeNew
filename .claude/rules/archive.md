---
paths: "**/*Archive*.kt, **/*Zip*.kt, **/*Password*.kt, **/UnzipTarget*.kt, **/ExtractionRoot*.kt, **/FileActionRepository*.kt"
---

# 압축·압축 해제·내용 보기

압축·압축 해제·압축 파일 내용 보기 코드를 쓰거나 고칠 때 지킬 구조 원칙이다.

- 새 형식은 `ArchiveCompressor`(@IntoMap)·`ArchiveExtractor`(@IntoSet) 구현과 DI 등록으로 더한다.
- ZIP 읽기·쓰기는 zip4j 하나로 한다. 예외: 기존 항목을 고치거나 지우며 사본으로 옮기는 일은 `writeEditedZip`이 직접 한다(목록 읽기·쓰기는 zip4j).
- 압축 해제의 비밀번호는 `ArchivePasswordSession`으로만 묻고 확인한다 — 형식별 추출기가 같은 규칙으로 묻도록.
- 분할 압축의 이름 역할은 추출기의 `nameRoleOf`(규칙은 `ArchiveVolumeNames.kt`)가 이름으로만 정한다. 고른 항목을 아카이브 하나로 묶는 판정은 `extractionTargetOf`에서만 하고, `FileActionRepository.unzipAction`은 그 결과를 담은 `UnzipTarget`만 받는다.
- 항목의 위치는 `extractionSegmentsOf` 하나로 정한다 — 압축 해제·내용 보기·고른 항목 복사·압축 파일에 추가·고치기가 같은 판정을 쓰도록. 압축 해제의 항목 생성·건너뜀 집계는 `ArchiveEntryWriter`로만 한다.
- 압축 파일을 바꾸는 쓰기(추가 `ZipArchiveAppend`, 안의 항목 고치기 `ZipArchiveEdit`)는 `ZipArchiveRewrite`의 잠금 안에서 원본을 사본으로 한 번에 교체한다 — 같은 압축 파일의 쓰기가 겹쳐 나중 교체가 앞 쓰기를 지우지 않도록. 내용 보기 자체는 압축 파일을 바꾸지 않는다.
- 압축 파일을 바꾸는 쓰기는 고치거나 지울 기존 항목을 이름이 아니라 목록의 순서로 고른다(`ZipEditPlan`). zip4j의 `removeFiles`·`renameFiles`·`addStream`을 쓰지 않는다 — 이름으로만 골라 다른 항목까지 바꾸거나 지운다(#644·#649). 새 항목은 `appendToZip`으로 이어 쓴다. 새 고치기 작업도 `ZipEditPlan`으로 만든다.
