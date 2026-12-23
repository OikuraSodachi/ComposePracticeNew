# domain

domain 모듈의 모델·저장소 계약·UseCase가 코드만으로 드러나지 않는 근거와 숨은 제약을 적는다. 계약은 각 공개 타입의 KDoc에 있다.

## 압축 파일 내용 보기 (`ArchiveEntry`, `ArchiveEntryKey`, `ArchiveFolder`)

폴더가 아닌 항목은 이름이 아니라 항목 목록의 순번(`ArchiveEntryKey.Item`·`UnsafePath`)으로 가리킨다. 압축 파일에는 이름이 같은 파일이 여럿 있을 수 있다.

압축 해제 위치 밖을 가리키는 경로 항목의 키(`ArchiveEntryKey.UnsafePath`)를 `Item`과 다른 타입으로 둔 것은, 위치가 정해지지 않아 이름 변경·이동을 할 수 없기 때문이다(#673).

폴더는 순번이 아니라 이름(`ArchiveEntryKey.Folder`)으로 가리킨다. 폴더 항목이 없는 형식은 안쪽 항목의 경로로 폴더를 만들어, 그 폴더에는 순번이 없다. 다른 폴더의 같은 이름 폴더와 구분하지 않는 것은 선택을 한 폴더 안에서만 하기 때문이다.

`ArchiveFolder`는 data class가 아니다. 같음 비교가 트리 전체를 재귀로 비교하면 깊이 중첩된 압축 파일에서 스택이 넘친다.

`measureArchiveSize`는 재귀하지 않는다 — 깊이 중첩된 폴더에서 스택이 넘치지 않도록. 압축 파일이 적은 크기는 검증되지 않아 합이 Long을 넘칠 수 있으므로, 넘친 값 대신 `ArchiveSizeMeasurement.Overflow`로 알린다.

UTF-8 표시가 없는 항목에 ASCII 밖의 글자를 넣지 않는 것(`FailureReason.ArchiveEntryNameEncodingUnsupported`)은, 넣으면 표시대로 읽는 다른 도구에서 이름이 깨지기 때문이다.

## 진행 보고 (`ProgressState`, `ProgressPhase`)

작업은 진행 단계(`ProgressPhase`)만 보고하고, 작업 종류(`ProgressState.operationType`)는 작업을 실행한 `FileOperationOrchestrator`가 붙인다.

`ProgressPhase`를 단계마다 다른 타입으로 둔 것은, 한 상태에 모든 값을 nullable로 담으면 있을 수 없는 조합(항목 수만 있고 전체가 없는 진행 등)도 표현되기 때문이다.

비밀번호 확인 단계(`IndeterminatePhase.CheckingPassword`)가 진행량을 세지 않는 것은, 확인할 항목에 닿기까지 앞 항목을 모두 풀어야 하는 형식(solid RAR)이 있어 오래 걸리고 양을 셀 수 없기 때문이다.

## 작업 실행 (`FileOperationOrchestrator`)

작업 인스턴스 ID는 이 클래스만 발급한다. 진행 핸들·완료 콜백·실행 엔진을 클래스 안에 private으로 두어, 작업은 `launch`·`launchInstant`·`launchAsking`으로만 띄우고 같은 모듈 안에서도 발급하지 않은 ID로 작업을 띄울 수 없다.

ID 발급과 진행 상태 등록은 `startLock` 하나로 묶는다. 동시에 시작한 작업들이 `progressMap`에 ID 순서대로 나타나고, `progressMap`에 나타나는 시점이 곧 작업 시작이다. `lastInstanceId`는 이 잠금 안에서만 읽고 쓴다. ID는 발급할 때마다 커지므로 나중에 시작한 작업일수록 ID가 크다.

작업은 진행 보고가 던진 취소를 전파한다(계약은 `ProgressListener`). 일시 중단 없이 진행하는 작업은 진행 보고에서만 취소를 알 수 있어, 잡으면 취소한 뒤에도 작업이 이어진다. 진행 보고는 작업이 고른 스레드에서 일시 중단 없이 불리므로, 오케스트레이터는 그 작업의 Job을 잡아 두고 그것으로 취소를 확인한다.

작업이 던진 예외는 구현 오류지만, 작업 하나 때문에 앱 수명 스코프가 무너지지 않도록 `launchOperation` 한 곳에서만 실패로 바꿔 그 작업만 끝낸다. 결과 보고는 그 경계 밖에서 한 번만 한다 — 보고 중 예외를 작업 실패로 바꾸면 이미 완료를 알린 작업을 실패로 또 알리게 된다(#365). Job은 실행 중인 작업 표에 넣은 뒤에 시작한다 — 시작하자마자 온 취소 요청도 찾을 수 있도록.

구현 오류의 예외 메시지는 실패 원인(`FailureReason.Unexpected`)에 싣지 않는다. 사용자에게 의미가 없으며, 원인을 찾을 단서는 `UnexpectedFailureRecorder`의 기록에만 남는다. 목록 조회의 경계(`FileListFlowProducer.load`)도 같은 정책이다.

알림 메시지의 종류(`OperationNoticeKind`)는 `NoticeMessage.kind`가 내용으로만 정한다 — 맡기는 쪽이 고르지 않도록(#461). 새 메시지를 더하면 그 exhaustive `when`이 종류를 정하라고 알려 준다. 취소(`NoticeMessage.Cancelled`)는 사용자가 요청한 결과이므로 완료와 같은 종류다.

`FileOperationType.REMOTE_DELETE`를 로컬 `DELETE`와 나눈 것은, 문구는 같아도 진행 알림을 누르면 원격 화면으로 가야 하기 때문이다(#466).

압축 파일 안의 항목 고치기(`ArchiveEditUseCase`)는 압축 파일 전체를 다시 쓰므로 진행 표시가 있는 작업으로 실행한다.

## 작업 질문 (`OperationPrompter`)

질문 하나에 답을 기다리는 시간은 `MAX_QUESTION_ANSWER_WAIT`(6시간)까지다. 넘으면 작업을 실패로 끝낸다 — 답하지 않는 질문이 작업을 끝없이 붙잡지 않도록.

시간 초과(`UnansweredQuestion`)는 CancellationException이다. 작업 구현이 취소와 같은 길로 멈추고, 오케스트레이터가 받아 취소가 아닌 실패로 알린다.

작업은 항목을 차례로 처리하므로 한 작업은 한 번에 하나만 묻는다.

충돌만 묻는 작업에는 `WriteConflictResolver`만 넘긴다(`OperationPrompts`를 넘기지 않는다) — 비밀번호를 묻지 않는 작업의 계약이 비밀번호 통로에 묶이지 않도록.

## 알림함 (`NoticeInbox`)

`NoticeDelivery.deliver`가 알림을 한 번에 하나만 꺼내므로, 꺼냈는데 보여 주지 못하고 쌓이는 알림이 없어, 표시 수단의 한도를 넘어 버려지는 일이 없다.

## 원격 연결

예기치 않은 끊김은 사건이 아니라 `RemoteConnectionState.Lost` 상태로 남는다 — 끊긴 뒤에 관찰을 시작한 쪽도 알 수 있도록. 연결된 상태(`Connected`)는 연결한 서버를 함께 담는다 — 연결 여부와 서버가 따로 바뀌어 어긋나지 않도록.

`RemoteSession`은 data class가 아니다 — 접속 정보(비밀번호 포함)가 `toString`으로 드러나지 않도록.

연결 종료는 앱이 요청한 종료(`RemoteDisconnectUseCase`)와 보호를 잃었을 때의 끊김 종료(`RemoteConnectionDropUseCase`)로 나누고, 상태만 읽는 쪽(`RemoteConnectionStateUseCase`)은 연결을 끝낼 수 없다(#453). 저장소 계약도 상태(`RemoteConnectionRepository`)와 명령(`RemoteConnectionController`)으로 나눈다(#679).

`RemoteConnectionUseCase`는 연결(`RemoteConnectionController`)과 루트 이동(`RemoteRootNavigator`)을 따로 받는다 — 탐색 계약이 연결 수명주기를 알지 않도록. 연결 전 포트 검사는 입력 검증이 생기기 전에 저장된 접속 정보 때문에 한다.

`RemoteRootNavigator`는 루트 경로를 만드는 일과 그 경로로 이동하는 일을 한 구현에 둔다 — 경로 형식이 탐색 저장소와 어긋날 수 없도록(#445). 이동을 거부하는 결과가 없는 것은, 루트에 접근할 권한이 없을 때 목록 조회 실패로 드러내 연결을 유지한 채 다시 시도할 수 있게 하기 위해서다.

원격 삭제(`RemoteFileOperationUseCase.deleteRemote`)를 진행 표시·보호·취소가 있는 작업으로 실행하는 것은, 폴더 삭제가 하위 항목 수에 비례해 오래 걸릴 수 있기 때문이다(#334).

## 이름 규칙 (`CommonNameRules`)

글자 방향 제어 문자(Unicode PropList의 Bidi_Control 속성 전체)를 거부한다. 이름에 들어가면 "report[U+202E]fdp.apk"가 화면에 "reportkpa.pdf"로 보이는 것처럼 실제 확장자를 위장할 수 있다.

줄 구분자(U+2028)와 문단 구분자(U+2029)를 거부한다. 제어 문자 '\n'처럼 화면에서 줄을 바꾼다.

폭 없는 문자(ZWJ U+200D, ZWNJ U+200C 등)는 거부하지 않는다. 이모지·일부 문자 체계의 정상 이름에 쓰이므로, Unicode Cf 범주 전체를 거부하지 않는다.

## 압축 (`LocalFileOperationUseCase.compress`)

빈 비밀번호는 입력 창이 막고, `compress`에 닿으면 구현 오류로 실패시킨다 — 빈 비밀번호를 "암호화 없음"으로 바꾸면 암호화를 원한 압축을 암호 없이 만든다.

## 이름 충돌 판정 (`ConflictCheckUseCase`)

업로드는 원격 저장소가 "지정한 이름으로, 없을 때만 만들기"를 보장하지 않으므로 확인할 때의 목록으로 판정한다.

확인된 목록을 얻는 일(`FileNavigatorUseCase.verifiedListing`, internal)과 거부 알림을 이 클래스에서만 한다 — 호출부가 미확인 목록으로 판정하거나 거부 처리를 빠뜨릴 수 없도록. `verifiedListing`은 항목과 요청을 함께 돌려줘, 판정한 목록의 경로를 그대로 실행 목적지로 쓰게 한다.

`verifiedListing`은 목록을 요청보다 먼저 읽는다. 목록은 요청이 바뀐 뒤에 만들어지므로, 이 순서에서 둘이 같으면 현재 요청의 목록이다.

비교 값 캐시(`lastListingKeys`)는 목록 인스턴스가 같으면 그대로 쓴다. 목록은 불변이고 새 조회마다 새 인스턴스이기 때문이다. 불변 값 하나만 바꿔 넣으므로 동시에 불려도 두 번 구할 뿐이다.

입력 중 미리 보기(`previewRenameConflict`)가 거부를 알리지 않는 것은 입력할 때마다 불려, 알리면 같은 오류가 반복 표시되기 때문이다.

이름 변경 판정(`ConflictRules.renameConflict`): 이름이 정확히 같은 항목은 어느 저장소에서든 같은 항목이므로 그 종류로 정한다. 비교 값만 같은 항목은 같은 항목일 수도 있을 뿐이어서, 같은 종류가 있으면 덮어쓸 수 있으므로 확인 대상으로 보고, 다른 종류뿐이면 충돌로 보지 않는다 — 덮어쓰지 않는 실행은 그 저장소가 같은 항목으로 다루면 실패하고 아니면 성공한다.

규칙을 알 수 없는 저장소의 `StorageNameMatching`이 같은 항목이 될 수 있는 이름을 넓게 묶는 것은, 같은 항목을 다른 이름으로 잘못 보면 확인 없이 덮어쓰기 때문이다.

함께 올리는 항목끼리의 겹침(`UploadConflictCheckUseCase`)을 찾는 것은, 원본에서는 다른 이름이어도 목적지에서 같은 항목이 되면 뒤에 올린 항목이 앞의 항목을 덮어쓰기 때문이다. 목적지가 실제로 두 이름을 합치는지는 판정하지 않는다(#323).

같은 이름 위로 이름을 바꿀 때 일어나는 일(`RenameOverwrite`)은 저장소의 동작이므로 이름 변경을 실행하는 UseCase가 정하고, 확인 다이얼로그는 그 값으로 문구만 고른다(#447).

읽지 못한 항목이 있는 목록(`DirectoryListing.Loaded.isComplete`가 false)으로는 판정하지 않고 거부를 알린다 — 빠진 항목과 같은 이름을 묻지 않고 덮어쓰지 않도록(#255).

## 검색·열기

`SearchQuery`가 이름과 검색어를 NFC로 맞춰 비교하는 것은, 같은 글자도 조합형(NFD — macOS에서 만든 한글 이름 등)과 완성형(NFC — 키보드 입력)으로 다르게 저장될 수 있기 때문이다. `SearchQuery.of`가 빈 검색어에 null을 돌려주는 것은 모든 항목과 맞는 검색이 시작되지 않도록이다.

`FileSearchUseCase.openLocation`이 상위 폴더가 없는 항목을 거부로 돌려주지 않고 구현 오류로 실패하는 것은, 거부로 돌려주면 탐색 저장소를 거치지 않아 아무도 알리지 않는 거부가 되기 때문이다.

형식을 알 수 없는 파일을 열지 않는 것(`FileLaunchResult.UnknownType`)은 열 수 없는 앱에 넘기지 않기 위해서다.

## 목록 조회 (`DirectoryListing`)

`DirectoryListing`은 목록이 어느 조회 요청(`ListingRequest`)의 것인지와 조회 결과를 한 값으로 묶는다 — 조회 실패·조회 중을 빈 폴더와 구분하고, 다른 요청의 목록과 섞이지 않도록.

## 테스트

작업 결과를 호출 직후 확인하는 테스트는 작업 스코프를 `Dispatchers.Unconfined`로 둔다. 작업은 처음 멈추는 지점까지 `launch` 호출 안에서 돌고, 저장소 가짜가 일시 중단하지 않으면 호출이 돌아올 때 작업이 끝나 있어 바로 결과를 확인한다. 가짜에 일시 중단을 넣으면 호출 직후의 확인이 맞지 않는다. 진행 중 상태를 보는 테스트는 `CompletableDeferred`로 작업을 멈춰 둔다.

Flow가 내보낸 값을 차례로 확인하는 테스트는 수집기를 `Dispatchers.Unconfined`로 띄운다 — 값을 연달아 바꿔도 중간 값이 합쳐지지 않고 모두 받도록.

`measureArchiveSize`는 중단 지점이 없는 계산이라, 취소 테스트는 시작 전에 자기 작업을 취소해 항목마다의 취소 확인이 계산을 멈추는지 본다.

출발지·목적지 위치 관계를 확인하는 테스트(`LocalSamePathTest`)의 경로 규칙 가짜는 '/'와 무관한 표로 부모를 정한다 — 판정이 경로 문자열을 직접 쪼개지 않음을 함께 확인하도록(#228, #302).
