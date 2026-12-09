# 💳 부부 맞춤형 카드 매니저 APK (오동호 · 이희정)

부부가 보유한 **신용카드·체크카드·지역화폐(12종)**의 결제 내역을 각자 스마트폰에서 자동 수집하고, **무료 Google Firebase Cloud Firestore**를 통해 실시간으로 동일한 데이터를 공유·관리하는 안드로이드 앱입니다.

---

## 1. GitHub Actions에서 APK 자동 빌드 & 다운로드하기

내 컴퓨터에 Android Studio나 Java를 설치할 필요 없이 GitHub에서 바로 APK를 빌드해 받을 수 있습니다.

1. GitHub에 **Private(비공개) 저장소**를 하나 새로 만듭니다.
2. 이 폴더(`카드관리`)의 모든 파일을 `main` 브랜치에 Push(업로드)합니다.
   ```bash
   git init
   git add .
   git commit -m "Initial couple card manager app"
   git branch -M main
   git remote add origin <내_GitHub_저장소_URL>
   git push -u origin main
   ```
3. GitHub 저장소 상단 **`Actions`** 탭으로 들어가면 `Build Android APK`가 자동 실행되며 단위 테스트(`testReleaseUnitTest`)와 서명된 APK 빌드를 수행합니다.
4. 약 2~3분 뒤 빌드가 완료되면 저장소 우측 **`Releases`** 메뉴(또는 Actions 실행 결과 하단 `Artifacts`)에서 **`couple-card-manager.apk`**를 스마트폰으로 다운로드하여 설치하세요.
   - 앱 서명키(`app/couple-signing.p12`)가 프로젝트에 포함되어 있으므로, 추후 기능을 수정해 다시 빌드해도 **기존 데이터를 유지한 채 덮어쓰기 업데이트**가 됩니다.

---

## 2. 무료 Google Firebase 실시간 부부 연동 설정 (3분 완성)

구글 Firebase 무료 요금제(Spark 플랜: 일 읽기 5만건 / 쓰기 2만건 무료)를 사용해 두 분 폰을 실시간 연결합니다.

1. [Firebase 콘솔](https://console.firebase.google.com/) 접속 → **프로젝트 만들기** (Google 애널리틱스는 꺼도 됩니다).
2. 좌측 메뉴 **빌드 → Firestore Database → 데이터베이스 만들기** → 위치 `asia-northeast3 (Seoul)` 선택 → **테스트 모드**로 시작.
   - *(보안 팁)* 테스트 모드는 30일 뒤 만료되므로 Firestore **규칙(Rules)** 탭에 아래처럼 공유 방 코드 경로만 허용하도록 바꿔두면 기간 제한 없이 안전하게 평생 무료로 쓸 수 있습니다.
   ```javascript
   rules_version = '2';
   service cloud.firestore {
     match /databases/{database}/documents {
       match /couple_rooms/dongho-heejung-card/{document=**} {
         allow read, write: if true;
       }
     }
   }
   ```
   *(방 코드 `dongho-heejung-card`는 두 분만 아는 비밀 문자열로 바꿔 쓰시는 것을 권장합니다.)*
3. Firebase 프로젝트 설정(⚙️) → **내 앱 → 웹(`</>`) 앱 추가** → 화면에 나오는 `firebaseConfig = { apiKey: "...", projectId: "...", appId: "..." }` 부분을 그대로 복사합니다.
4. **동호님 스마트폰** 앱 우측 상단 ⚙️ **설정 → 2. 부부 실시간 데이터 연동 → 연동 설정**에서 **`원터치 붙여넣기`** 칸에 방금 복사한 내용을 그대로 붙여넣고 **저장 및 연결**을 누릅니다.
5. 설정 화면에 생긴 **`코드복사`** 버튼을 눌러 카카오톡으로 희정님께 보내고, **희정님 스마트폰**의 동일한 연동 설정 화면에 붙여넣으면 두 폰이 즉시 같은 데이터를 바라봅니다!

---

## 3. (선택) 카카오 로컬 API 보조 연동 (혜택찾기 장소 자동 매칭)

- 카카오 API 키 없이도 12종 보유 카드의 가맹점 키워드 및 12개 업종 퀵 태그 검색은 **100% 작동**합니다.
- 동네 식당·카페 상호명(`예: 범어동 김밥천국`)을 쳤을 때 카카오맵 데이터로 업종을 자동 판별하고 싶다면:
  1. [카카오 디벨로퍼스](https://developers.kakao.com/) 로그인 → 애플리케이션 추가 → **REST API 키** 복사
  2. 앱 **설정 → Firebase 연동 설정** 창 하단의 **`(선택) 카카오 REST API 키`** 칸에 입력 (개인 첫 앱 기준 일 10만 건 무료).

---

## 4. 스마트폰 초기 세팅 체크리스트

1. **내 기기 사용자 선택**: 동호님 폰은 `오동호`, 희정님 폰은 `이희정` 선택. (KB국민·삼성카드처럼 부부가 같은 카드사를 써도 소유자 폰 기준으로 자동 구분됩니다.)
2. **문자(SMS) + 앱푸시 알림 권한 허용**:
   - **문자 권한**: 메인 화면 `[메시지 수집 및 분석]` 버튼 클릭 시 자동 요청.
   - **앱푸시 알림 접근 허용**: 토스뱅크 체크, 대구로페이(iM샵), 트래블로그(하나머니), Npay머니, MG스마트알림은 SMS가 아닌 앱 푸시로 오므로 설정 화면 `[앱푸시 알림 접근 허용]`에서 스위치를 켜두면 결제 즉시 자동 기록됩니다. (삼성페이와 카드 문자가 3분 내 동시 도착하면 자동으로 1건으로 병합됩니다.)
3. **지난달 실적 충족 여부 체크**: 설정 화면 3번 섹션에서 각 카드별 지난달 실적 달성 상태를 한 번 체크해 두면 첫날부터 **혜택상세·혜택찾기**가 정확하게 동작합니다.
