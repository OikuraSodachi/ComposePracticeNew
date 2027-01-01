# ComposePractice

Jetpack Compose로 만드는 Android 파일 관리자. 기기 저장소와 FTP 서버의 파일을 다룬다.

## 기능

- **파일 작업**: 복사·이동·삭제·이름 변경·새 폴더. 복사·이동·삭제는 진행 상황과 예상 남은 시간을 보여 주고 도중에 취소할 수 있다
- **압축**: ZIP 만들기(비밀번호 설정 가능), ZIP·RAR·7z·ISO 풀기
- **압축 파일 내용 보기**: 풀지 않고 폴더처럼 탐색하고, 고른 항목만 풀기. ZIP은 안의 항목 추가·이름 변경·이동·삭제도 가능
- **원격 저장소(FTP)**: 서버 저장, 탐색, 업로드·다운로드, 이름 변경·삭제·새 폴더
- **검색**: 기기의 모든 저장소에서 이름으로 찾기
- **목록**: 이름·크기·종류·날짜순 정렬, 이미지·동영상 썸네일, 폴더의 하위 항목 수
- **알림 설정**: 알림 종류별 소리와 잠금화면 표시

세부 동작은 [ROADMAP.md](ROADMAP.md)에 있다.

## 지원 범위

- Android 11(API 30) 이상. 저장소의 파일을 보려면 "모든 파일 접근" 권한이 필요하다
- 원격 저장소는 표준(RFC 959·1123·3659)을 따르는 FTP 서버만 지원한다. FTPS·SFTP·SMB는 지원하지 않는다
- 압축 파일 내용 보기와 검색은 기기 저장소에서만 된다
- 분할 압축된 ZIP은 안의 항목을 추가하거나 고칠 수 없다
- 심볼릭 링크와 압축 파일 안의 하드 링크는 지원하지 않는다
- 도중에 중단된 작업(취소·실패·앱 종료)이 남긴 파일은 내용이 불완전할 수 있으며, 그 정리는 보장하지 않는다

## 빌드

JDK 17과 Android SDK가 필요하다. `gradle.properties`가 Gradle을 실행할 JDK를 Windows용 Android Studio의 기본 설치 경로로 고정하므로, 그 경로가 없으면 아래 명령에 `"-Dorg.gradle.java.home=<JDK 17 경로>"`를 따옴표째 붙인다.

```
sh gradlew assembleDebug     # macOS·Linux
.\gradlew assembleDebug     # Windows
```

## 기술 스택

### 아키텍처
- **패턴**: MVVM + Clean Architecture
- **모듈 구성**: 멀티 모듈 (구성은 [CLAUDE.md](CLAUDE.md)의 Modules 절). 모듈별 설계 설명: [app](app/README.md) · [data](data/README.md) · [domain](domain/README.md) · [inputpolicy](inputpolicy/README.md) · [notification-ids](notification-ids/README.md)
- **minSdk**: 30 / **targetSdk**: 35 / **Java**: 17

### UI
- [Jetpack Compose](https://developer.android.com/jetpack/compose) — 선언형 UI
- [Material 3](https://m3.material.io/) — 디자인 시스템
- [Navigation Compose](https://developer.android.com/jetpack/compose/navigation) — 화면 전환

### 의존성 주입
- [Hilt](https://dagger.dev/hilt/) — DI 컨테이너 (KAPT)

### 비동기
- [Kotlin Coroutines](https://kotlinlang.org/docs/coroutines-overview.html) — 비동기 처리 및 Flow 기반 상태 관리

### 로컬 저장소
- [Room](https://developer.android.com/training/data-storage/room) — 저장한 원격 서버 목록 (KSP)
- [DataStore Preferences](https://developer.android.com/topic/libraries/architecture/datastore) — 앱 설정 저장

### 이미지 로딩
- [Coil](https://coil-kt.github.io/coil/) — 이미지·동영상 썸네일

### 파일 처리
- [zip4j](https://github.com/srikanth-lingala/zip4j) — ZIP 압축 / 해제
- [7-Zip-JBinding-4Android](https://github.com/omicronapps/7-Zip-JBinding-4Android) — RAR·7z·ISO 해제
- [Apache Commons Net](https://commons.apache.org/proper/commons-net/) — FTP 네트워크 파일 접근
