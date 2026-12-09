package com.couplecard.manager.data.preset

import com.couplecard.manager.data.model.*

object DefaultCardsPreset {

    fun createInitial12Cards(): List<CardProfile> = listOf(
        // ==================== 오동호 님 (8종) ====================
        CardProfile(
            id = "dongho_kb_tantan_auto",
            name = "KB 국민 탄탄대로 오토카드",
            issuer = "KB국민",
            owner = CardOwner.DONGHO,
            cardType = CardType.CREDIT,
            colorHex = 0xFFB45309,
            tier1Target = 500_000L,
            tier2Target = 1_200_000L,
            isTargetPerformanceList = true,
            sortOrder = 1,
            initialPrevMonthSatisfiedTier = 1,
            autoExcludeKeywords = listOf("국세", "지방세", "관리비", "상품권", "기프트카드", "대학등록금", "연회비"),
            smsMatchKeywords = listOf("KB국민", "국민카드", "KB Pay", "탄탄대로"),
            memo = "주유·차량 특화 카드 (주의: 할인 적용된 결제건은 전월 실적에서 자동 제외 처리됨)",
            benefits = listOf(
                BenefitRule(
                    id = "kb_auto_fuel",
                    title = "전 주유소·충전소 10~15% 청구할인",
                    category = BenefitCategory.FUEL,
                    keywords = listOf("주유", "GS칼텍스", "SK에너지", "S-OIL", "에쓰오일", "현대오일뱅크", "충전소", "LPG"),
                    requiredPrevMonthSpend = 500_000L,
                    ratePercent = 10.0,
                    monthlyCapAmount = 20_000L,
                    tier2RequiredSpend = 1_200_000L,
                    tier2RatePercent = 15.0,
                    tier2MonthlyCapAmount = 50_000L,
                    description = "전월 50만↑ 10%(월 2만 한도) / 120만↑ 15%(월 5만 한도). 할인 적용 매출은 전월 실적 제외",
                    excludesFromPerformanceWhenApplied = true
                ),
                BenefitRule(
                    id = "kb_auto_maint",
                    title = "차량정비·주차장·세차장 10% 할인",
                    category = BenefitCategory.AUTO,
                    keywords = listOf("주차", "파킹", "세차", "정비", "카센터", "스피드메이트", "오토오아시스", "타이어"),
                    requiredPrevMonthSpend = 500_000L,
                    ratePercent = 10.0,
                    monthlyCapAmount = 10_000L,
                    description = "전월 50만↑ 통합 월 1만 원 한도",
                    excludesFromPerformanceWhenApplied = true
                ),
                BenefitRule(
                    id = "kb_auto_telecom",
                    title = "통신요금 10% 청구할인",
                    category = BenefitCategory.TELECOM_APT,
                    keywords = listOf("SKT", "SK텔레콤", "KT", "LGU+", "LG유플러스", "통신"),
                    requiredPrevMonthSpend = 500_000L,
                    ratePercent = 10.0,
                    monthlyCapAmount = 10_000L,
                    description = "전월 50만↑ 이동통신 자동납부 10% 할인",
                    excludesFromPerformanceWhenApplied = true
                ),
                BenefitRule(
                    id = "kb_auto_conv",
                    title = "편의점 10% 청구할인",
                    category = BenefitCategory.CONVENIENCE,
                    keywords = listOf("GS25", "CU", "세븐일레븐", "이마트24", "편의점"),
                    requiredPrevMonthSpend = 500_000L,
                    ratePercent = 10.0,
                    monthlyCapAmount = 5_000L,
                    description = "전월 50만↑ 주요 편의점 10% 할인",
                    excludesFromPerformanceWhenApplied = true
                ),
                BenefitRule(
                    id = "kb_auto_insure",
                    title = "다이렉트 자동차보험 2만 원 할인",
                    category = BenefitCategory.AUTO,
                    keywords = listOf("손해보험", "화재", "자동차보험", "삼성화재", "현대해상", "DB손보", "KB손보"),
                    requiredPrevMonthSpend = 500_000L,
                    fixedDiscountAmount = 20_000L,
                    minPaymentPerTx = 100_000L,
                    monthlyCapAmount = 20_000L,
                    description = "전월 50만↑ 건당 10만 원 이상 자동차보험 결제 시 연 1회 2만 원 청구할인",
                    excludesFromPerformanceWhenApplied = true
                )
            )
        ),

        CardProfile(
            id = "dongho_samsung_shinsegae_sfc",
            name = "신세계 신백리워드 SFC 삼성카드",
            issuer = "삼성",
            owner = CardOwner.DONGHO,
            cardType = CardType.CREDIT,
            colorHex = 0xFF1D4ED8,
            tier1Target = 200_000L,
            tier2Target = 300_000L,
            isTargetPerformanceList = true,
            sortOrder = 2,
            initialPrevMonthSatisfiedTier = 2,
            smsMatchKeywords = listOf("삼성카드", "신백리워드", "신세계삼성"),
            memo = "기본 포인트 적립은 무실적·무한도! 이마트(20만)·CGV(30만) 할인은 실적 조건 적용",
            benefits = listOf(
                BenefitRule(
                    id = "sfc_shinsegae_dept",
                    title = "[무실적] 신세계백화점·외식·주유·교통 1~3% 적립",
                    category = BenefitCategory.DEPARTMENT,
                    keywords = listOf("신세계백화점", "신세계", "식당", "음식점", "주유", "택시", "대중교통", "편의점"),
                    requiredPrevMonthSpend = 0L,
                    ratePercent = 2.0,
                    monthlyCapAmount = 0L,
                    description = "전월 실적 및 한도 제한 없이 평일 1~1.5%, 주말 2~3% 신백리워드 포인트 무제한 적립"
                ),
                BenefitRule(
                    id = "sfc_shinsegae_all",
                    title = "[무실적] 국내외 전 가맹점 0.5~1% 무제한 적립",
                    category = BenefitCategory.ALL,
                    keywords = emptyList(),
                    requiredPrevMonthSpend = 0L,
                    ratePercent = 0.75,
                    monthlyCapAmount = 0L,
                    description = "전월 실적 조건 없이 평일 0.5% / 주말 1.0% 신백리워드 포인트 적립"
                ),
                BenefitRule(
                    id = "sfc_shinsegae_emart",
                    title = "이마트·트레이더스 6,000원 결제일 할인",
                    category = BenefitCategory.MART,
                    keywords = listOf("이마트", "트레이더스", "노브랜드", "에브리데이"),
                    requiredPrevMonthSpend = 200_000L,
                    ratePercent = 6.0,
                    fixedDiscountAmount = 6_000L,
                    minPaymentPerTx = 100_000L,
                    monthlyCapAmount = 6_000L,
                    description = "전월 20만↑ 건별 10만 원 이상 결제 시 월 1회 6,000원 할인"
                ),
                BenefitRule(
                    id = "sfc_shinsegae_cgv",
                    title = "CGV 영화 3,000원 할인 & 놀이공원 50%",
                    category = BenefitCategory.CULTURE,
                    keywords = listOf("CGV", "영화", "에버랜드", "롯데월드", "이월드", "놀이공원", "워터파크"),
                    requiredPrevMonthSpend = 300_000L,
                    fixedDiscountAmount = 3_000L,
                    minPaymentPerTx = 5_000L,
                    monthlyCapAmount = 3_000L,
                    description = "전월 30만↑ CGV 5천 원 이상 결제 시 월 1회 3,000원 할인, 주요 놀이공원 50% 현장할인"
                )
            )
        ),

        CardProfile(
            id = "dongho_toss_check",
            name = "토스뱅크 체크카드",
            issuer = "토스뱅크",
            owner = CardOwner.DONGHO,
            cardType = CardType.CHECK,
            colorHex = 0xFF2563EB,
            tier1Target = 0L,
            isTargetPerformanceList = true,
            sortOrder = 3,
            initialPrevMonthSatisfiedTier = 1,
            smsMatchKeywords = listOf("토스뱅크", "토스체크", "Toss"),
            memo = "전월 실적 없음 · 스위치 캐시백 모드에 따라 오프라인 영역별 정액 캐시백 또는 0.3% 즉시 캐시백",
            benefits = listOf(
                BenefitRule(
                    id = "toss_switch_offline",
                    title = "[무실적] 편의점·카페·외식·교통·마트 즉시 캐시백",
                    category = BenefitCategory.CAFE,
                    keywords = listOf("편의점", "GS25", "CU", "스타벅스", "카페", "커피", "식당", "버스", "지하철", "영화", "서점"),
                    requiredPrevMonthSpend = 0L,
                    ratePercent = 3.0,
                    fixedDiscountAmount = 500L,
                    minPaymentPerTx = 10_000L,
                    monthlyCapAmount = 14_000L,
                    description = "스위치 오프라인 캐시백 선택 시 1만 원 이상 500원 / 미만 100원 즉시 캐시백 (어디서나 모드 시 0.3%)"
                ),
                BenefitRule(
                    id = "toss_anywhere",
                    title = "[무실적] 국내외 전 가맹점 0.3% 캐시백 & 해외 수수료 면제",
                    category = BenefitCategory.ALL,
                    requiredPrevMonthSpend = 0L,
                    ratePercent = 0.3,
                    description = "전월 실적 없이 기본 캐시백 및 토스 외화통장 연동 시 해외 결제/ATM 수수료 면제"
                )
            )
        ),

        CardProfile(
            id = "dongho_daegu_ijoa",
            name = "대구 NEW 아이조아 체크카드 (2자녀)",
            issuer = "iM뱅크(BC)",
            owner = CardOwner.DONGHO,
            cardType = CardType.CHECK,
            colorHex = 0xFF059669,
            tier1Target = 0L,
            isTargetPerformanceList = true,
            sortOrder = 4,
            initialPrevMonthSatisfiedTier = 1,
            smsMatchKeywords = listOf("아이조아", "대구은행", "iM뱅크", "BC체크", "비씨체크"),
            memo = "대구 다자녀(2자녀) 우대 체크카드 · 공공시설 및 공영주차장 감면 필수 카드",
            benefits = listOf(
                BenefitRule(
                    id = "ijoa_public",
                    title = "[무실적] 대구 공영주차장·체육시설·미술관 20~50% 감면",
                    category = BenefitCategory.CULTURE,
                    keywords = listOf("공영주차", "대구미술관", "체육시설", "수영장", "문화예술회관", "이월드", "대구시설공단"),
                    requiredPrevMonthSpend = 0L,
                    ratePercent = 30.0,
                    description = "대구시 산하 공영주차장, 공공 체육·문화시설 다자녀(2자녀) 현장 요금 감면"
                ),
                BenefitRule(
                    id = "ijoa_partner",
                    title = "[무실적] 아이조아 제휴 병원·육아·외식 가맹점 우대 할인",
                    category = BenefitCategory.MEDICAL_EDU,
                    keywords = listOf("아이조아", "소아과", "병원", "의원", "약국", "어린이", "키즈"),
                    requiredPrevMonthSpend = 0L,
                    ratePercent = 5.0,
                    description = "대구 지역 아이조아 제휴 가맹점 현장 할인 및 연말정산 체크카드 30% 공제"
                )
            )
        ),

        CardProfile(
            id = "dongho_daeguro_pay",
            name = "대구로페이",
            issuer = "대구로페이",
            owner = CardOwner.DONGHO,
            cardType = CardType.PREPAID,
            colorHex = 0xFFDC2626,
            tier1Target = 0L,
            isTargetPerformanceList = true,
            sortOrder = 5,
            initialPrevMonthSatisfiedTier = 1,
            smsMatchKeywords = listOf("대구로페이", "iM샵", "대구사랑"),
            memo = "충전 시 10% 인센티브 할인(월 한도 내 최강 혜택) + 연말정산 30% 소득공제",
            benefits = listOf(
                BenefitRule(
                    id = "daeguro_local",
                    title = "[무실적] 대구 지역 가맹점 & 대구로 앱 실질 10% 충전할인",
                    category = BenefitCategory.DINING,
                    keywords = listOf("대구로", "식당", "음식점", "카페", "학원", "병원", "약국", "동네마트", "전통시장"),
                    requiredPrevMonthSpend = 0L,
                    ratePercent = 10.0,
                    monthlyCapAmount = 30_000L,
                    description = "월 30만 원 충전 한도 내 10% 선할인(최대 3만 원 혜택) + 대구로 배달/택시 추가 할인 쿠폰"
                )
            )
        ),

        CardProfile(
            id = "dongho_travellog",
            name = "트래블로그 체크카드",
            issuer = "하나",
            owner = CardOwner.DONGHO,
            cardType = CardType.CHECK,
            colorHex = 0xFF0D9488,
            tier1Target = 0L,
            isTargetPerformanceList = true,
            sortOrder = 6,
            initialPrevMonthSatisfiedTier = 1,
            smsMatchKeywords = listOf("트래블로그", "하나카드", "하나체크", "하나머니"),
            memo = "해외여행 100% 환율우대 & 수수료 면제, 국내 0.3% 무실적 적립",
            benefits = listOf(
                BenefitRule(
                    id = "travellog_overseas",
                    title = "[무실적] 해외 전 가맹점·ATM 수수료 면제 & 환율 100% 우대",
                    category = BenefitCategory.TRAVEL,
                    keywords = listOf("해외", "USD", "JPY", "EUR", "호텔", "항공", "면세", "트립", "아고다"),
                    requiredPrevMonthSpend = 0L,
                    ratePercent = 3.0,
                    description = "해외 브랜드 수수료·해외 서비스 수수료·해외 ATM 인출 수수료 전액 면제"
                ),
                BenefitRule(
                    id = "travellog_domestic",
                    title = "[무실적] 국내 전 가맹점 0.3% 하나머니 무제한 적립",
                    category = BenefitCategory.ALL,
                    requiredPrevMonthSpend = 0L,
                    ratePercent = 0.3,
                    description = "전월 실적 및 한도 제한 없이 국내 원화 결제 0.3% 적립"
                )
            )
        ),

        CardProfile(
            id = "dongho_npay_woori_check",
            name = "Npay 우리 체크카드",
            issuer = "우리",
            owner = CardOwner.DONGHO,
            cardType = CardType.CHECK,
            colorHex = 0xFF0284C7,
            tier1Target = 0L,
            isTargetPerformanceList = true,
            sortOrder = 7,
            initialPrevMonthSatisfiedTier = 1,
            smsMatchKeywords = listOf("우리카드", "우리체크", "Npay우리"),
            memo = "무실적 네이버페이 포인트 적립 + 해외 결제 수수료 면제",
            benefits = listOf(
                BenefitRule(
                    id = "npay_woori_all",
                    title = "[무실적] 국내외 가맹점 0.5~1.3% Npay 포인트 적립",
                    category = BenefitCategory.ALL,
                    keywords = listOf("네이버", "편의점", "식당", "카페", "온라인"),
                    requiredPrevMonthSpend = 0L,
                    ratePercent = 1.0,
                    description = "전월 실적 없이 기본 0.5% + Npay 머니 우리통장 연동 프로모션 시 최대 1.3% 적립, 해외 수수료 면제"
                )
            )
        ),

        CardProfile(
            id = "dongho_npay_money",
            name = "Npay포인트 머니",
            issuer = "네이버페이",
            owner = CardOwner.DONGHO,
            cardType = CardType.PREPAID,
            colorHex = 0xFF16A34A,
            tier1Target = 0L,
            isTargetPerformanceList = true,
            sortOrder = 8,
            initialPrevMonthSatisfiedTier = 1,
            smsMatchKeywords = listOf("네이버페이", "Npay", "네이버 파이낸셜", "머니결제"),
            memo = "네이버 쇼핑·스마트스토어 결제 시 고효율 적립 & 현금영수증 30% 소득공제",
            benefits = listOf(
                BenefitRule(
                    id = "npay_money_online",
                    title = "[무실적] 네이버 쇼핑·Npay 온라인 가맹점 1.5~3% 적립",
                    category = BenefitCategory.ONLINE,
                    keywords = listOf("네이버", "스마트스토어", "네이버페이", "Npay", "온라인"),
                    requiredPrevMonthSpend = 0L,
                    ratePercent = 2.5,
                    description = "네이버 쇼핑 기본 적립 + Npay 머니 충전 결제 추가 적립(최대 3%), 오프라인 현장결제 포인트 뽑기"
                )
            )
        ),

        // ==================== 이희정 님 (4종) ====================
        CardProfile(
            id = "heejung_coupang_wow_kb",
            name = "쿠팡 와우 카드 (KB국민)",
            issuer = "KB국민",
            owner = CardOwner.HEEJUNG,
            cardType = CardType.CREDIT,
            colorHex = 0xFFEA580C,
            tier1Target = 0L,
            isTargetPerformanceList = true,
            sortOrder = 9,
            initialPrevMonthSatisfiedTier = 1,
            smsMatchKeywords = listOf("KB국민", "국민카드", "KB Pay", "쿠팡와우"),
            memo = "전월 실적 조건 전혀 없이 쿠팡·쿠팡이츠 최강 적립",
            benefits = listOf(
                BenefitRule(
                    id = "coupang_wow_main",
                    title = "[무실적] 쿠팡·쿠팡이츠·쿠팡플레이 2~4% 쿠팡캐시 적립",
                    category = BenefitCategory.COUPANG,
                    keywords = listOf("쿠팡", "COUPANG", "쿠팡이츠", "쿠팡플레이"),
                    requiredPrevMonthSpend = 0L,
                    ratePercent = 4.0,
                    monthlyCapAmount = 40_000L,
                    description = "전월 실적 조건 없이 기본 2%(월 2만) + 프로모션 추가 적립 시 최대 4%(월 4만 한도)"
                ),
                BenefitRule(
                    id = "coupang_wow_other",
                    title = "[무실적] 기타 국내외 전 가맹점 0.2~1.2% 쿠팡캐시 적립",
                    category = BenefitCategory.ALL,
                    requiredPrevMonthSpend = 0L,
                    ratePercent = 1.2,
                    monthlyCapAmount = 12_000L,
                    description = "전월 실적 없이 쿠팡 외 가맹점 기본 0.2% (프로모션 적용 시 최대 1.2%, 월 1.2만 한도)"
                )
            )
        ),

        CardProfile(
            id = "heejung_costco_hyundai_ed2",
            name = "코스트코 현대카드 Ed2",
            issuer = "현대",
            owner = CardOwner.HEEJUNG,
            cardType = CardType.CREDIT,
            colorHex = 0xFF1E3A8A,
            tier1Target = 500_000L,
            isTargetPerformanceList = true,
            sortOrder = 10,
            initialPrevMonthSatisfiedTier = 1,
            smsMatchKeywords = listOf("현대카드", "코스트코"),
            memo = "코스트코 전용 결제 및 전월 50만 원 이상 시 코스트코 2~3% / 일반 1% 적립",
            benefits = listOf(
                BenefitRule(
                    id = "costco_ed2_store",
                    title = "코스트코 매장 2% · 코스트코 온라인몰 3% 적립",
                    category = BenefitCategory.COSTCO,
                    keywords = listOf("코스트코", "COSTCO"),
                    requiredPrevMonthSpend = 500_000L,
                    ratePercent = 2.5,
                    monthlyCapAmount = 40_000L,
                    description = "전월 50만↑ 코스트코 매장 2%, 온라인몰 3% 코스트코 리워드 포인트 적립 (연 50만P 한도)"
                ),
                BenefitRule(
                    id = "costco_ed2_general",
                    title = "코스트코 외 국내외 전 가맹점 1% 무제한 적립",
                    category = BenefitCategory.ALL,
                    requiredPrevMonthSpend = 500_000L,
                    ratePercent = 1.0,
                    monthlyCapAmount = 0L,
                    description = "전월 50만↑ 일반 가맹점 한도 없이 1% 적립"
                )
            )
        ),

        CardProfile(
            id = "heejung_kakaopay_mg_check",
            name = "카카오페이 체크카드 (새마을금고)",
            issuer = "새마을금고",
            owner = CardOwner.HEEJUNG,
            cardType = CardType.CHECK,
            colorHex = 0xFFCA8A04,
            tier1Target = 150_000L,
            tier2Target = 300_000L,
            tier3Target = 500_000L,
            sharedMonthlyCapTiers = mapOf(1 to 5_000L, 2 to 10_000L, 3 to 15_000L),
            isTargetPerformanceList = true,
            sortOrder = 11,
            initialPrevMonthSatisfiedTier = 1,
            smsMatchKeywords = listOf("새마을금고", "MG체크", "MG스마트", "카카오페이체크"),
            memo = "15만(한도 5천) / 30만(1만) / 50만(1.5만) 통합 할인한도 내에서 카카오페이 15%·카페 10% 고효율 체크카드",
            benefits = listOf(
                BenefitRule(
                    id = "mg_kakao_simple",
                    title = "카카오페이 간편결제 15% 할인 (월 4회)",
                    category = BenefitCategory.ONLINE,
                    keywords = listOf("카카오페이", "카카오", "간편결제"),
                    requiredPrevMonthSpend = 150_000L,
                    ratePercent = 15.0,
                    monthlyCapAmount = 5_000L,
                    tier2RequiredSpend = 300_000L,
                    tier2RatePercent = 15.0,
                    tier2MonthlyCapAmount = 10_000L,
                    tier3RequiredSpend = 500_000L,
                    tier3MonthlyCapAmount = 15_000L,
                    description = "전월 15만/30만/50만↑ 통합 할인한도(5천/1만/1.5만) 내 카카오페이 결제 15% 할인"
                ),
                BenefitRule(
                    id = "mg_kakao_cafe",
                    title = "스타벅스·커피빈 등 카페 10% & 패스트푸드 10% 할인",
                    category = BenefitCategory.CAFE,
                    keywords = listOf("스타벅스", "커피빈", "투썸", "이디야", "맥도날드", "버거킹", "롯데리아"),
                    requiredPrevMonthSpend = 150_000L,
                    ratePercent = 10.0,
                    monthlyCapAmount = 5_000L,
                    tier2RequiredSpend = 300_000L,
                    tier2RatePercent = 10.0,
                    tier2MonthlyCapAmount = 10_000L,
                    tier3RequiredSpend = 500_000L,
                    tier3MonthlyCapAmount = 15_000L,
                    description = "통합 할인한도 내 주요 커피전문점 및 패스트푸드 10% 할인 (각 월 2회)"
                ),
                BenefitRule(
                    id = "mg_kakao_coupang_conv",
                    title = "소셜커머스(쿠팡 등) 10% · 편의점 5% · 영화 2천원 할인",
                    category = BenefitCategory.CONVENIENCE,
                    keywords = listOf("쿠팡", "GS25", "CU", "세븐일레븐", "CGV", "롯데시네마", "메가박스"),
                    requiredPrevMonthSpend = 150_000L,
                    ratePercent = 7.5,
                    monthlyCapAmount = 5_000L,
                    tier2RequiredSpend = 300_000L,
                    tier2RatePercent = 7.5,
                    tier2MonthlyCapAmount = 10_000L,
                    tier3RequiredSpend = 500_000L,
                    tier3MonthlyCapAmount = 15_000L,
                    description = "통합 할인한도 내 소셜커머스 10%(월 4회), 편의점 5%(월 2회), 영화 7천원↑ 결제 시 2,000원 할인"
                )
            )
        ),

        CardProfile(
            id = "heejung_samsung_sfc_id_all",
            name = "삼성 SFC iD ALL 카드",
            issuer = "삼성",
            owner = CardOwner.HEEJUNG,
            cardType = CardType.CREDIT,
            colorHex = 0xFF4F46E5,
            tier1Target = 400_000L,
            tier2Target = 700_000L,
            isTargetPerformanceList = true,
            sortOrder = 12,
            initialPrevMonthSatisfiedTier = 1,
            // 아파트 관리비가 전월 실적에 포함되는 핵심 장점 반영!
            autoExcludeKeywords = listOf("국세", "지방세", "과태료", "상품권", "기프트카드", "대학등록금", "연회비"),
            smsMatchKeywords = listOf("삼성카드", "iD ALL", "SFC"),
            memo = "아파트 관리비가 전월 실적에 인정되는 알짜 생활비 카드 (40만/70만 구간별 한도 적용)",
            benefits = listOf(
                BenefitRule(
                    id = "sfc_id_all_base",
                    title = "[무실적] 국내외 전 가맹점 0.5% 기본 할인",
                    category = BenefitCategory.ALL,
                    requiredPrevMonthSpend = 0L,
                    ratePercent = 0.5,
                    monthlyCapAmount = 0L,
                    description = "전월 실적 조건 및 한도 제한 없이 국내외 가맹점 0.5% 결제일 할인"
                ),
                BenefitRule(
                    id = "sfc_id_all_shopping",
                    title = "백화점·할인점(마트)·슈퍼 최다 이용 영역 5% 할인",
                    category = BenefitCategory.MART,
                    keywords = listOf("이마트", "트레이더스", "롯데마트", "홈플러스", "백화점", "신세계", "현대백화점", "롯데백화점", "슈퍼", "하나로마트"),
                    requiredPrevMonthSpend = 400_000L,
                    ratePercent = 5.0,
                    monthlyCapAmount = 5_000L,
                    tier2RequiredSpend = 700_000L,
                    tier2RatePercent = 5.0,
                    tier2MonthlyCapAmount = 10_000L,
                    description = "전월 40만↑ 월 5천 원 / 70만↑ 월 1만 원 한도 (백화점·할인점·슈퍼 중 월 최다 지출 영역 자동 5%)"
                ),
                BenefitRule(
                    id = "sfc_id_all_fixed",
                    title = "주유·이동통신·아파트관리비 정기결제 2.5% 할인",
                    category = BenefitCategory.TELECOM_APT,
                    keywords = listOf("아파트관리비", "관리비", "SKT", "KT", "LGU+", "통신", "주유", "칼텍스", "SK에너지", "S-OIL", "오일뱅크", "전기차"),
                    requiredPrevMonthSpend = 400_000L,
                    ratePercent = 2.5,
                    monthlyCapAmount = 5_000L,
                    tier2RequiredSpend = 700_000L,
                    tier2RatePercent = 2.5,
                    tier2MonthlyCapAmount = 10_000L,
                    description = "전월 40만↑ 월 5천 원 / 70만↑ 월 1만 원 통합 한도 (관리비 결제액도 전월 실적에 포함!)"
                )
            )
        )
    )
}
