# data

domain 인터페이스의 구현이 코드만으로 드러나지 않는 지원 범위와 근거를 적는다.

## 저장된 원격 서버 (Room, `RemoteStorageRepositoryImpl`)

지원: 기기 저장 공간 부족(`SQLiteFullException`)과 디스크 입출력 오류(`SQLiteDiskIOException`). 쓰기는 실패 결과로 돌려주고, 목록 읽기는 실패를 내보낸 뒤 다시 읽는다(#603). 그 밖은 범위 밖이며 예외로 전파된다 — 예: 제약 위반·마이그레이션 누락(구현 오류), DB 파일 손상.

목록 읽기의 재시도는 `retryOnFailure`로 DataStore(`PreferencesStore`)와 같은 정책을 쓴다. 쓰기가 성공하면 재시도를 기다리지 않고 다시 읽는다 — 저장소가 이미 회복해 있다.
