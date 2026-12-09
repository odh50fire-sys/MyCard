# 프로젝트 필수 규칙 (항상 준수)

1. **GitHub 한글 한 줄 커밋 백업 규칙**
   - 모든 작업 완료 후에는 코드 백업이 가능하도록 변경 사항을 스테이징(`git add -A`)하고, **한글로 간략한 한 줄 커밋 메시지**를 작성하여 GitHub(`origin main`)에 `commit` 및 `push`한다.

2. **APK 버전 변경 시 데이터·설정값 무손실 유지 규칙**
   - 앱 서명키(`app/couple-signing.p12`)와 `applicationId`(`com.couplecard.manager`)는 절대 변경하지 않는다.
   - 설정값, 수집된 메시지/이용내역, 커스텀 문자 패턴, 카드 목록, 연말정산 설정 등 데이터베이스·로컬 저장소(`SharedPreferences`, `couple_card_bundle_v1.json`, Firestore)로 관리되는 모든 데이터는 APK 버전이 올라가더라도 절대 유실되거나 초기화되어서는 안 된다.
   - 데이터 모델(`Models.kt`)에 새 필드를 추가하거나 구조를 변경할 때는 반드시 **이전 버전 JSON 역직렬화(`Gson`) 시 누락/null 필드를 기본값으로 안전 복원(Sanitize & 마이그레이션)**하고, 파싱 예외 시에도 기존 저장 파일과 백업 파일(`.bak`)이 덮어써져 유실되지 않도록 방어 코드를 유지한다.
