# data

domain 인터페이스의 구현이 코드만으로 드러나지 않는 지원 범위와 근거를 적는다.

## 저장된 원격 서버 (Room, `RemoteStorageRepositoryImpl`)

지원: 기기 저장 공간 부족(`SQLiteFullException`)과 디스크 입출력 오류(`SQLiteDiskIOException`). 쓰기는 실패 결과로 돌려주고, 목록 읽기는 실패를 내보낸 뒤 다시 읽는다(#603). 그 밖은 범위 밖이며 예외로 전파된다 — 예: 제약 위반(구현 오류).

다음 두 경우는 저장된 서버 목록이 사라지고, 사용자에게 알리지 않는다(#617):
- DB 파일 손상: Room의 open helper 콜백을 재정의하지 않아, 손상을 감지하면 `SupportSQLiteOpenHelper.Callback.onCorruption`의 기본 구현이 DB 파일을 지운다. 감지 시점에 따라 예외가 함께 전파되는지는 확인하지 않았다.
- 마이그레이션 누락: `DatabaseModule`이 `fallbackToDestructiveMigration()`을 써서, 최신 스키마로 가는 마이그레이션이 없으면 테이블을 지우고 다시 만든다.

목록 읽기의 재시도는 `retryOnFailure`로 DataStore(`PreferencesStore`)와 같은 정책을 쓰고, 쓰기 성공을 `successes`로 넘긴다.

## 설정 저장소 (`PreferencesStore`)

`accessSuccesses`는 `data`보다 먼저 선언한다 — `data`의 공유 수집이 생성자에서 시작해 이 값을 읽는다.

## 실패 뒤 다시 수집 (`retryOnFailure`)

기다리는 동안 `successes`가 바뀌면 타이머를 기다리지 않고 다시 수집한다 — 다른 접근(쓰기 등)이 성공했다면 저장소가 이미 회복해 있어, 타이머가 끝날 때까지 실패를 보일 이유가 없다.

`onFailure`를 실패마다 부르는 것은 언제 알릴지를 소비자가 정하게 하려는 것이다 — 저장된 원격 서버 목록은 원인이 바뀌면 다시 표시하고, `PreferencesStore`는 실패 구간마다 한 번 알린다. 버린 대안: 실패 구간의 첫 실패에만 부르고 저장소가 원인 변화를 따로 알리는 것. 저장소가 이후 원인을 받을 경로가 없고, 앞에서 실패를 값으로 내보내면 실패 횟수가 0으로 돌아가 대기 시간이 늘지 않는다.

대기 시간을 정하는 실패 횟수는 `retryWhen`의 `attempt`를 쓰지 않고 따로 센다 — `attempt`는 수집 전체에서 세어, 값을 받아 회복해도 0으로 돌아가지 않는다.
