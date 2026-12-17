# inputpolicy — 입력 처리 프리셋

연타처럼 짧은 사이에 여러 번 들어온 같은 입력을 어떻게 처리할지 정한 프리셋 모음이다. 입력을 받는 곳마다 막는 방법을 새로 짜지 않고, 입력의 성격에 맞는 프리셋을 고른다.

- `inputpolicy`: 순수 Kotlin(JVM) 모듈. 코루틴 프리셋(Exhaust, Latest)이 있다.
- `inputpolicy-compose`: Android library 모듈. Compose·Lifecycle 프리셋(Once, DropUnlessResumed, Settle)이 있다. `inputpolicy`를 `api`로 노출하므로 Android 앱은 이 모듈 하나만 가져다 쓴다.

## 가져가는 법

두 모듈 폴더를 복사하고 `settings.gradle`에 `:inputpolicy`·`:inputpolicy-compose` 경로로 `include`한다. `inputpolicy-compose`가 `project(':inputpolicy')`로 의존하므로, 다른 경로(`:libs:inputpolicy` 등)에 두려면 `inputpolicy-compose/build.gradle`의 그 경로를 함께 고친다. 빌드 파일은 version catalog 별칭을 쓰므로, 가져가는 프로젝트의 catalog에 같은 별칭을 두거나 빌드 파일을 그 프로젝트의 표기로 바꾼다.

