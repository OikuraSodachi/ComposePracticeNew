# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project Overview

A File Manager app built with Jetpack Compose (Android).

## Architecture

**Single Activity + Compose, MVVM + Hilt DI.**

SOLID 원칙을 준수한다.

### Modules

- `domain`: 모델·Repository 인터페이스·UseCase (순수 Kotlin).
- `data`: domain 인터페이스의 구현과 그 Hilt 모듈.
- `fileExplorer`: '/' 구분 경로 도우미(`defaultDisplayName`, `defaultParentPath`). data만 의존하는 JVM 모듈이다. 저장소에서 읽은 항목 모델(`FileEntry`)은 그 모델을 만들고 쓰는 data에 있다.
- `core`: 여러 모듈이 함께 쓰는 DI 한정자(`@ApplicationScope`, `@RemoteNavigator`). javax.inject만 쓰는 JVM 모듈이다.
- `inputpolicy`·`inputpolicy-compose`: 연타 등 반복 입력의 처리 프리셋(Once·DropUnlessResumed·Exhaust·Latest·Settle, 고르기는 `inputpolicy/README.md`). 다른 프로젝트에서도 쓰도록 앱 코드를 참조하지 않는다 — `inputpolicy`는 코루틴만 쓰는 JVM 모듈, `inputpolicy-compose`는 그 위의 Compose·Lifecycle Android library다.
- `notification-ids`: 프로세스를 넘어서도 겹치지 않는 알림 id(`NotificationIds`)와 이전 프로세스가 만든 알림 intent를 가려내는 값(`NotificationProcessToken`). 다른 프로젝트에서도 쓰도록 앱 코드를 참조하지 않는 JVM 모듈이다(`notification-ids/README.md`).
- `app`: 화면·서비스·DI 조립. data는 `runtimeOnly`로만 의존한다. Hilt는 집계 태스크로 data의 모듈을 찾으므로, app 코드는 data의 클래스·리소스를 컴파일 단계에서 참조할 수 없다. app과 data가 함께 써야 하는 것은 `domain`이나 `core`에 둔다.

### Global State — `@Singleton` Repositories

Cross-ViewModel reactive state is exposed as `StateFlow` by singleton-scoped repository instances in the data module:

| Repository | Key State | Purpose |
|---|---|---|
| `FileExplorerRepositoryImpl` (local, `@ArchivePickerNavigator`, `@RemoteNavigator` instances) | `currentPath`, `directoryListing` | Navigation and directory listing |
| `ProgressTracker` | `progressMap` | Ongoing operation progress |
| `StorageVolumeRepositoryImpl` | `storageList` | Available storage volumes |

`navigate(path)` is the canonical way to navigate — it sets `currentPath` (and thus `FileNavigatorUseCase.dirTree`, derived from it) and a new `ListingRequest`; `directoryListing` follows asynchronously as the result of that request.

이동 거부는 탐색 저장소가 직접 알린다(`FileNavigatorRepository.navigate`). 부르는 곳은 알리지 않고, 이동 뒤에 할 일이 있을 때만 `NavigateResult`를 본다.

`directoryListing` is a `DirectoryListing` state (`NoPath` / `Loading` / `Loaded` / `Failed`), never a bare list: a listing failure must not appear as an empty directory.

- 목록 상태는 `ListingRequest`에 묶인다 — 같은 경로라도 이전 요청의 `Loaded`는 현재 목록이 아니다.
- 이름 충돌 판정의 원칙(로컬 쓰기는 쓰는 시점의 파일 시스템, 업로드·이름 변경은 목록)은 `.claude/rules/write-conflicts.md`에 있다 — 해당 코드를 다룰 때 자동으로 로드된다.

### Navigation (`navigation/NavController.kt`)

`STORAGE` 밖에 `FILE_BROWSER_GRAPH`(`FILE_LIST`, `REMOTE_FILE_LIST`)가 있다. 그래프 스코프와 백스택 모양(들어온 경로마다 다른 것이 의도된 동작이다)은 `AppNavHost` KDoc에, 압축 파일 내용 보기 안의 고르는 화면은 `ArchiveViewDestination` KDoc에 있다.

연타 입력의 이 앱 적용과 화면 일회성 요청(`PendingRequest`)은 `.claude/rules/navigation.md`에 있다 — 해당 코드를 다룰 때 자동으로 로드된다.

### UI Modes (`ui/model/SelectMode`)

선택 모드는 sealed 타입이다. 화면별로 가능한 모드는 `LocalSelectMode` / `RemoteSelectMode`로, 확인 버튼을 갖는 모드는 `ConfirmMode`(라벨 `labelRes`)로 타입을 좁혀 불가능한 조합을 컴파일 단계에서 배제한다.

