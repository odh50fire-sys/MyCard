# 💳 부부 맞춤형 카드 매니저 APK (`v1.2.0` 완전 자동 수집 + 공유·복붙 통합판)

부부가 보유한 **신용카드·체크카드·지역화폐(12종)**의 결제 문자와 앱 푸시 알림을 **100% 자동 수집**하고, **무료 Google Firebase Cloud Firestore**를 통해 실시간으로 동일한 데이터를 공유·관리하는 안드로이드 앱입니다.

---

## 1. 갤럭시 S26 등 최신 안드로이드 설치 가이드 (`adb install` 사용)

Google Play 프로텍트의 '고급 사기 방지' 정책은 브라우저/내파일 앱을 통한 직접 설치 시에만 `READ_SMS`·`알림 접근` 권한을 차단합니다. **PC에서 USB 케이블로 `adb install`을 실행하면 보안 차단 없이 한 번에 깔끔하게 설치됩니다.**

### ① 스마트폰 준비 (최초 1회)
1. `설정 → 휴대전화 정보 → 소프트웨어 정보 → 빌드번호`를 **7번 연속 터치** → `개발자 모드를 켰습니다` 확인
2. `설정` 맨 아래 `개발자 옵션 → USB 디버깅` **켜기**
3. USB 케이블로 PC와 연결 후 스마트폰에 뜨는 **`USB 디버깅 허용`** 팝업에서 **`항상 허용`** 체크 후 허용

### ② PC에서 APK 설치 실행
1. [Google 공식 Android Platform Tools (Windows)](https://dl.google.com/android/repository/platform-tools-latest-windows.zip) 다운로드 후 압축 해제
2. GitHub **`Releases`**에서 최신 `couple-card-manager.apk` 다운로드 후 같은 폴더에 넣기
3. 해당 폴더에서 터미널(PowerShell/CMD)을 열고 아래 명령 실행:
   ```bash
   .\adb.exe install -r couple-card-manager.apk
   ```
   *(업데이트 시에도 `-r` 옵션 덕분에 기존 데이터를 유지한 채 그대로 덮어쓰기 설치됩니다.)*

### ③ 설치 후 `제한된 설정 허용` & 권한 켜기 (중요!)
Android 13~16 기기에서는 사이드로딩/ADB 설치 앱의 민감 권한 보호를 위해 아래 1단계가 추가로 필요할 수 있습니다.
1. 앱을 먼저 한 번 실행한 뒤, 스마트폰 `설정 → 애플리케이션 → 부부 카드매니저`로 들어갑니다.
2. 우측 상단 **`⋮` (점 3개)** 메뉴 → **`제한된 설정 허용`** 클릭 (지문/PIN 인증)
3. 앱 ⚙️ **설정 → 1. 내 기기 사용자 및 자동 수집 권한**에서:
   - **`문자(SMS) 권한 허용`** 터치 → 허용
   - **`앱푸시 알림 접근 허용`** 터치 → `부부 카드매니저` 스위치 **켜기** *(토스뱅크, 대구로페이, 트래블로그, Npay머니, MG스마트알림 자동 수집용)*

---

## 2. 무료 Google Firebase 실시간 부부 연동 설정 (3분 완성)

1. [Firebase 콘솔](https://console.firebase.google.com/) → 프로젝트 만들기 → **Firestore Database 만들기** (`asia-northeast3 (Seoul)`) → 테스트 모드로 시작.
   - *(만료 없는 보안 규칙)*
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
2. 프로젝트 설정(⚙️) → **웹(`</>`) 앱 추가** → `firebaseConfig = { ... }` 복사.
3. **동호님 폰** 앱 ⚙️ **설정 → 2. 부부 실시간 데이터 연동 → 연동 설정 → `원터치 붙여넣기`**에 붙여넣고 저장.
4. **`코드복사`** 버튼을 눌러 카카오톡으로 희정님께 보내고, **희정님 폰**의 연동 설정에 붙여넣으면 실시간 동기화가 시작됩니다!
