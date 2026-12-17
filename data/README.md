# data

domain 인터페이스의 구현이 코드만으로 드러나지 않는 지원 범위와 근거를 적는다.

## 저장된 원격 서버 (Room, `RemoteStorageRepositoryImpl`)

지원: 기기 저장 공간 부족(`SQLiteFullException`)과 디스크 입출력 오류(`SQLiteDiskIOException`). 쓰기는 실패 결과로 돌려주고, 목록 읽기는 실패를 내보낸 뒤 다시 읽는다(#603). 그 밖은 범위 밖이며 예외로 전파된다 — 예: 제약 위반(구현 오류).

다음 두 경우는 저장된 서버 목록이 사라지고, 사용자에게 알리지 않는다(#617):
- DB 파일 손상: Room의 open helper 콜백을 재정의하지 않아, 손상을 감지하면 `SupportSQLiteOpenHelper.Callback.onCorruption`의 기본 구현이 DB 파일을 지운다. 감지 시점에 따라 예외가 함께 전파되는지는 확인하지 않았다.
- 마이그레이션 누락: `DatabaseModule`이 `fallbackToDestructiveMigration()`을 써서, 최신 스키마로 가는 마이그레이션이 없으면 테이블을 지우고 다시 만든다.

목록 읽기의 재시도는 `retryOnFailure`로 DataStore(`PreferencesStore`)와 같은 정책을 쓰고, 쓰기 성공을 `successes`로 넘긴다.

## 압축 파일 라이브러리의 실패 (`openZipFile`, `loadSevenZip`)

지원: zip4j가 손상된 ZIP의 헤더(중앙 디렉터리)를 IOException이 아닌 예외로 알리는 경우, 7-Zip 네이티브 라이브러리를 불러오지 못한 기기. 앞의 것은 읽지 못하는 압축 파일(`UnreadableArchive`), 뒤의 것은 `ArchiveLibraryUnavailable`로 알린다(#600). 그 밖은 범위 밖이다 — 예: 항목 내용을 풀다 라이브러리가 던진 IOException이 아닌 예외. 작업 실행 경계가 예상하지 못한 실패로 알린다.

`openZipFile`은 여는 자리에서 헤더를 읽는다. zip4j는 헤더를 처음 접근할 때 읽으므로, 미루면 접근하는 곳마다 변환이 필요하다. 변환은 헤더를 읽는 호출만 감싼다. 넓히면 앱의 구현 오류도 손상된 압축 파일로 보인다.

`openZipFile`은 없는 파일과 0바이트 파일을 먼저 거른다. zip4j는 이 둘을 새로 만들 빈 아카이브로 열어, 항목 없는 성공으로 끝난다.

`loadSevenZip`은 아카이브를 열기 전에 라이브러리를 직접 초기화한다. 열기가 부르는 자동 초기화는 실패를 RuntimeException으로 감싸 알려, 구현 오류와 구분할 수 없다.

## 설정 저장소 (`PreferencesStore`)

`accessSuccesses`는 `data`보다 먼저 선언한다 — `data`의 공유 수집이 생성자에서 시작해 이 값을 읽는다.

## 실패 뒤 다시 수집 (`retryOnFailure`)

기다리는 동안 `successes`가 바뀌면 타이머를 기다리지 않고 다시 수집한다 — 다른 접근(쓰기 등)이 성공했다면 저장소가 이미 회복해 있어, 타이머가 끝날 때까지 실패를 보일 이유가 없다.

`onFailure`를 실패 구간의 첫 실패에만 부르는 안은 버렸다. 그러면 저장소가 이후 실패의 원인을 받을 경로가 없고, 이를 피하려고 `retryOnFailure`보다 위에서 실패를 값으로 바꿔 내보내면 `onEach`가 실패 횟수를 0으로 돌려 대기 시간이 늘지 않는다.

대기 시간을 정하는 실패 횟수는 `retryWhen`의 `attempt`를 쓰지 않고 따로 센다 — `attempt`는 수집 전체에서 세어, 값을 받아 회복해도 0으로 돌아가지 않는다.