선택 상태(`SelectionState`)를 다루는 원칙은 `.claude/rules/selection-state.md`에 있다 — 해당 코드를 다룰 때 자동으로 로드된다.

### Dialog State

다이얼로그의 열림 상태를 둘 곳(대상과 수명이 같은 곳)은 `.claude/rules/dialog-state.md`에 있다 — 해당 코드를 다룰 때 자동으로 로드된다.

### File Operations

- 로컬: `LocalFileOperationUseCase` → `FileActionRepository`(`FileActionRepositoryImpl`). 구현은 작업 단위 클래스(`LocalTreeTransfer`, `LocalArchiveCompression` + 형식별 `ArchiveCompressor`(@IntoMap, 키는 domain `ArchiveFormat`), `LocalArchiveExtraction` + 형식별 `ArchiveExtractor`(@IntoSet, 항목 생성·건너뜀 집계는 공통 `ArchiveEntryWriter`로만), `LocalEntryMutator`)로 나뉘고, `FileActionRepositoryImpl`이 이들에 직접 맡긴다(사이에 data source 인터페이스를 두지 않는다 — 교체 지점은 `FileActionRepository` 바인딩).
- 압축·압축 해제(비밀번호, 분할 압축)·압축 파일 내용 보기(`ArchiveViewUseCase` → `ArchiveContentRepository`, 화면 `ARCHIVE_VIEW`)의 원칙은 `.claude/rules/archive.md`에 있다 — 해당 코드를 다룰 때 자동으로 로드된다.
- 원격: `RemoteFileOperationUseCase` → `RemoteFileTransferRepository` / `RemoteFileMutationRepository` (FTP 구현: `FtpRepositoryImpl`). 원격 작업은 실행을 요청할 때 지금의 원격 세션에 묶인다(`RemoteFileOperationUseCase`, `RemoteSession`).
- 실행·진행 보고·완료/실패 처리는 `FileOperationOrchestrator`가 담당하며, 작업 인스턴스 ID도 여기서만 발급한다.
- 진행 표시 작업의 저장소 계약(대상 전체를 한 번에), 진행 상태·사용자 알림의 의존 방향, 진행 단계를 받는 방식은 `.claude/rules/progress-notices.md`에 있다 — 해당 코드를 다룰 때 자동으로 로드된다.
- 화면이 꺼내 알릴 때까지 보관하는 알림은 `NoticeInbox`로 만들고, 화면 호스트(`AppNoticeHost`) 한곳에서 꺼내 알린다.
- 작업 종류는 `FileOperationType` enum이며, 레이어별 표시 문자열은 enum에 대한 exhaustive `when`으로 매핑한다.
- 파일 입출력(로컬·원격 작업, 목록 조회)의 실패는 예외가 아니라 domain `IoResult`(`Success` / `ItemFailed` / `PartiallyFailed` / `ConnectionLost`)로 돌려준다. 받는 쪽은 exhaustive `when`으로 처리한다. 예외는 취소·구현 오류에만 쓰며, 앱 수명 흐름을 지키기 위해 결과로 바꾸는 곳은 `launchOperation`과 `FileListFlowProducer.load` 두 경계뿐이다. 두 경계는 예외를 기록하고(작업은 domain `UnexpectedFailureRecorder`) 내부 예외 메시지 없이 일반 실패 문구로 알린다.
- 실패는 문장이 아니라 원인(domain sealed `FailureReason`)을 담는다(#218). 서버 응답·예외 메시지처럼 번역하지 않는 값은 원인의 필드로 담고, 문구는 app의 `failureTextOf`가 원인마다 문자열 리소스로 만든다. 원격 원인은 프로토콜 명령 대신 작업 단계(`RemoteStep`)로 나눈다.
- 여러 항목 작업은 `forEachCollectingFailures`로 실패를 모은다. `ConnectionLost`면 남은 항목을 시도하지 않는다. 부분 실패(`PartiallyFailed`)는 머리말을 담지 않으며, 머리말은 알리는 쪽(app)이 작업 종류로 정한다 — 안쪽 수집의 머리말은 평탄화되며 버려지므로.
- FTP 구현의 원칙(지원 범위, 응답 해석, 세션, 데이터 연결)은 `.claude/rules/ftp.md`에 있다 — FTP 코드·테스트를 다룰 때 자동으로 로드된다.
- 원격 연결 상태(`RemoteConnectionState`)와 연결 시작·원격 화면 진입의 원칙은 `.claude/rules/remote-connection.md`에 있다 — 해당 코드를 다룰 때 자동으로 로드된다.
- 포그라운드 서비스(연결 유지·파일 작업 보호)의 원칙은 `.claude/rules/foreground-service.md`에 있다 — 해당 코드를 다룰 때 자동으로 로드된다.
- 로컬 트리 순회·심볼릭 링크·남은 파일 정리·로컬 입출력 실패 변환·파일 교체의 원칙은 `.claude/rules/local-tree.md`에 있다 — 해당 코드를 다룰 때 자동으로 로드된다.

### Data Layer

- **DataStore** (`data/datastore/DataStoreRepository`): 소비자는 `SortPreferenceRepository` 인터페이스로만 의존한다. 원격 연결은 저장하지 않는다(연결을 시작하는 조건은 `.claude/rules/remote-connection.md`).
- **설정 저장소 실패**: DataStore 접근의 실행 위치·재시도·실패 정책은 `PreferencesStore` 한 곳에서 정한다.
- **`DataConverter`**: Sorts raw `FileEntry` lists and maps them to domain `FileHolderItem` (원시값만 보유). 크기·날짜 표시 문자열 포맷은 app 레이어 UI 모델(`ui/model/FileHolderItem.from`, `StorageHolderItem.from`)이 담당한다.

### `MyApplication`

static `appContext`는 제거됨 — 모든 Context 의존은 Hilt `@ApplicationContext` 주입으로 처리.

### Independent Utility Functions (`tools/independent/`)

Top-level `_td`-suffixed functions are pure/standalone helpers: 크기 표시 형식(`readableFileSize_td`)은 app `FileSizeFormat.kt`에 있다. The `_td` suffix marks them as authored by Todokanai and free of framework dependencies.

## Domain Module Design Principles

- domain 모듈의 Repository 인터페이스와 UseCase는 로컬 파일시스템뿐 아니라 NAS 등 원격 스토리지도 구현체로 교체할 수 있도록 Android/로컬 I/O에 직접 의존하지 않는다.
- 파일 경로는 `String` (절대 경로 또는 URI 문자열)으로 추상화하여 원격 경로도 동일하게 표현할 수 있도록 한다.
- domain과 app은 경로를 합성·분해하지 않는다(구분자를 가정하지 않는다). 저장소 계약은 목적지를 "디렉터리 + 이름"으로 받아 경로를 구현이 만들고, 항목 이름은 목록이 준 `FileHolderItem.name`을, 부모·표시 이름은 `StoragePathRules.getParentPath` / `displayNameOf`(탐색 상태와 분리된 경로 규칙, 구현은 저장소별 `PathRuleFileSystem`)를 쓴다. 예외는 실패 메시지용 표시 경로(`FailedItem.path`)뿐이다.
- 사용자가 입력한 이름의 규칙은 둘로 나뉜다: 앱이 모든 저장소에 강제하는 공통 규칙은 `FileNameUseCase`, 저장소의 파일 시스템이 정하는 제약(길이 한도 등)은 이름이 놓일 위치로 고르는 `StorageNameRules`(구현 `FileSystemNameRules` → 경로별 `NameRuleFileSystem.nameViolationsOf`, 로컬·원격 화면별 바인딩)가 판정한다. 위치는 새 항목이면 만들 폴더, 이름 변경이면 그 항목 자신이다.
- 원격 스토리지 구현체는 data 모듈에 별도 클래스로 작성하고, Hilt 바인딩만 교체하여 전환 가능하게 유지한다.
- 저장된 원격 서버는 `RemoteStorageItem.settings`(sealed `RemoteProtocolSettings`)로 프로토콜과 그 프로토콜의 설정을 함께 갖는다. 프로토콜을 추가하면 exhaustive `when`이 처리할 곳을 컴파일 오류로 알려 준다. 여러 프로토콜의 동시 지원은 범위 밖이며, 두 번째 프로토콜을 구현할 때 저장 항목의 프로토콜로 구현을 고르는 라우터를 함께 추가한다.

## Feature Roadmap

See [ROADMAP.md](ROADMAP.md).

## Compose Configuration

- **Strong Skipping** is enabled. All `@Composable` functions benefit from strong-skipping optimization — unstable parameters no longer unconditionally force recomposition. Avoid adding `@Stable`/`@Immutable` annotations solely to enable skipping; strong skipping already covers the common case.

## Key Conventions

- 정렬 모드는 domain `SortMode` enum이며(저장 식별자 `id`의 규칙은 그 KDoc), 표시 문구는 app 레이어 exhaustive `when` → 문자열 리소스로 매핑한다.
- Compose "fragments" (`*Frag`) are stateless composables that receive a ViewModel; they are not Android `Fragment` classes.
- Compose "holders" (`*Holder`) are item-level composables for list rows.
