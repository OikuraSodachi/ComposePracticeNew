---
paths: "app/src/main/**/*.kt, data/src/main/**/*.kt"
---

# IOException이 아닌 예외로 오는 실패

플랫폼·라이브러리 호출을 더하거나 고칠 때, 예상할 수 있는 실패가 결과로 바뀌지 않고 새지 않게 하는 원칙이다.

- 새 호출을 더할 때 묻는다: 이 API는 예상할 수 있는 실패(입출력, 없는 화면, 거부, 손상된 입력)를 IOException이 아닌 예외로 알리는가? 걸리면 그 호출을 감싼 함수 하나로만 부르고, 그 함수가 그 예외 타입만 잡아 결과나 IOException으로 바꾼다. Why: `localIo`는 IOException만 결과로 바꾸고 Kotlin은 빠뜨린 변환을 알려 주지 않아, 부르는 곳마다 바꾸면 빠뜨린 곳이 크래시가 된다(#654).
- 이미 감싼 호출은 그 함수로 부른다: `startActivity`는 `tryStartActivity`, zip4j로 ZIP 열기는 `openZipFile`, `Files.newDirectoryStream` 순회는 `LocalFileInfoDataSource`의 `childCountOf`(다른 순회가 필요해지면 공통 함수로 뽑는다).
- `localIo`가 RuntimeException까지 받게 넓히지 않고, 감싼 함수에서 타입을 좁혀 바꾼다. Why: 구현 오류가 입출력 실패로 가려진다.
