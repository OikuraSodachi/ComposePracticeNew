---
paths: "**/Local*.kt, **/*Archive*.kt, **/*Link*.kt, **/ftp/**, **/*Ftp*.kt, **/DataCommandRunner.kt"
---

# 로컬 트리·링크·쓰다 만 파일

로컬 트리 순회, 로컬 파일 쓰기·교체·정리, 그리고 저장소 전체(로컬·FTP·압축 파일)의 심볼릭 링크 처리를 다루는 코드를 쓰거나 고칠 때 지킬 원칙이다.

- 심볼릭 링크는 로컬·원격(FTP)·압축 파일 안 모두 지원 범위 밖이다. 따라가지 않고, 작업마다 정한 대로 링크 자신만 다루거나 실패로 알린다(`FailureReason.UnsupportedLink`). 링크를 알아보는 처리를 새로 더하지 않는다.
- 로컬 작업의 트리 순회는 `localTreeTopDown`/`localTreeBottomUp`으로만 하고, 항목 종류는 `entryKind`로 정한다(`File.walk*`·`File.isDirectory`를 쓰지 않는다, #320·#422). 순회 결과의 `LocalTreeEntryKind.UNLISTED_DIRECTORY`는 빈 폴더로 다루지 않는다. 읽기 전용인 검색·크기 측정은 `walkFileTree`로 훑고 루트는 `walkRootOf`로 푼다.
- 남은 로컬 파일의 정리는 `LeftoverDiscarder`로만 한다.
- java.io의 IOException을 결과로 바꾸는 곳은 `localIo` 하나다. 결과를 돌려줄 수 없는 곳에서 앱이 정한 실패는 문장을 담은 IOException이 아니라 `LocalFailureException`으로 던진다.
- rename으로 기존 파일을 교체하는 곳은 `replaceFileAtomically` 하나다(#432).
- 원본을 지우는 쓰기는 복사본을 장치에 기록(`forceToDisk`)한 뒤에만 원본을 지운다(#430).
