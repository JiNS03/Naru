# 작업 목록 (에이전트 실행용)

각 `T??-*.md` 파일은 **그 파일만 읽고 바로 실행할 수 있는 작업 지시서**다.
에이전트에게는 이렇게 맡긴다.

```
AGENTS.md 를 읽고, docs/tasks/T02-build-security.md 작업을 수행해.
완료 기준을 모두 확인한 뒤 task/T02-build-security 브랜치로 PR을 열어.
```

- **에이전트**: 코드만으로 끝나는 작업. 병렬로 돌려도 되는지는 "동시 진행" 칸을 본다.
- **사람**: 계정, 인증, 실제 데이터처럼 본인만 할 수 있는 일. 에이전트 작업의 선행 조건이 된다.

## 사람이 할 일

| ID | 할 일 | 막고 있는 작업 | 상태 |
| --- | --- | --- | --- |
| H1 | PC에 Android Studio 설치, 저장소 열기, 폰을 개발자 모드 + USB 디버깅으로 연결 | 실기기 확인 | 대기 |
| H2 | GitHub · Cloudflare 계정에 패스키나 보안 키로 2단계 인증 켜기 | 공개 전환 | 대기 |
| H3 | 공공데이터포털에서 "대전광역시_정류소별 도착정보 조회" 활용신청, 인증키 받기 | T05 | 완료 |
| H4 | 인증키로 정류소 하나(예: 집 앞) 응답 XML을 받아 `proxy/test/fixtures/arrivals-real.xml` 로 저장 (인증키는 지우고) | T05 | 완료 (tools/fetch_bus_samples.ps1) |
| H5 | 대전교통공사 역별 시간표를 `tools/` 의 CSV 형식으로 정리해 `data/timetable.csv` 에 두기 | T03 | 완료 (공사 엑셀 자동 변환) |
| H6 | 프록시 배포: `wrangler secret put SERVICE_KEY / APP_TOKEN`, `wrangler deploy`, `local.properties` 에 주소·토큰 입력 | 버스 실사용 | 완료 (https://daejeon-transit-proxy.naru-transit.workers.dev) |
| H7 | "대전광역시 정류소 정보" · "노선정보조회" API 활용신청 | T06, T07, T08 | 완료 |

## 에이전트 작업

| ID | 작업 | 선행 조건 | 동시 진행 | 상태 |
| --- | --- | --- | --- | --- |
| [T01](T01-first-build.md) | 첫 빌드 통과시키기 (컴파일 오류 수정) | Android SDK가 있는 환경 | 혼자 먼저 | 완료 |
| [T02](T02-build-security.md) | 빌드 보안: 래퍼 검증, 의존성 검증, CI, Dependabot, SECURITY.md | T01 | T04와 가능 | 진행 중 (CI 첫 실행 확인 남음) |
| [T03](T03-real-timetable.md) | 실제 지하철 시간표 반영과 데이터 검증 테스트 | T01, H5 | T04와 가능 | 진행 중 (실기기에서 예시 안내 사라짐 확인만 남음) |
| [T04](T04-holidays.md) | 공휴일 데이터 검증과 다음 해 갱신 구조 | T01 | T02, T03과 가능 | 진행 중 (2027 월력요항 발표 후 재대조) |
| [T05](T05-bus-response.md) | 버스 실제 응답에 맞춰 프록시 파싱 확정 | H4 | T02~T04와 가능 | 완료 (docs/bus-api.md) |
| [T06](T06-stop-search.md) | 정류장 이름 검색 (프록시 `/stops`) | T05, H7 | 혼자 | 대기 |
| [T07](T07-nearby.md) | 내 주변 탭 (위치 기반 가까운 정류장) | T06 | T08과 가능 | 대기 |
| [T08](T08-route-detail.md) | 노선 상세 (정류장 목록과 버스 위치) | T05, H7 | T07과 가능 | 대기 |
| [T09](T09-ui-polish.md) | UI 다듬기: 다크 모드, 큰 글씨, 접근성 | T01 | T05~T08과 가능 | 진행 중 (실기기 다크 모드·글꼴 200%·TalkBack 확인 남음) |
| [T10](T10-public-release-check.md) | 공개 전 점검: 기록 비밀값 검사, 보안 문서 | T02, H2 | 마지막 | 대기 |

## 권장 순서

```
T01 ─┬─ T02 ─────────────────┐
     ├─ T04                  ├─ T10 (공개 전)
     ├─ T03 (H5 필요)        │
     └─ T09                  │
H4 ── T05 ─┬─ T06 ── T07     │
     H7 ───┴─ T08 ───────────┘
```
