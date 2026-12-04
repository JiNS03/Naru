# T02 빌드 보안 (공급망 공격 대비)

## 목표
누군가 저장소의 빌드 도구나 라이브러리를 바꿔치기하면 **빌드가 실패**하도록 만든다.

## 선행 조건
- T01 완료 (빌드가 통과하는 상태)

## 할 일
1. **Gradle 래퍼 검증**: `.github/workflows/ci.yml` 에 `gradle/actions/wrapper-validation` 단계를 넣는다.
2. **CI 빌드**: 같은 워크플로에서 PR과 `main` 푸시마다 아래를 실행한다.
   - `./gradlew assembleDebug testDebugUnitTest lintDebug`
   - `cd proxy && npm test`
   - 워크플로 권한은 `permissions: contents: read` 로 최소화한다.
   - 사용하는 액션은 **커밋 SHA로 고정**한다 (`uses: actions/checkout@<40자 SHA> # vX.Y.Z`).
3. **의존성 검증**: `./gradlew --write-verification-metadata sha256 help` 로 `gradle/verification-metadata.xml` 을 만들고 커밋한다.
   새 라이브러리를 넣을 때 이 파일도 갱신해야 한다는 내용을 `AGENTS.md` 의 보안 항목에 한 줄 추가한다.
4. **Dependabot**: `.github/dependabot.yml` 에 `gradle`, `npm`(`/proxy`), `github-actions` 를 주 1회로 설정한다.
5. **SECURITY.md**: 취약점은 공개 이슈 대신 GitHub의 비공개 보안 신고(Security Advisories)로 알려 달라는 안내, 지원 버전, 응답 목표 기간.
6. **.gitignore 보강**: `*.jks`, `*.keystore`, `*.p12`, `.env*` 추가.

## 하지 말 것
- 서명 키나 비밀값을 워크플로에 넣는 것 (릴리스 서명은 이 작업 범위가 아니다)
- `pull_request_target` 트리거 사용

## 완료 기준
- [ ] PR에서 CI가 돌고 초록색
- [ ] `gradle/verification-metadata.xml` 이 있고, 체크섬이 틀린 의존성을 넣으면 빌드가 실패함을 확인한 방법을 PR에 적음
- [ ] 모든 `uses:` 가 SHA로 고정
- [ ] `SECURITY.md`, `.github/dependabot.yml` 추가
