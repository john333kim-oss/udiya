# 어디야 (udiya)

부모가 아이의 날짜별 이동 경로를 확인하는 개인용 안드로이드 앱입니다.

- **아이 폰**(갤럭시 폴드3): 정한 시작·종료 시간 동안 5분마다 위치를 기록합니다. 기록 중에는 상시 알림이 보입니다.
  위치는 폰에 먼저 저장되고, 아이 Google 드라이브의 시트 `어디야 위치기록`에 한 행씩(날짜·시각·위도·경도·정확도) 올라갑니다.
  인터넷이 안 되면 폰에 쌓아 두었다가 연결되면 올립니다. 시트는 부모 이메일에 읽기 전용으로 공유됩니다.
- **부모 폰**(갤럭시 S24+): 공유받은 시트 링크를 한 번 붙여 넣으면 홈(오늘 경로)과 기록(캘린더) 탭에서 지도로 봅니다.
- 지도: OpenStreetMap(키 필요 없음).

## 설치

폰 브라우저에서: https://github.com/john333kim-oss/udiya/releases/latest/download/udiya.apk

## Google Cloud 설정 (한 번)

RunKKRun과 같은 Cloud 프로젝트를 써도 됩니다.

1. API 및 서비스 > 라이브러리: **Google Sheets API**, **Google Drive API** 사용 설정
2. 사용자 인증 정보 > OAuth 클라이언트 ID 만들기 > **Android**
   - 패키지 이름: `app.udiya`
   - SHA-1: `CF:90:92:91:AA:9E:78:39:72:2A:51:CE:79:CA:B2:EA:21:E8:FD:9F` (저장소의 debug.keystore, RunKKRun과 같음)
3. OAuth 동의 화면 > 데이터 액세스: `.../auth/drive.file`, `.../auth/spreadsheets.readonly` 추가
4. 대상: 테스트 상태라면 아이 계정과 부모 계정을 테스트 사용자로 추가.
   테스트 상태에서는 연동이 7일마다 풀릴 수 있어(추정), '프로덕션으로 게시'를 권장합니다(본인용은 심사 없이 경고 화면만 뜸).

## 권한

| 폰 | 범위 | 이유 |
|---|---|---|
| 아이 | `drive.file` | 앱이 만든 시트만 만들고 쓰고 공유 |
| 부모 | `spreadsheets.readonly` | 공유받은 시트 읽기 |

## 빌드

`main`에 push하면 GitHub Actions가 테스트 후 APK를 만들어 Release에 올립니다.
