---
paths: "**/*Dialog*.kt, **/*ViewModel*.kt, **/*StateHolder*.kt, **/*Frag.kt, **/*ListView.kt"
---

# 다이얼로그 열림 상태

다이얼로그를 새로 만들거나 고칠 때 그 열림 상태를 둘 곳을 정한다.

다이얼로그의 열림 상태는 그 다이얼로그의 대상과 수명이 같은 곳에 둔다(전역 `rules/compose-state.md`, #273). 새 다이얼로그는 대상으로 둘 곳을 고른다:
- 대상이 ViewModel 상태(선택 목록·폴더)면 화면 단위 ViewModel이 보관하는 `ScreenDialogState`.
- 대상이 저장된 데이터(원격 서버 id)면 `rememberSaveable`(`StorageDialogState`).
- 대상이 계산·작업 상태(정보, 충돌 확인, 진행, 업로드 확인)면 그 상태를 가진 ViewModel.
