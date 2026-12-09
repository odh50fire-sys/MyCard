package com.couplecard.manager.data.model

import java.util.UUID

enum class CardOwner(val displayName: String) {
    DONGHO("오동호"),
    HEEJUNG("이희정")
}

enum class OwnerFilter(val label: String) {
    ALL("부부 합산"),
    DONGHO("오동호"),
    HEEJUNG("이희정")
}

enum class CardType(val label: String, val taxDeductionRate: Double) {
    CREDIT("신용카드", 0.15),
    CHECK("체크카드", 0.30),
    PREPAID("지역화폐/선불", 0.30)
}

enum class BenefitCategory(val label: String, val emoji: String, val defaultKeywords: List<String>) {
    ALL("전가맹점", "💳", emptyList()),
    FUEL("주유/충전", "⛽", listOf("주유", "칼텍스", "SK에너지", "S-OIL", "에쓰오일", "오일뱅크", "알뜰주유", "충전소", "LPG", "전기차")),
    AUTO("정비/주차/세차", "🚗", listOf("주차", "파킹", "세차", "정비", "카센터", "오토오아시스", "스피드메이트", "타이어", "자동차보험", "손해보험")),
    MART("마트/할인점", "🛒", listOf("이마트", "트레이더스", "노브랜드", "롯데마트", "홈플러스", "하나로마트", "마트", "슈퍼", "식자재")),
    COSTCO("코스트코", "🥩", listOf("코스트코", "COSTCO")),
    COUPANG("쿠팡/배달", "📦", listOf("쿠팡", "COUPANG", "쿠팡이츠", "쿠팡플레이", "배달의민족", "우아한형제들", "요기요", "대구로")),
    ONLINE("온라인/간편결제", "🛍️", listOf("네이버페이", "Npay", "스마트스토어", "카카오페이", "11번가", "G마켓", "옥션", "SSG", "무신사", "컬리")),
    DEPARTMENT("백화점", "🏬", listOf("신세계백화점", "신세계", "현대백화점", "롯데백화점", "백화점", "아울렛")),
    CAFE("카페/디저트", "☕", listOf("스타벅스", "투썸", "메가커피", "메가MGC", "컴포즈", "빽다방", "이디야", "폴바셋", "커피빈", "할리스", "카페", "커피", "베이커리", "파리바게뜨", "뚜레쥬르")),
    DINING("외식/음식점", "🍽️", listOf("식당", "음식", "한식", "중식", "일식", "양식", "고기", "치킨", "피자", "맥도날드", "버거킹", "롯데리아", "맘스터치", "서브웨이", "레스토랑")),
    CONVENIENCE("편의점", "🏪", listOf("GS25", "CU", "씨유", "세븐일레븐", "코리아세븐", "이마트24", "편의점")),
    TELECOM_APT("통신/관리비", "🏢", listOf("SKT", "SK텔레콤", "KT", "LGU+", "LG유플러스", "통신", "알뜰폰", "아파트관리비", "관리비", "도시가스", "한전")),
    TRANSIT("대중교통/택시", "🚌", listOf("교통", "버스", "지하철", "티머니", "캐시비", "택시", "카카오T", "코레일", "SRT", "철도")),
    CULTURE("영화/문화/공공", "🎬", listOf("CGV", "롯데시네마", "메가박스", "영화", "놀이공원", "에버랜드", "롯데월드", "이월드", "워터파크", "미술관", "박물관", "체육", "수영장", "공영주차", "서점", "교보문고")),
    TRAVEL("해외/여행", "✈️", listOf("해외", "USD", "JPY", "EUR", "면세점", "항공", "호텔", "아고다", "트립닷컴", "에어비앤비")),
    MEDICAL_EDU("병원/육아/기타", "🏥", listOf("병원", "의원", "약국", "치과", "소아과", "한의원", "학원", "어린이집", "유치원", "아이조아"))
}

data class BenefitRule(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "",
    val category: BenefitCategory = BenefitCategory.ALL,
    val keywords: List<String> = emptyList(),
    val requiredPrevMonthSpend: Long = 0L, // 0이면 무실적 혜택
    val ratePercent: Double = 0.0,
    val fixedDiscountAmount: Long = 0L,
    val minPaymentPerTx: Long = 0L,
    val monthlyCapAmount: Long = 0L, // 0이면 한도 없음
    val tier2RequiredSpend: Long = 0L,
    val tier2RatePercent: Double = 0.0,
    val tier2MonthlyCapAmount: Long = 0L,
    val tier3RequiredSpend: Long = 0L,
    val tier3MonthlyCapAmount: Long = 0L,
    val description: String = "",
    val excludesFromPerformanceWhenApplied: Boolean = false
)

