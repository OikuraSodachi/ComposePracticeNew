---
paths: "**/*Notice*.kt, **/*Inbox*.kt, **/*Alert*.kt"
---

# 알림함

CLAUDE.md의 File Operations 절에서 나눈 규칙이다.

- 알림함(`NoticeInbox`, 구현 `NoticeBox`, 작업 메시지·설정 실패·연결 끊김·연결 실패 공용)은 한 번에 하나씩 꺼내 다 보여 준 뒤에 지우고(`complete`), 보여 주는 도중 화면이 사라지면 돌려놓는다(`release`). 보여 주는 도중 알림함에서 빠진 알림(더는 사실이 아닌 알림 — 빼는 조건은 각 알림함의 규칙)은 표시를 취소한다. 표시는 다 보여 줄 때까지 돌아오지 않는 수단(Snackbar)으로 한다 — 꺼낸 뒤 말없이 버릴 수 있는 수단으로 넘기면 알림을 잃는다.
- 화면 호스트(`AppNoticeHost`)는 화면이 보이는 동안 `AppNoticeViewModel.showNotices`로 앱 알림함 모두를 한곳에서 꺼내 알린다(#449) — 보이는 화면이 없을 때 넣은 알림도 다시 보일 때 알리도록.
