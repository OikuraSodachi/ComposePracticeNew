# domain

domain 모듈의 모델·저장소 계약·UseCase가 코드만으로 드러나지 않는 근거와 숨은 제약을 적는다. 계약은 각 공개 타입의 KDoc에 있다.

## 압축 파일 내용 보기 (`ArchiveFolder`)

`ArchiveFolder`는 data class가 아니다. 같음 비교가 트리 전체를 재귀로 비교하면 깊이 중첩된 압축 파일에서 스택이 넘친다.

## 작업 실행 (`FileOperationOrchestrator`)

ID 발급과 진행 상태 등록은 `startLock` 하나로 묶는다. 동시에 시작한 작업들이 `progressMap`에 ID 순서대로 나타나고, `progressMap`에 나타나는 시점이 곧 작업 시작이다. `lastInstanceId`는 이 잠금 안에서만 읽고 쓴다. ID는 발급할 때마다 커지므로 나중에 시작한 작업일수록 ID가 크다.

작업은 진행 보고가 던진 취소를 전파한다(계약은 `ProgressListener`). 잡으면 취소한 뒤에도 작업이 이어진다.

## 남은 시간 추정 (`RemainingTimeEstimator`)

지원: 전체 크기나 전체 개수를 아는 단계. 그 밖은 추정하지 않는다.

알려진 한계: 추정은 최근 처리 속도가 이어진다고 본다. 남은 일의 속도가 다르면 어긋난다 — 예: 압축 파일에 추가할 때 기존 내용 복사 중에는 짧게, 다른 파티션 항목과 같은 파티션 항목을 함께 옮길 때는 길게 나온다.

## 작업 질문 (`OperationPrompter`)

질문 하나에 답을 기다리는 시간은 `MAX_QUESTION_ANSWER_WAIT`(6시간)까지다. 넘으면 작업을 실패로 끝낸다 — 답하지 않는 질문이 작업을 끝없이 붙잡지 않도록.

시간 초과(`UnansweredQuestion`)는 CancellationException이다. 작업 구현이 취소와 같은 길로 멈추고, 오케스트레이터가 받아 취소가 아닌 실패로 알린다.

작업은 항목을 차례로 처리하므로 한 작업은 한 번에 하나만 묻는다.

## 알림함 (`NoticeInbox`)

`NoticeDeliveryUseCase.deliver`가 알림을 한 번에 하나만 꺼내므로, 꺼냈는데 보여 주지 못하고 쌓이는 알림이 없어, 표시 수단의 한도를 넘어 버려지는 일이 없다.

## 원격 연결

`RemoteSession`은 data class가 아니다 — 접속 정보(비밀번호 포함)가 `toString`으로 드러나지 않도록.

`RemoteRootNavigator`는 루트 경로를 만드는 일과 그 경로로 이동하는 일을 한 구현에 둔다 — 경로 형식이 탐색 저장소와 어긋날 수 없도록(#445).

## 압축 (`LocalFileOperationUseCase.compress`)

빈 비밀번호는 입력 창이 막고, 창을 지나오면 `ArchivePassword` 생성이 구현 오류로 실패시킨다 — 빈 비밀번호를 "암호화 없음"으로 바꾸면 암호화를 원한 압축을 암호 없이 만든다.

## 이름 충돌 판정 (`ConflictCheckUseCase`)

업로드는 원격 저장소가 "지정한 이름으로, 없을 때만 만들기"를 보장하지 않으므로 확인할 때의 목록으로 판정한다.

확인된 목록을 얻는 일(`FileNavigatorUseCase.verifiedListing`, internal)과 거부 알림을 이 클래스에서만 한다 — 호출부가 미확인 목록으로 판정하거나 거부 처리를 빠뜨릴 수 없도록.

`verifiedListing`은 목록을 요청보다 먼저 읽는다. 목록은 요청이 바뀐 뒤에 만들어지므로, 이 순서에서 둘이 같으면 현재 요청의 목록이다.

규칙을 알 수 없는 저장소의 `StorageNameMatching`이 같은 항목이 될 수 있는 이름을 넓게 묶는 것은, 같은 항목을 다른 이름으로 잘못 보면 확인 없이 덮어쓰기 때문이다.

## 테스트

작업 결과를 호출 직후 확인하는 테스트는 작업 스코프를 `Dispatchers.Unconfined`로 둔다. 작업은 처음 멈추는 지점까지 `launch` 호출 안에서 돌고, 저장소 가짜가 일시 중단하지 않으면 호출이 돌아올 때 작업이 끝나 있어 바로 결과를 확인한다. 가짜에 일시 중단을 넣으면 호출 직후의 확인이 맞지 않는다.

Flow가 내보낸 값을 차례로 확인하는 테스트는 수집기를 `Dispatchers.Unconfined`로 띄운다 — 값을 연달아 바꿔도 중간 값이 합쳐지지 않고 모두 받도록.

`measureArchiveSize`는 중단 지점이 없는 계산이라, 취소 테스트는 시작 전에 자기 작업을 취소해 항목마다의 취소 확인이 계산을 멈추는지 본다.

출발지·목적지 위치 관계를 확인하는 테스트(`LocalSamePathTest`)의 경로 규칙 가짜는 '/'와 무관한 표로 부모를 정한다 — 판정이 경로 문자열을 직접 쪼개지 않음을 함께 확인하도록(#228, #302).
