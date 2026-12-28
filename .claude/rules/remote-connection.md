---
paths: "**/*Connection*.kt, **/*Connect*.kt, **/ftp/**, **/*Ftp*.kt, **/RemoteFileList*.kt, **/RemoteSessionCheck*.kt, **/FileTransferCoordinator*.kt, **/NavController.kt, **/StorageOpeningStateHolder*.kt, **/ProgressDialogViewModel*.kt"
---

# 원격 연결 상태

원격 연결을 시작·확인하거나 끊김을 처리하는 코드를 쓰거나 고칠 때 지킬 원칙이다.

- 원격 연결 상태(`RemoteConnectionState`, `RemoteConnectionRepository.connectionState`)는 탐색 세션만 나타낸다. 진행 표시가 있는 원격 작업의 실패는 상태가 아니라 그 작업의 결과로 알린다.
- 원격 연결은 사용자가 저장소 화면에서 서버를 고를 때만 시작한다(`RemoteConnectionUseCase.connectAndNavigate`). 화면 생성이 연결을 시작하지 않고, 자동 재연결은 없다.
- 원격 화면으로 가는 진입은 연결된 세션이 있을 때만 한다(`RemoteSessionCheckUseCase`). 새 진입을 더할 때도 이 확인을 거친다.
- 끊김 처리는 화면 수명과 무관하게 각자 연결 상태를 보고 한다: 전송 상태는 `FileTransferCoordinatorViewModel.discardRemoteSessionState`, 원격 화면 닫기는 `NavController.kt`.
- 끊김·연결 실패 알림은 알림함(`ConnectionLossNotices`, `ConnectFailureAlerts`)에 넣는다 — 받을 화면이 없을 때 생겨도 잃지 않도록.
