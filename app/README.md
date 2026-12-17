# app

화면·ViewModel의 동작 중 코드만으로 드러나지 않는 근거를 적는다.

## 저장소 화면 (`StorageViewModel`)

원격 서버 목록은 읽기에 실패하거나 화면이 다시 구독해도 마지막으로 읽은 목록(`lastLoadedRemoteStorageList`)을 남긴다 — 그 목록에서 연 수정·삭제 다이얼로그가 입력 중에 닫히지 않도록. 그래서 목록 상태는 구독마다 새로 시작하지 않고 `uiState`가 들고 있는 값에서 이어 센다. `uiState`는 `WhileSubscribed`라 화면이 5초 넘게 떠나 있으면 다시 시작한다(#603).
