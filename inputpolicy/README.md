# inputpolicy — 입력 처리 프리셋

연타처럼 짧은 사이에 여러 번 들어온 같은 입력을 어떻게 처리할지 정한 프리셋 모음이다. 입력을 받는 곳마다 막는 방법을 새로 짜지 않고, 입력의 성격에 맞는 프리셋을 고른다.

- `inputpolicy`: 순수 Kotlin(JVM) 모듈. 코루틴 프리셋(Exhaust, Latest)이 있다.
- `inputpolicy-compose`: Android library 모듈. Compose·Lifecycle 프리셋(Once, DropUnlessResumed)이 있다. `inputpolicy`를 `api`로 노출하므로 Android 앱은 이 모듈 하나만 가져다 쓴다.

## 원칙

- 시간으로 거르지(debounce·throttle) 않는다. 시간은 처리 길이와 맞지 않아, 짧으면 연타가 통과하고 길면 정상 입력이 버려진다. 막는 기준은 처리 상태(처리 중인지, 처리했는지, 화면을 떠나는 중인지)다.
- 처리 중 표시는 기다리기(suspend) 전에 세운다. 확인 → 기다림 → 표시 순서면 기다리는 동안 들어온 두 번째 입력이 확인을 통과한다.
- 버린 입력이 상태를 바꾸지 않도록, 상태를 바꾸는 처리보다 먼저 판정한다.

## 프리셋 고르기

| 입력의 성격 | 프리셋 | 같은 입력이 또 오면 | 예 | 위치 |
|---|---|---|---|---|
| 누르면 그 UI가 닫힌다 | **Once** (`rememberOnceInput`) | 처음 것만 처리, 그 UI가 살아 있는 동안 버림 | 다이얼로그 확인 버튼 | compose |
| 누르면 화면을 떠난다 | **DropUnlessResumed** (`LifecycleOwner.isLifecycleResumed`, 공식 `dropUnlessResumed`) | 화면이 RESUMED가 아니면(떠나는 중·백그라운드) 버림 | 화면 이동, 열기, 뒤로가기로 닫기 | compose |
| 화면 안에서 비동기 처리를 시작한다 | **Exhaust** (`ExhaustLauncher`, RxJS `exhaustMap`) | 앞 처리가 끝날 때까지 버림(먼저 온 것이 이김) | 하위 화면 열기, 저장소 전환 | inputpolicy |
| 값이 바뀌어 마지막 값만 맞다 | **Latest** (`LatestLauncher`, RxJS `switchMap`) | 앞 처리를 취소하고 기다리지 않고 바로 새로 시작(나중 것이 이김). 앞 처리가 멈출 때까지 잠시 함께 돌 수 있으므로, 상태는 취소를 부르는 스레드(보통 메인)에서 suspend 뒤에 쓰고, 정리 코드(finally·NonCancellable)에서 상태를 쓰지 않으며, 동시에 하나만 써야 하는 자원에는 쓰지 않는다 | 검색어 | inputpolicy |
| 누를 때마다 결과가 나와야 한다 | **Every** (코드 없음) | 매번 처리 | 거부 알림, 새로고침 | — |

### DropUnlessResumed의 판정 시점

- 클릭에서 바로 이동하면 클릭 람다를 공식 `androidx.lifecycle.compose.dropUnlessResumed`(lifecycle-runtime-compose 2.8.0+)로 감싼다.
- 클릭과 이동 사이에 ViewModel 처리·비동기 처리가 끼면 클릭 시점 판정으로는 막지 못한다. 이동을 실행하는 지점에서 그 화면의 back stack entry로 `entry.isLifecycleResumed`를 확인한다.
- 화면 전환 애니메이션 동안에도 entry가 RESUMED가 아니므로 그 사이의 입력도 버려진다(다시 누르면 된다).
- 지원 범위: 판정 대상은 이동하는 destination의 Navigation Compose back stack entry다. Fragment 전환은 트랜잭션이 나중에 실행되어 이동을 부른 직후에도 Fragment가 RESUMED로 남을 수 있으므로 범위 밖이다. 판정 이름을 `isResumed`로 두지 않은 것은 Fragment의 멤버 `isResumed`에 가려지지 않도록 하기 위해서다.

## 프리셋을 쓰지 않는 입력

- 사용자 입력이 아니라 상태 변화로 떠나는 이동(세션 끊김, 작업 취소로 끝난 화면 닫기): 버리면 화면이 그 상태와 맞지 않게 남으므로 판정하지 않는다.
- 화면 밖 입력(알림 클릭 등): 그 화면의 entry가 없으므로, 지금 화면(route)으로 이동할지를 판정한다.
