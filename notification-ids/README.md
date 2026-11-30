# notification-ids — 프로세스를 넘는 알림 식별

알림은 그 알림을 띄운 프로세스보다 오래 남는다. 프로세스 안에서만 유효한 값(작업 인스턴스 ID 등)을 알림 id나 클릭 intent에 그대로 쓰면, 프로세스가 다시 시작된 뒤 이전 알림과 겹치거나 이전 intent가 새 프로세스의 다른 대상을 가리킨다. 이 모듈은 그 두 가지를 막는다.

- `NotificationIds<K>`: 키(작업 인스턴스 ID 등)마다 알림 id를 붙인다. 이전 프로세스가 남긴 알림과도, 서로도 겹치지 않는다(조건은 지원 범위 절). 다 쓴 키는 `release`로 잊는다.
- `NotificationProcessToken`: 프로세스마다 한 번 정하는 임의 값. 클릭 intent에 담아 두고, 받을 때 `isFromThisProcess`로 이 프로세스가 만든 intent인지 가린다.

## 쓰는 법

```kotlin
// 알림함에 남은 알림 중, 이 객체로 id를 붙이는 알림과 같은 용도(같은 태그들)의 알림 — 이전 프로세스가 남긴 것 포함 — 의 id를 돌려주는 함수를 넘긴다.
// 이 예시는 알림 id를 그대로 PendingIntent requestCode로 쓰므로 알림 id만 돌려주면 된다(지원 범위 참고).
// 같은 id로 진행·완료 알림(태그가 다름)을 띄우면 두 태그를 모두 거른다 — 하나라도 빠지면 이전 프로세스가 남긴 그 알림과 새 id가 겹친다
private val ids = NotificationIds<Int> {
    notificationManager.activeNotifications
        .filter { it.tag == PROGRESS_TAG || it.tag == COMPLETED_TAG }
        .map { it.id }
}

val notificationId = ids.idFor(instanceId)   // 알림 id와 PendingIntent requestCode에 쓴다
intent.putExtra(EXTRA_PROCESS_TOKEN, NotificationProcessToken.value)
// 받는 쪽
if (!NotificationProcessToken.isFromThisProcess(intent.getStringExtra(EXTRA_PROCESS_TOKEN))) return
// 그 키의 알림을 더 띄우지 않을 때
ids.release(instanceId)
```

## 지원 범위

아래 조건을 지키는 사용을 지원한다. 그 밖은 범위 밖이다.

- `activeIds`는 첫 `idFor`에서 한 번 불리며, 이 객체가 붙일 id와 겹치면 안 되는 값을 모두 돌려준다: 알림함에 남은 같은 용도(같은 태그들) 알림의 id와 그 알림들의 requestCode(이전 프로세스가 남긴 것 포함). 그 밖의 값을 더 돌려줘도 된다. 이 객체는 돌려받은 값 중 가장 큰 값보다 큰 id를 차례로 붙인다(값이 없으면 1부터).
- requestCode는 알림 id에서 계산할 수 있는 값이어야 한다(`PendingIntent`에서 읽을 수 없으므로).
- 돌려받은 가장 큰 값에 이 객체가 붙일 id 수를 더해도 Int 범위를 넘지 않아야 한다. 넘으면 `idFor`가 `ArithmeticException`을 던진다(음수로 넘어가 남은 알림과 겹치지 않도록).
- 같은 requestCode와 같은 Intent(`Intent.filterEquals`)의 PendingIntent는 태그와 상관없이 하나로 취급되어, 한쪽 알림의 클릭이 다른 쪽 내용으로 동작할 수 있다(결과는 플래그에 따라 다르다 — 예: `FLAG_UPDATE_CURRENT`면 먼저 만든 것의 extras가 바뀐다). 이 객체의 id를 requestCode로 쓰면서 같은 Intent로 다른 PendingIntent를 만들면, 다음 중 하나로 겹치지 않게 한다:
  - 그 Intent를 `filterEquals`로 구별되게 만든다(action·data 등). requestCode를 실행 중에 정하면 이 방법만 쓸 수 있다.
  - 고정 requestCode를 쓰면 그 값을 `activeIds`가 늘 돌려주게 한다.
  - 고정 requestCode를 0 이하로 정한다. `activeIds`가 음수만 돌려주는 경우가 아니면 이 객체의 id는 1 이상이다.
- 같은 주체는 늘 같은 값(equals·hashCode가 같은 값)의 키로 나타내야 한다. 같은 주체를 equals가 다른 값(identity로 비교하는 키의 다른 인스턴스 등)으로 나타내면 새 id를 붙이고, 담은 뒤 hashCode가 바뀐 키는 같은 id를 찾지 못하고 `release`로도 지워지지 않는다.
- 프로세스가 죽은 뒤 다시 시작되기 전까지 남은 알림은 정리하지 못한다(실행 중인 코드가 없다). 다시 시작될 때 남은 진행 알림을 정리하는 일은 알림 내용(제목·문구)을 아는 앱이 맡는다.

## 가져가는 법

모듈 폴더를 복사하고 `settings.gradle`에 `include`한다. 빌드 파일은 version catalog 별칭(`kotlin.jvm` 플러그인, 테스트에 `junit`)을 쓰므로, 가져가는 프로젝트의 catalog에 같은 별칭을 두거나 빌드 파일을 그 프로젝트의 표기로 바꾼다.

- 의존 라이브러리 없이 kotlin-stdlib만 쓴다(Android API도 쓰지 않는 JVM 모듈).
- Kotlin 2.0.21, Gradle 8.13에서 빌드·테스트했다. 그보다 낮은 버전은 확인하지 않았다(지원 범위 밖).
- JDK: toolchain을 고정하지 않아 Gradle을 실행하는 JDK로 컴파일하고, 대상은 Java 8이다. `-Xjdk-release=1.8`로 컴파일해 Java 8에 없는 JDK API를 쓰면 컴파일 오류가 난다.
