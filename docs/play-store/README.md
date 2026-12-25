# 플레이스토어 출시 준비

앱 ID: **`com.naru.transit`** (한 번 올리면 바꿀 수 없다) · targetSdk 36

지금은 GitHub 릴리스로 APK 를 배포하고, 플레이스토어 출시는 미뤄 둔 상태다.

## 진행 상황

| 단계 | 할 일 | 누가 | 상태 |
| --- | --- | --- | --- |
| 앱 | 앱 ID `com.naru.transit`, targetSdk 36, 버전 1.0.0 | Claude | ✅ |
| 앱 | 정확한 알람 권한 제거 (막차 알림은 5분 창) | Claude | ✅ |
| 앱 | 릴리스 서명 설정 (local.properties 에서 읽음), AAB 빌드 확인 | Claude | ✅ |
| 앱 | 릴리스(R8) 빌드 실기기 확인 | Claude | ✅ 검색·노선·시간표, 크래시 0 |
| 문서 | [개인정보처리방침](privacy-policy.md), [스토어 문구](listing.md), [데이터 보안·콘텐츠 답변](data-safety.md) | Claude | ✅ 초안 |
| 이미지 | 아이콘 512, 대표 이미지 1024×500, 휴대폰 스크린샷 8장 (`graphics/`) | Claude | ✅ |
| 키 | 업로드 키 만들기: `powershell -ExecutionPolicy Bypass -File tools\make_upload_key.ps1` | 사람 | ✅ |
| 카카오 | 카카오 콘솔 Android 플랫폼에 패키지 `com.naru.transit` + 키 해시 추가 | 사람 | 디버그·업로드 ✅, Play 앱 서명은 출시할 때 |
| 계정 | Play Console 개발자 등록 (25달러, 본인 확인) | 사람 | ⬜ |
| 정책 | 개인정보처리방침을 **공개 주소**에 게시, 연락 이메일 정하기 | 사람 | ⬜ |
| 데이터 | 공공데이터포털 버스 API 들을 **운영계정**으로 신청 (개발계정은 하루 1만 건) | 사람 | 신청함 (승인 여부 확인 필요) |
| 법 | 위치정보 관련 신고 필요 여부 확인 (위치를 기기 밖으로 보내지 않음) | 사람 | ⬜ |
| 테스트 | 비공개 테스트: 테스터 12명 이상 × 14일 연속 (개인 계정) | 사람 | ⬜ |
| 출시 | 정식 출시 신청 → 심사 | 사람 | ⬜ |

## 업로드 파일 만들기

```bash
./gradlew bundleRelease      # → app/build/outputs/bundle/release/app-release.aab
```
`local.properties` 에 `release.*` 가 있으면 업로드 키로 서명된다. 없으면 서명되지 않은 파일이 나온다(업로드 불가).

## 개인정보처리방침 게시

저장소가 공개라 `docs/play-store/privacy-policy.md` 의 GitHub 주소를 그대로 쓸 수 있다. 출시 전에 시행일과 연락처를 채운다.

## 앱 ID 를 바꾼 영향

- 휴대폰에서는 예전 앱(`com.daejeontransit.app`)과 **다른 앱**이다. 즐겨찾기·위젯 설정은 옮겨지지 않는다 (백업 제외 설정).
- 코드 패키지(namespace `com.daejeontransit.app`)는 그대로다.
