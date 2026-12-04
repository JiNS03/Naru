# T01 첫 빌드 통과시키기

## 목표
`./gradlew assembleDebug testDebugUnitTest` 가 오류 없이 끝나게 한다.

## 배경
v1 코드는 Android SDK가 없는 환경에서 작성되어 **한 번도 빌드되지 않았다.**
시간표 엔진 단위 테스트(9개)만 별도 컴파일러로 통과를 확인했다. 컴파일 오류, 라이브러리 버전 불일치, import 누락이 있을 수 있다.

## 선행 조건
- JDK 17 이상, Android SDK 35, `local.properties` 의 `sdk.dir`
- 인터넷 (Gradle이 Google Maven, Maven Central에서 의존성을 받는다)

## 할 일
1. `local.properties.example` 을 복사해 `local.properties` 를 만들고 `sdk.dir` 만 채운다 (커밋하지 않는다).
2. `./gradlew assembleDebug` 를 실행하고 오류를 하나씩 고친다.
   - 기능과 화면 구성을 바꾸지 않는 **최소 수정**만 한다.
   - 라이브러리 버전을 올려야 하면 `gradle/libs.versions.toml` 에서만 바꾸고 이유를 PR에 적는다.
   - Compose 실험적 API 경고는 `@OptIn` 으로 처리한다.
3. `./gradlew testDebugUnitTest` 를 실행해 `TimetableEngineTest` 9개가 통과하는지 확인한다.
4. `./gradlew lintDebug` 를 실행해 **오류(Error)** 등급만 고친다. 경고는 PR에 목록으로 남긴다.
5. Room 스키마 파일(`app/schemas/`)이 생성되면 함께 커밋한다.

## 하지 말 것
- 화면, 기능, 문구 변경
- 테스트를 지우거나 건너뛰게 만드는 것

## 완료 기준
- [ ] `./gradlew assembleDebug` 성공
- [ ] `./gradlew testDebugUnitTest` 성공, 테스트 9개 이상 통과
- [ ] `./gradlew lintDebug` 에 Error 0개
- [ ] PR 설명에 고친 오류 목록과 남은 린트 경고 요약
