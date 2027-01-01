---
paths: "data/src/**/*.kt"
---

# FTP 규칙

원격(FTP) 구현과 테스트를 다룰 때 적용한다.

- 지원 범위는 프로토콜 표준(RFC 959·1123·3659)을 따르는 서버다. 표준 밖 동작을 받는 처리(비표준 LIST 옵션 `-a`, 서버별 응답 문구 해석 등)는 고치기가 아니라 별도 기능으로 제안한다.
- 서버 응답 해석(명령별 예외 규칙 포함)은 `FtpReplyRules`에만 둔다.
- 명령 실패의 의미는 `FtpSession.withConnectedClient` 한 곳이 정한다. 세션을 유지할 실패는 블록 안에서 던지지 말고 결과로 돌려준다. 예외는 명령을 보내기 전에 막은 `UnencodableCommandException` 하나다(#662) — 본 명령에서 나면 `withConnectedClient`가 결과로 바꾸고, 실패해도 본 명령을 보내는 사전 조치(`leavingTarget`)에서 나면 그 단계가 잡는다. 취소 뒤의 정리 명령은 `DataCommandRunner.cleanUpAfterCancel`의 같은 규칙을 따른다.
- 세션은 접속 한 번만 살고(`FtpSession`), 탐색 세션을 열고 닫는 것은 `FtpSessionManager`, 작업 세션을 열고 닫는 것은 `FtpOperationSessions`가 정한다. 탐색 세션은 `FtpBrowsingParts`, 작업 세션은 `FtpOperationParts`만 받는다 — 새 명령 부품도 맞는 쪽에만 담는다.
- FTPClient는 스레드에 안전하지 않으므로 ioMutex를 쥔 쪽만 명령을 보낸다. 잠금 밖에서 할 수 있는 것은 소켓 닫기(`FtpSession.close`)뿐이다.
- 소켓 I/O 상한은 `FtpSession`의 `ioTimeoutMillis`로만 정한다. 다른 곳에서 timeout을 따로 정하지 않는다. 데이터 연결은 수동 모드만 연다.
- 데이터 연결을 쓰는 새 명령은 `DataStreamRequest`에 넣어 `DataCommandRunner`로 실행한다(#458) — 멈춘 명령을 정상 닫기(파일 끝)로 알리지 않도록.
- 폴더를 지우거나 이름을 바꾸는 새 변경 명령도 `FtpCommandRunner.leavingTarget`을 따른다. 현재 디렉터리 이동은 `changeDirectory`로만 한다.
- 목록 줄은 말없이 버리거나 줄 하나로 목록 전체를 실패시키지 않는다(`FtpListingFormat`, `ListedItem.Unreadable`).
- 트리 수집이 끝나는지는 목록의 정확성이 아니라 `TreeMemoryBudget`의 상한이 보장한다. 폴더 수·시간 상한을 더하지 않는다.
- 명령·서버 동작 조합은 `FtpCommandContractTest` 행렬로 검증한다.
