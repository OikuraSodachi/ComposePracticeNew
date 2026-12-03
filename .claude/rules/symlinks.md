---
paths: "**/Local*.kt, **/*Archive*.kt, **/*Link*.kt, **/ftp/**, **/*Ftp*.kt, **/DataCommandRunner.kt"
---

# 심볼릭 링크

저장소 전체(로컬·FTP·압축 파일)에서 심볼릭 링크를 만나는 코드를 쓰거나 고칠 때 지킬 원칙이다.

- 심볼릭 링크는 로컬·원격(FTP)·압축 파일 안 모두 지원 범위 밖이다. 따라가지 않고, 작업마다 정한 대로 링크 자신만 다루거나 실패로 알린다(`FailureReason.UnsupportedLink`). 링크를 알아보는 처리를 새로 더하지 않는다.
