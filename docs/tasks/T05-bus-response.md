# T05 버스 실제 응답에 맞춰 프록시 확정

## 목표
대전 정류소별 도착정보 API의 **실제 응답**으로 프록시 파싱을 확정한다. 지금 `proxy/src/index.js` 의 `FIELD` 목록과 `ARRIVE_OPERATION` 은 추정값이다.

## 선행 조건
- **H4**: `proxy/test/fixtures/arrivals-real.xml` (인증키가 지워진 실제 응답)
  - 없으면 작업하지 말고 "H4 필요"라고 보고하고 멈춘다.
- 사람이 받은 **요청 주소**(오퍼레이션 이름)를 PR 설명이나 이슈에 적어 두었을 것

## 할 일
1. 실제 XML 구조를 보고 `FIELD` 를 실제 태그 이름으로 정리한다. 추정 태그는 지운다.
2. `ARRIVE_OPERATION` 기본값을 실제 오퍼레이션으로 바꾼다 (`wrangler.toml` 과 `index.js` 둘 다).
3. 도착 상태 코드(예: 곧 도착, 출발 대기, 운행 종료)가 있으면 사람이 읽을 문구로 바꿔 `message` 에 넣는다. 코드 표는 API 문서에서 가져오고 출처를 주석에 남긴다.
4. `proxy/test/` 에 실제 응답 fixture 기반 테스트를 추가한다. 기존 가짜 XML 테스트는 형식이 다르면 지운다.
5. 결과 0건, 인증키 오류, 호출 한도 초과 응답도 각각 fixture를 만들어 테스트한다.
6. 앱의 `BusArrival` 필드가 바뀌면 `data/bus/BusModels.kt` 와 화면을 맞춘다.

## 하지 말 것
- fixture에 인증키, 실제 개인 정보가 남는 것. 커밋 전에 `serviceKey` 문자열이 없는지 검사한다.

## 완료 기준
- [ ] `cd proxy && npm test` 통과, 실제 fixture 기반 테스트 포함
- [ ] `grep -ri servicekey proxy/test/fixtures` 결과에 키 값이 없음
- [ ] PR에 실제 응답의 필드 표(태그, 뜻, 앱에서 쓰는 곳)
