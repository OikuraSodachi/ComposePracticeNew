---
paths: "**/*Service*.kt, **/*Protection*.kt, **/*ServicePolicy*.kt, **/MyApplication.kt, **/AppExitHandler.kt, **/FileOperationOrchestrator.kt, **/ForegroundStartRefusal*.kt"
---

# 포그라운드 서비스

포그라운드 서비스와 그 서비스를 시작·멈추게 하는 코드를 쓰거나 고칠 때 지킬 원칙이다.

- 포그라운드 서비스는 프로세스 보호 전담이며 `SelfStoppingForegroundService`를 따른다: 시작은 밖에서 받고, 멈춤은 서비스가 스스로 한다. 멈출 때를 정하는 규칙은 `ConnectionServicePolicy`(연결 유지)·`FileOperationServicePolicy`(파일 작업 보호) 한 곳에 둔다.
- 연결하는 쪽(ViewModel·UseCase·앱 종료)은 연결 유지 서비스를 부르지 않는다. 서비스는 연결 상태에서 파생한다.
- 진행 표시가 있는 파일 작업은 보호를 받은 뒤에만 시작한다(`FileOperationOrchestrator.launch`, 구현 `FileOperationProtection`).
- 시스템의 시작 거부는 `isForegroundStartRefusal` 하나로 판별하고, 그 밖의 예외는 잡지 않는다. 연결 유지 쪽이 보호를 줄 수 없게 된 처리는 `ConnectionProtectionLoss` 하나를 따른다.