data class CardProfile(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "",
    val issuer: String = "",
    val owner: CardOwner = CardOwner.DONGHO,
    val cardType: CardType = CardType.CREDIT,
    val colorHex: Long = 0xFF1E40AF,
    val tier1Target: Long = 0L,
    val tier2Target: Long = 0L,
    val tier3Target: Long = 0L,
    val isTargetPerformanceList: Boolean = true, // true: 리스트1(실적 채울 카드), false: 리스트2(안 채울 카드)
    val sortOrder: Int = 0,
    val initialPrevMonthSatisfiedTier: Int = 1, // 첫 달 사용자 수동 체크 (0: 미충족, 1: 1구간, 2: 2구간, 3: 3구간)
    val useManualPrevMonthOverride: Boolean = false, // true면 전월 데이터 대신 수동 체크값을 강제 우선 적용
    val sharedMonthlyCapTiers: Map<Int, Long> = emptyMap(), // 통합 할인한도형 카드용 (예: 1->5000, 2->10000, 3->15000)
    val performanceAdjustments: Map<String, Long> = emptyMap(), // "YYYY-MM" -> 보정 금액(+/-)
    val autoExcludeKeywords: List<String> = listOf("국세", "지방세", "과태료", "상품권", "기프트카드", "선불충전", "연회비"),
    val cardNumberDigits: String = "", // 카드번호 식별 4자리 (예: "0331", "8054")
    val smsMatchKeywords: List<String> = emptyList(),
    val benefits: List<BenefitRule> = emptyList(),
    val memo: String = ""
)

data class CardTransaction(
    val id: String = UUID.randomUUID().toString(),
    val cardId: String = "",
    val owner: CardOwner = CardOwner.DONGHO,
    val amount: Long = 0L,
    val merchant: String = "",
    val category: BenefitCategory = BenefitCategory.ALL,
    val timestamp: Long = System.currentTimeMillis(),
    val yearMonth: String = "", // "YYYY-MM"
    val year: Int = 2026,
    val excludeFromPerformance: Boolean = false,
    val estimatedBenefitAmount: Long = 0L,
    val matchedBenefitId: String? = null,
    val rawMessage: String = "",
    val source: String = "MANUAL", // SMS, PUSH, PASTE, MANUAL
    val isCancelled: Boolean = false
)

data class CustomMessagePattern(
    val id: String = UUID.randomUUID().toString(),
    val cardId: String = "",
    val owner: CardOwner = CardOwner.DONGHO,
    val patternName: String = "",
    val mustContainKeywords: List<String> = emptyList(),
    val sampleMessage: String = "",
    val merchantLineIndex: Int? = null,
    val createdAt: Long = System.currentTimeMillis()
)

enum class TaxFilingMode(val label: String, val description: String) {
    DUAL_INCOME("맞벌이 (각자 정산)", "동호님과 희정님이 각자 총급여의 25% 기준과 공제 한도를 별도로 계산합니다."),
    SPOUSE_MIDYEAR_RETIRE("배우자 연중 퇴직 (내년 5월 퇴직)", "퇴직 전 근로기간 지출과 퇴직 후 공제 사각지대를 구분하여 최적 명의를 안내합니다."),
    SINGLE_INCOME("외벌이 (배우자 부양가족 합산)", "희정님 연간 총급여 500만 원 이하 기준으로 동호님 앞으로 부부 카드 사용액을 합산 공제합니다.")
}

data class TaxSettings(
    val mode: TaxFilingMode = TaxFilingMode.DUAL_INCOME,
    val donghoAnnualSalary: Long = 65_000_000L,
    val heejungAnnualSalary: Long = 42_000_000L,
    val retirementMonth: Int = 5, // 내년 5월 퇴직 기본값
    val donghoCustomTaxRatePercent: Double? = null,
    val heejungCustomTaxRatePercent: Double? = null,
    val donghoExtraCashReceipt: Long = 0L,
    val heejungExtraCashReceipt: Long = 0L
)

data class FirebaseSyncConfig(
    val enabled: Boolean = false,
    val projectId: String = "",
    val apiKey: String = "",
    val applicationId: String = "1:000000000000:android:couplecardmanager",
    val coupleRoomCode: String = "dongho-heejung-card",
    val kakaoRestApiKey: String = ""
)

data class CoupleSharedBundle(
    val cards: List<CardProfile> = emptyList(),
    val transactions: List<CardTransaction> = emptyList(),
    val customPatterns: List<CustomMessagePattern> = emptyList(),
    val taxSettings: TaxSettings = TaxSettings(),
    val updatedAt: Long = System.currentTimeMillis()
)