- 플러그인: `kotlin.jvm`(inputpolicy), `android.library`·`kotlin.compose`(inputpolicy-compose). Kotlin Android 플러그인(`org.jetbrains.kotlin.android`)은 `inputpolicy-compose/build.gradle`이 AGP 버전과 `android.builtInKotlin` 설정을 보고 적용하므로, 가져가는 프로젝트가 따로 선언하지 않는다. AGP 9에서 built-in Kotlin을 끈(`android.builtInKotlin=false`) 프로젝트는 `android.newDsl=false`도 함께 둬야 한다.
- 지원: AGP 8.13(Kotlin 2.0.21), AGP 9.0.0(Gradle 9.2.1, Kotlin 2.2.10 — built-in Kotlin 기본 설정과 `android.builtInKotlin=false`·`android.newDsl=false` 설정 모두)에서 빌드·테스트했다. 그 밖의 버전은 범위 밖이다.
- 라이브러리: `kotlinx.coroutines.core`, `inputpolicy.compose.runtime`, `inputpolicy.compose.ui`(버전 `inputpolicyComposeRuntimeMin`·`inputpolicyComposeUiMin`), `androidx.lifecycle.runtime.compose`. 테스트에 `junit`, `kotlinx.coroutines.test`, `robolectric`(테스트가 SDK 34(`@Config(sdk = [34])`)에서 돌므로 SDK 34를 지원하는 버전).
- JDK: JDK toolchain을 고정하지 않아, Gradle을 실행하는 JDK로 컴파일한다. 대상은 두 모듈 모두 Java 8이라, 가져다 쓰는 쪽의 Java 버전을 제한하지 않는다. `inputpolicy`는 `-Xjdk-release=1.8`로 컴파일해, 더 새 JDK에서 컴파일해도 Java 8에 없는 JDK API를 쓰면 컴파일 오류가 난다(`inputpolicy-compose`는 compileSdk의 android.jar로 컴파일하므로 Java 8 밖 API를 컴파일러가 막지 않는다. `minSdk`에 없는 API는 Android Lint `NewApi`가 잡는다).
- Compose: `inputpolicy-compose`는 Compose BOM을 쓰지 않고 `runtime`·`ui`에 최소 버전을 직접 적는다. 가져다 쓰는 쪽에는 이 두 산출물의 하한만 넘어가고, 더 높은 버전과 나머지 Compose 산출물의 버전은 앱이 정한다(Gradle은 높은 버전을 고른다). BOM을 넘기면 `implementation`이어도 앱의 runtime classpath에 실려, 이 모듈이 쓰지 않는 Compose 산출물까지 버전을 올린다.
- `compileSdk`·`minSdk`는 `inputpolicy-compose/build.gradle`에 `OikuraSodachi/ComposePracticeNew`의 값으로 적혀 있으니 가져가는 프로젝트에 맞춘다.
- 하한(이보다 낮으면 쓰는 API가 없거나 의존 라이브러리와 맞지 않는다. 이유는 OikuraSodachi/ComposePracticeNew#578): kotlinx-coroutines 1.4.0(`inputpolicy`)·1.7.3(`inputpolicy-compose`), `lifecycle-runtime-compose` 2.8.0, Compose `runtime` 1.6.5·`ui` 1.0.0, 테스트의 kotlinx-coroutines-test 1.6.4. 하한은 지원 범위가 아니다 — 하한을 넘는 버전도 아래 조합에 없으면 범위 밖이다.
- 지원: 아래 조합에서 확인했다. 그 밖의 조합(가져다 쓰는 쪽의 다른 의존성 때문에 Gradle이 더 높은 버전을 고른 경우 포함)은 범위 밖이다.
  - 모듈 테스트: kotlinx-coroutines 1.7.3, lifecycle 2.8.7, `runtime` 1.7.1, `ui` 1.0.0.
  - 모듈 테스트(가장 낮은 조합): kotlinx-coroutines 1.7.3, lifecycle 2.8.0, `runtime` 1.6.5, `ui` 1.0.0.
  - `OikuraSodachi/ComposePracticeNew`의 앱(컴파일·실행): 그 저장소 루트의 `app/build.gradle`의 `compileSdk`·`minSdk`·JVM과 `gradle/libs.versions.toml`의 `composeBom`·`lifecycleRuntimeCompose`·`coroutines`.
  - 모듈 테스트의 `ui` 1.0.0은 runtime과 다른 버전으로 섞여 돌며, 이 조합에서 확인한 것은 테스트가 닿는 경로(`LocalViewConfiguration`)뿐이다 — Compose 그룹끼리 버전을 섞는 것은 Compose가 시험하는 조합이 아니다. Compose UI를 쓰는 앱에서는 Gradle이 `ui`를 앱의 버전으로 올린다.

## 원칙

- 시간으로 거르지(debounce·throttle) 않는다. 시간은 처리 길이와 맞지 않아, 짧으면 연타가 통과하고 길면 정상 입력이 버려진다. 막는 기준은 처리 상태(처리 중인지, 처리했는지, 화면을 떠나는 중인지)다.
  - 예외는 Settle 하나다. Settle이 재는 것은 처리 길이가 아니라 "보이는 대상이 바뀐 뒤 앞 탭에 이어진 두 번째 탭이 올 수 있는 범위"이며, 그 범위는 시스템이 정한 더블탭 간격이다(아래 Settle 절).
- 처리 중 표시는 기다리기(suspend) 전에 세운다. 확인 → 기다림 → 표시 순서면 기다리는 동안 들어온 두 번째 입력이 확인을 통과한다.
- 버린 입력이 상태를 바꾸지 않도록, 상태를 바꾸는 처리보다 먼저 판정한다.

## 프리셋 고르기

| 입력의 성격 | 프리셋 | 같은 입력이 또 오면 | 예 | 위치 |
|---|---|---|---|---|
| 누르면 그 UI가 닫힌다 | **Once** (`rememberOnceInput`) | 처음 것만 처리, 그 UI가 살아 있는 동안 버림 | 다이얼로그 확인 버튼 | compose |
| 누르면 화면을 떠난다 | **DropUnlessResumed** (`LifecycleOwner.isLifecycleResumed`, 공식 `dropUnlessResumed`) | 화면이 RESUMED가 아니면(떠나는 중·백그라운드) 버림 | 화면 이동, 열기, 뒤로가기로 닫기 | compose |
| 화면 안에서 비동기 처리를 시작한다 | **Exhaust** (`ExhaustLauncher`, RxJS `exhaustMap`) | 앞 처리가 끝날 때까지 버림(먼저 온 것이 이김) | 데이터를 불러온 뒤 여는 화면 안 패널, 데이터 원본(계정 등) 전환 | inputpolicy |
| 값이 바뀌어 마지막 값만 맞다 | **Latest** (`LatestLauncher`, RxJS `switchMap`) | 앞 처리를 취소하고 기다리지 않고 바로 새로 시작(나중 것이 이김). 앞 처리가 멈출 때까지 잠시 함께 돌 수 있으므로, 상태는 취소를 부르는 스레드(보통 메인)에서 취소를 확인하는 suspend 지점(kotlinx.coroutines의 취소 가능한 suspend 함수(`suspendCancellableCoroutine` 기반인 `delay`·`await` 등)나 다른 디스패처로 옮기는 `withContext`) 뒤에 쓰고, 정리 코드(finally·NonCancellable)에서 상태를 쓰지 않으며, 동시에 하나만 써야 하는 자원에는 쓰지 않는다. 입력이 비거나 결과를 보일 곳이 닫히면 `cancel()`로 앞 처리만 취소한다 | 검색어 | inputpolicy |
| 처리하면 같은 자리에 같은 버튼으로 다음 대상이 뜬다 | **Settle** (`rememberSettledInput(대상 id)`) + 처리 명령에 대상 id | 대상이 바뀐 뒤 더블탭 간격 동안 버림, 이미 처리한 대상에 대한 명령은 버림 | 항목마다 차례로 묻는 확인 창, 대상이 바뀌는 진행 창의 취소 | compose |
| 누를 때마다 결과가 나와야 한다 | **Every** (코드 없음) | 매번 처리 | 거부 알림, 새로고침 | — |

### DropUnlessResumed의 판정 시점

- 클릭에서 바로 이동하면 클릭 람다를 공식 `androidx.lifecycle.compose.dropUnlessResumed`(lifecycle-runtime-compose 2.8.0+)로 감싼다.
- 클릭과 이동 사이에 ViewModel 처리·비동기 처리가 끼면 클릭 시점 판정으로는 막지 못한다. 이동을 실행하는 지점에서 그 화면의 back stack entry로 `entry.isLifecycleResumed`를 확인한다.
- 화면 전환 애니메이션 동안에도 entry가 RESUMED가 아니므로 그 사이의 입력도 버려진다(다시 누르면 된다).
- 연타한 두 번째 이동은 버려진다 — Navigation Compose에서 이동을 부르면 떠나는 entry가 곧바로 RESUMED가 아니게 되므로. 확인한 버전: navigation-compose 2.8.9(`OikuraSodachi/ComposePracticeNew`의 앱에서 확인). 그 밖의 버전은 범위 밖이다.
- 지원 범위: 판정 대상은 이동하는 destination의 Navigation Compose back stack entry다. Fragment 전환은 트랜잭션이 나중에 실행되어 이동을 부른 직후에도 Fragment가 RESUMED로 남을 수 있으므로 범위 밖이다.

### Settle을 쓰는 곳과 두 겹의 막기

한 대상을 처리하면 화면은 곧바로 다음 대상으로 바뀌지만, 사람이 바뀐 것을 알아채기 전에 연타의 두 번째 탭이 바뀐 창에 닿는다. 처리는 이미 끝나 있으므로 처리 상태를 보는 프리셋(Once·Exhaust)으로는 막지 못한다. 그래서 두 겹으로 막는다:

- 화면이 바뀌기 전의 탭: 처리 명령에 그 창이 보인 대상의 id를 넘기고, 처리하는 쪽은 이미 처리한 대상이면 버린다. 이 탭은 앞 창의 입력 문을 지나므로 Settle만으로는 막지 못한다.
- 화면이 바뀐 뒤의 탭: `rememberSettledInput(대상 id)`가 바뀐 대상을 구성한 순간부터 버리고, 그 대상을 그린 뒤 `LocalViewConfiguration.doubleTapTimeoutMillis`가 지나면 받는다. 창이 처음 뜰 때도 같다.

지원 범위: 대상을 구성한 프레임에 바로 화면에 보이는 자리에 쓴다 — 시간은 보이는지와 상관없이 흐른다. 미리 구성되는 자리(LazyList prefetch 등 precompose)와 대상이 서서히 나타나는 전환 애니메이션(AnimatedContent·Crossfade 등) 안은 대상이 (다) 보이기 전에 간격이 지날 수 있어 범위 밖이다. 더블탭 간격보다 늦은 탭은 시스템 기준으로 별개의 입력이므로 받는다 — 새 대상을 보지 않고 습관적으로 다시 누른 탭은 막지 않는다. 입력 문을 지난 뒤에만 상태를 바꾸는 버튼에 쓴다 — Once처럼 누른 순간 소비되는 입력 문 안쪽에 두면 버린 탭이 그 버튼을 잠근다.

알려진 한계(플랫폼): 시간은 앱이 새 대상을 그린 뒤부터 세므로, 메인 스레드가 밀려도 시간이 끝날 때 앱은 이미 새 대상을 그린 뒤다. 그러나 앱이 그린 뒤 화면 표시가 더블탭 간격보다 오래 늦어지면(렌더링 스레드·GPU·합성기 정지 등), 화면에는 앞 대상이 보이는데 탭이 새 대상에 적용된다(예: 보지 않은 다음 항목이 앞 항목과 같은 답으로 처리됨). 탭 순간 실제로 화면에 표시된 프레임을 앱이 알 방법이 없어 감지할 수도 없다.

## 프리셋별 계약과 구현 근거

- `ExhaustLauncher`
  - `isRunning`은 작업이 끝나면(실패·취소, 스코프가 이미 취소돼 본문이 실행되지 않은 경우 포함) false가 된다. 그래서 표시를 작업 안의 finally가 아니라 Job의 완료 콜백에서 내린다.
  - 실행 중 표시는 작업을 시작하기 전에 세운다 — 같은 프레임의 연속 입력과 작업이 기다리는 동안 들어온 입력이 걸러지도록.
  - 작업은 코루틴 스코프를 받지 않는다 — 작업 안에서 띄운 자식 코루틴이 끝날 때까지 실행 중 표시가 남지 않도록.
- `LatestLauncher`
  - 여러 스레드에서 동시에 불러도 마지막으로 등록된 작업 하나만 살아남는다. 새 작업을 마지막 작업으로 등록하고 앞 작업을 취소한 뒤 시작하며, 앞 작업이 멈추기를 기다리지 않는다 — 취소에 바로 반응하지 않는 입출력 중이어도 새 작업이 늦어지지 않도록.
  - 끝났거나 취소한 작업은 붙잡지 않는다 — 끝난 작업이 붙잡은 값을 다음 실행까지 남기지 않도록.
- `isLifecycleResumed`: 이름을 `isResumed`로 두지 않는다 — Fragment의 멤버 `isResumed`에 가려져 Fragment 안에서 경고 없이 다른 판정으로 이어지지 않도록.
- `OnceInput`
  - 처리한 표시를 `action`보다 먼저 세운다 — 리컴포지션을 기다리지 않으므로 같은 프레임의 두 번째 클릭과 `action` 안의 재진입도 걸러진다.
  - `run`은 한 스레드(보통 메인, 곧 이 컴포지션이 도는 스레드)에서만 부른다 — 확인과 표시가 원자적이지 않아, 여러 스레드에서 부르면 처리가 두 번 실행될 수 있다. 스레드 안전한 프리셋은 `ExhaustLauncher`·`LatestLauncher`다.
- `SettledInput`
  - `run`은 그 컴포지션이 도는 스레드(보통 메인)에서 부른다 — 받기 시작했다는 표시는 그 컴포지션의 효과(`LaunchedEffect`)가 세우며 동기화하지 않으므로, 다른 스레드에서는 바뀐 값을 늦게 볼 수 있다.
  - 효과는 대상을 구성·그린 프레임의 apply 단계에서 시작하므로, 간격은 그 프레임이 끝난 뒤의 다음 프레임(`withFrameMillis`)부터 잰다.
- `OnceInput`·`SettledInput`의 `@Stable`: 컴파일러는 `private var` 때문에 불안정으로 추론하지만, 상태를 공개하지 않고(공개 프로퍼티도, 상태를 돌려주는 공개 함수도 없다) equals가 인스턴스 동일성이라 Stable 계약을 지킨다 — strong skipping을 켜지 않은 프로젝트에서도 파라미터로 넘길 때 리컴포지션을 건너뛰도록. 상태를 공개하는 API를 더하려면 그 상태를 snapshot State로 되돌린다.

## 프리셋을 쓰지 않는 입력

- 사용자 입력이 아니라 상태 변화로 떠나는 이동(세션 끊김, 작업 취소로 끝난 화면 닫기): 버리면 화면이 그 상태와 맞지 않게 남으므로 판정하지 않는다.
- 화면 밖 입력(알림 클릭 등): 그 화면의 entry가 없으므로, 지금 화면(route)으로 이동할지를 판정한다.
