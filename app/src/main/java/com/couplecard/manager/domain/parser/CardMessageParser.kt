package com.couplecard.manager.domain.parser

import com.couplecard.manager.data.model.*
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID
import kotlin.math.abs
import kotlin.math.roundToLong

data class ParsedMessageResult(
    val card: CardProfile,
    val amount: Long,
    val merchant: String,
    val category: BenefitCategory,
    val timestamp: Long,
    val isCancelled: Boolean,
    val matchedByCustomPattern: Boolean
)

object CardMessageParser {

    private val IGNORE_KEYWORDS = listOf(
        "[광고]", "(광고)", "인증번호", "명세서", "결제예정금액", "출금예정",
        "청구서", "이벤트", "약관", "비밀번호", "로그인", "한도 상향", "마케팅"
    )

    private val PAYMENT_SIGNAL_KEYWORDS = listOf(
        "승인", "결제", "취소", "일시불", "할부", "체크", "사용", "결제완료", "출금"
    )

    private val CANCEL_KEYWORDS = listOf(
        "승인취소", "결제취소", "취소승인", "취소완료", "환불", "취소]"
    )

    // 잔액/누적/한도/포인트 금액을 먼저 제거하기 위한 정규식
    private val NON_PAYMENT_AMOUNT_REGEX = Regex(
        "(잔액|누적|한도|가능액|포인트|캐시백|적립)\\s*[:：]?\\s*[0-9,]+\\s*(원|P|p)?"
    )

    private val AMOUNT_REGEX = Regex("(-?[0-9]{1,3}(?:,[0-9]{3})+|-?[0-9]{3,})\\s*원")
    private val DATE_TIME_REGEX = Regex("(\\d{1,2})/(\\d{1,2})\\s+(\\d{1,2}):(\\d{2})")
    private val FULL_DATE_REGEX = Regex("(20\\d{2})[./-](\\d{1,2})[./-](\\d{1,2})")

    // 카드번호 4자리 식별 추출용 정규식들 ("삼성0331", "KB국민카드8054", "(0331)", "1234-****-****-5678" 등)
    private val ISSUER_PLUS_DIGITS_REGEX = Regex(
        "(?:KB국민카드|KB국민|국민카드|국민|삼성카드|삼성|현대카드|현대|우리카드|우리|하나카드|하나|신한카드|신한|롯데카드|롯데|농협카드|NH농협|NH|비씨카드|비씨|BC|새마을금고|MG체크|MG|토스뱅크|토스|iM뱅크|대구은행|트래블로그)\\s*[:\\-(\\[]?\\s*(\\d{4})(?!\\d)"
    )
    private val PAREN_OR_MASKED_DIGITS_REGEX = Regex(
        "(?:\\((\\d{4})\\)|카드(?:번호)?\\s*[:：]?\\s*(?:[0-9*]{4}[-\\s]?){0,3}(\\d{4})|(\\d{4})\\s*[-\\s]?\\*{3,4})"
    )
    private val FOUR_DIGITS_ONLY_REGEX = Regex("(?<!\\d)\\d{4}(?!\\d)")

    // 앱 패키지명 -> 카드사/페이 힌트 매핑 (푸시 알림 수집 시 활용)
    private val PACKAGE_ISSUER_HINTS = mapOf(
        "com.kbcard.cxh.appcard" to "KB국민",
        "com.kbstar.kbbank" to "KB국민",
        "kr.co.samsungcard.mpocket" to "삼성카드",
        "com.hyundaicard.appcard" to "현대카드",
        "viva.republica.toss" to "토스뱅크",
        "kr.co.dgb.dgbm" to "iM뱅크",
        "com.dgb.imshop" to "대구로페이",
        "kr.co.hanamembers.hmscustomer" to "트래블로그",
        "com.hanaskcard.paycla" to "하나카드",
        "com.wooricard.smartapp" to "우리카드",
        "com.nhn.android.search" to "네이버페이",
        "com.naverfin.payapp" to "네이버페이",
        "kr.co.kfcc.mgsmartnoti" to "새마을금고",
        "com.kakaopay.app" to "카카오페이"
    )

    /**
     * 메시지 본문에서 날짜/시간/금액을 제외한 카드번호 식별 4자리 숫자들을 추출 (예: "0331", "8054", "7202", "0477")
     */
    fun extractCardDigitTokens(rawText: String): List<String> {
        val cleaned = rawText
            .replace(FULL_DATE_REGEX, " ")
            .replace(DATE_TIME_REGEX, " ")
            .replace(Regex("\\d{1,2}:\\d{2}(?::\\d{2})?"), " ")
            .replace(AMOUNT_REGEX, " ")
            .replace(NON_PAYMENT_AMOUNT_REGEX, " ")

        val found = LinkedHashSet<String>()
        ISSUER_PLUS_DIGITS_REGEX.findAll(cleaned).forEach { m ->
            m.groupValues[1].takeIf { it.length == 4 }?.let { found.add(it) }
        }
        PAREN_OR_MASKED_DIGITS_REGEX.findAll(cleaned).forEach { m ->
            for (idx in 1 until m.groupValues.size) {
                val g = m.groupValues[idx]
                if (g.length == 4) found.add(g)
            }
        }
        return found.toList()
    }

    /**
     * 메시지에서 [카드사+4자리] 조합 문자열까지 추출 (예: "삼성0331", "KB국민카드8054")
     */
    fun extractIssuerDigitPhrases(rawText: String): List<String> {
        val cleaned = rawText
            .replace(FULL_DATE_REGEX, " ")
            .replace(DATE_TIME_REGEX, " ")
            .replace(AMOUNT_REGEX, " ")
        return ISSUER_PLUS_DIGITS_REGEX.findAll(cleaned)
            .map { it.value.trim() }
            .distinct()
            .toList()
    }

    private fun extractDigitsFromKeywords(keywords: List<String>): Set<String> {
        return keywords.flatMap { kw ->
            FOUR_DIGITS_ONLY_REGEX.findAll(kw).map { it.value }
        }.toSet()
    }

    private fun getCardDeclaredDigits(card: CardProfile, patterns: List<CustomMessagePattern>): Set<String> {
        val set = LinkedHashSet<String>()
        if (card.cardNumberDigits.length == 4) set.add(card.cardNumberDigits)
        set.addAll(extractDigitsFromKeywords(card.smsMatchKeywords))
        patterns.filter { it.cardId == card.id }.forEach { pat ->
            set.addAll(extractDigitsFromKeywords(pat.mustContainKeywords))
        }
        return set
    }

    fun parsePaymentMessage(
        rawText: String,
        senderOrPackage: String = "",
        receivedAtMillis: Long = System.currentTimeMillis(),
        deviceOwner: CardOwner,
        cards: List<CardProfile>,
        customPatterns: List<CustomMessagePattern>,
        forcedCardId: String? = null,
        onlyDeviceOwnerBuiltIn: Boolean = true
    ): ParsedMessageResult? {
        val text = rawText.trim()
        if (text.length < 6) return null

        // 강제 지정(복붙 수동 인식)이 아닐 경우 광고/비결제 알림 필터링
        if (forcedCardId == null) {
            if (IGNORE_KEYWORDS.any { text.contains(it, ignoreCase = true) }) return null
            val hasSignal = PAYMENT_SIGNAL_KEYWORDS.any { text.contains(it) }
            if (!hasSignal || !text.contains("원")) return null
        }

        val isCancelled = CANCEL_KEYWORDS.any { text.contains(it) } ||
            (text.contains("취소") && !text.contains("취소불가"))

        // 1. 금액 추출 (누적/잔액 숫자 제외 후 첫 결제 금액 추출)
        val cleanedForAmount = NON_PAYMENT_AMOUNT_REGEX.replace(text, " ")
        val amountMatch = AMOUNT_REGEX.find(cleanedForAmount) ?: AMOUNT_REGEX.find(text) ?: return null
        val rawAmount = amountMatch.groupValues[1].replace(",", "").toLongOrNull() ?: return null
        val amount = abs(rawAmount)
        if (amount <= 0L) return null

        // 2. 카드 매칭 (강제 선택 > 사용자 등록 복붙 패턴 > 내 기기 소유자 카드사 매칭)
        var matchedCustomPattern: CustomMessagePattern? = null
        val combinedContext = "$senderOrPackage ${PACKAGE_ISSUER_HINTS[senderOrPackage].orEmpty()} $text"
        val msgDigits = extractCardDigitTokens(text)
        val cardMap = cards.associateBy { it.id }

        val matchedCard: CardProfile = when {
            forcedCardId != null -> cardMap[forcedCardId]
            else -> {
                val orderedPatterns = customPatterns.filter { it.owner == deviceOwner } +
                    customPatterns.filter { it.owner != deviceOwner }

                matchedCustomPattern = orderedPatterns.firstOrNull { pattern ->
                    val targetCard = cardMap[pattern.cardId] ?: return@firstOrNull false
                    val allKeywordsMatch = pattern.mustContainKeywords.isNotEmpty() &&
                        pattern.mustContainKeywords.all { kw ->
                            combinedContext.contains(kw, ignoreCase = true)
                        }
                    if (!allKeywordsMatch) return@firstOrNull false

                    // 메시지에 카드번호 4자리(예: 7202)가 있는데, 카드/패턴이 다른 4자리(예: 0331)이거나 4자리 지정이 없으면 충돌 방지!
                    if (msgDigits.isNotEmpty()) {
                        val patDigits = extractDigitsFromKeywords(pattern.mustContainKeywords) +
                            targetCard.cardNumberDigits.takeIf { it.length == 4 }.let { if (it != null) setOf(it) else emptySet() }
                        if (patDigits.isNotEmpty()) {
                            return@firstOrNull patDigits.any { it in msgDigits }
                        } else {
                            // 동일 카드사에 4자리 식별을 쓰는 카드/패턴이 등록돼 있다면, 4자리 없는 패턴으로 가로채지 못하게 차단
                            val sameIssuerUsesDigits = cards.any { c ->
                                isSameIssuerFamily(c.issuer, targetCard.issuer) &&
                                    getCardDeclaredDigits(c, customPatterns).isNotEmpty()
                            }
                            if (sameIssuerUsesDigits) return@firstOrNull false
                        }
                    }
                    true
                }

                if (matchedCustomPattern != null) {
                    cardMap[matchedCustomPattern.cardId]
                } else {
                    matchCardByBuiltInRules(
                        combinedText = combinedContext,
                        msgDigits = msgDigits,
                        deviceOwner = deviceOwner,
                        cards = cards,
                        customPatterns = customPatterns,
                        onlyDeviceOwnerBuiltIn = onlyDeviceOwnerBuiltIn
                    )
                }
            }
        } ?: return null

        // 3. 시각 추출
        val timestamp = extractTimestamp(text, receivedAtMillis)

        // 4. 가맹점명 추출
        val merchant = extractMerchantName(
            rawText = text,
            card = matchedCard,
            hintLineIndex = matchedCustomPattern?.merchantLineIndex
        )

        // 5. 업종 카테고리 추론
        val category = inferCategory(merchant, matchedCard)

        return ParsedMessageResult(
            card = matchedCard,
            amount = amount,
            merchant = merchant,
            category = category,
            timestamp = timestamp,
            isCancelled = isCancelled,
            matchedByCustomPattern = matchedCustomPattern != null
        )
    }

    private fun isSameIssuerFamily(a: String, b: String): Boolean {
        if (a.isBlank() || b.isBlank()) return false
        val na = normalizeIssuer(a)
        val nb = normalizeIssuer(b)
        return na == nb
    }

    private fun normalizeIssuer(issuer: String): String = when {
        issuer.contains("국민") || issuer.contains("KB", ignoreCase = true) -> "KB"
        issuer.contains("삼성") -> "SAMSUNG"
        issuer.contains("현대") -> "HYUNDAI"
        issuer.contains("우리") -> "WOORI"
        issuer.contains("하나") || issuer.contains("트래블로그") -> "HANA"
        issuer.contains("신한") -> "SHINHAN"
        issuer.contains("롯데") -> "LOTTE"
        issuer.contains("농협") || issuer.contains("NH", ignoreCase = true) -> "NH"
        issuer.contains("새마을") || issuer.contains("MG", ignoreCase = true) -> "MG"
        issuer.contains("토스") -> "TOSS"
        issuer.contains("대구로") -> "DAEGURO"
        issuer.contains("iM", ignoreCase = true) || issuer.contains("대구") || issuer.contains("BC", ignoreCase = true) -> "IM_BC"
        else -> issuer.uppercase()
    }

    private fun matchCardByBuiltInRules(
        combinedText: String,
        msgDigits: List<String>,
        deviceOwner: CardOwner,
        cards: List<CardProfile>,
        customPatterns: List<CustomMessagePattern>,
        onlyDeviceOwnerBuiltIn: Boolean
    ): CardProfile? {
        val ownerCards = cards.filter { it.owner == deviceOwner }
        findBestCardInPool(combinedText, msgDigits, ownerCards, cards, customPatterns)?.let { return it }

        if (onlyDeviceOwnerBuiltIn) return null

        val otherCards = cards.filter { it.owner != deviceOwner }
        return findBestCardInPool(combinedText, msgDigits, otherCards, cards, customPatterns)
    }

    private fun findBestCardInPool(
        text: String,
        msgDigits: List<String>,
        pool: List<CardProfile>,
        allCards: List<CardProfile>,
        customPatterns: List<CustomMessagePattern>
    ): CardProfile? {
        if (pool.isEmpty()) return null

        var bestCard: CardProfile? = null
        var bestScore = 0

        for (card in pool) {
            val cardDigits = getCardDeclaredDigits(card, customPatterns)

            // 메시지에 카드번호 4자리(예: 7202, 0477)가 포함된 경우 엄격한 4자리 구분 적용!
            if (msgDigits.isNotEmpty()) {
                if (cardDigits.isNotEmpty()) {
                    // 이 카드에 4자리가 등록돼 있는데 메시지 번호와 다르면 절대 매칭 금지!
                    if (cardDigits.none { it in msgDigits }) continue
                } else {
                    // 이 카드에는 4자리가 없더라도, 같은 카드사의 다른 카드나 커스텀 패턴에 4자리가 등록돼 있다면
                    // 미등록 번호(예: 삼성7202, KB국민카드0477)가 일반 카드사명으로 새어 들어오지 않게 차단!
                    val issuerUsesDigitsAnywhere = allCards.any { other ->
                        isSameIssuerFamily(other.issuer, card.issuer) &&
                            getCardDeclaredDigits(other, customPatterns).isNotEmpty()
                    }
                    if (issuerUsesDigitsAnywhere) continue
                }
            } else if (card.cardNumberDigits.length == 4) {
                // 카드에 4자리 식별자가 있는데 메시지에 숫자가 전혀 없으면 모호하므로 건너뜀
                continue
            }

            var score = 0
            if (cardDigits.isNotEmpty() && cardDigits.any { it in msgDigits }) {
                score += 25 // 카드번호 4자리 일치 시 최우선 가중치
            }
            if (text.contains(card.name, ignoreCase = true)) score += 10
            for (kw in card.smsMatchKeywords) {
                if (kw.isNotBlank() && text.contains(kw, ignoreCase = true)) {
                    score += if (kw.length >= 4) 4 else 2
                }
            }
            if (card.issuer.isNotBlank() && text.contains(card.issuer, ignoreCase = true)) {
                score += 3
            }
            if (score > bestScore) {
                bestScore = score
                bestCard = card
            }
        }
        return if (bestScore > 0) bestCard else null
    }

    fun inferCategory(merchant: String, card: CardProfile? = null): BenefitCategory {
        val m = merchant.uppercase()
        card?.benefits?.forEach { rule ->
            if (rule.category != BenefitCategory.ALL &&
                rule.keywords.any { kw -> kw.isNotBlank() && m.contains(kw.uppercase()) }
            ) {
                return rule.category
            }
        }
        val priorityOrder = listOf(
            BenefitCategory.COSTCO,
            BenefitCategory.COUPANG,
            BenefitCategory.FUEL,
            BenefitCategory.AUTO,
            BenefitCategory.TELECOM_APT,
            BenefitCategory.DEPARTMENT,
            BenefitCategory.MART,
            BenefitCategory.CONVENIENCE,
            BenefitCategory.CAFE,
            BenefitCategory.TRANSIT,
            BenefitCategory.CULTURE,
            BenefitCategory.MEDICAL_EDU,
            BenefitCategory.ONLINE,
            BenefitCategory.TRAVEL,
            BenefitCategory.DINING
        )
        for (cat in priorityOrder) {
            if (cat.defaultKeywords.any { kw -> m.contains(kw.uppercase()) }) {
                return cat
            }
        }
        return BenefitCategory.ALL
    }

    private fun extractTimestamp(text: String, fallbackMillis: Long): Long {
        val zone = ZoneId.systemDefault()
        val fallbackDateTime = Instant.ofEpochMilli(fallbackMillis).atZone(zone).toLocalDateTime()

        FULL_DATE_REGEX.find(text)?.let { m ->
            val y = m.groupValues[1].toIntOrNull()
            val mo = m.groupValues[2].toIntOrNull()
            val d = m.groupValues[3].toIntOrNull()
            if (y != null && mo in 1..12 && d in 1..31) {
                return runCatching {
                    LocalDate.of(y, mo!!, d!!).atTime(fallbackDateTime.toLocalTime())
                        .atZone(zone).toInstant().toEpochMilli()
                }.getOrDefault(fallbackMillis)
            }
        }

        DATE_TIME_REGEX.find(text)?.let { m ->
            val mo = m.groupValues[1].toIntOrNull()
            val d = m.groupValues[2].toIntOrNull()
            val h = m.groupValues[3].toIntOrNull()
            val min = m.groupValues[4].toIntOrNull()
            if (mo in 1..12 && d in 1..31 && h in 0..23 && min in 0..59) {
                return runCatching {
                    LocalDateTime.of(fallbackDateTime.year, mo!!, d!!, h!!, min!!)
                        .atZone(zone).toInstant().toEpochMilli()
                }.getOrDefault(fallbackMillis)
            }
        }
        return fallbackMillis
    }

    private fun extractMerchantName(
        rawText: String,
        card: CardProfile,
        hintLineIndex: Int?
    ): String {
        val lines = rawText.lines()
            .map { it.trim() }
            .filter { it.isNotBlank() }

        if (hintLineIndex != null && hintLineIndex in lines.indices) {
            val cleanedHint = cleanMerchantToken(lines[hintLineIndex], card)
            if (cleanedHint.length >= 2) return cleanedHint
        }

        val noiseLineRegex = Regex(
            "^(\\[Web발신\\]|\\[국외발신\\]|잔액.*|누적.*|가능액.*|할부.*|일시불)$",
            RegexOption.IGNORE_CASE
        )

        val candidates = mutableListOf<String>()
        for (line in lines) {
            if (noiseLineRegex.matches(line)) continue
            val cleaned = cleanMerchantToken(line, card)
            if (cleaned.length >= 2) {
                candidates.add(cleaned)
            }
        }

        return candidates.maxByOrNull { scoreMerchantCandidate(it) }
            ?.take(28)
            ?: "${card.issuer} 가맹점"
    }

    private fun cleanMerchantToken(line: String, card: CardProfile): String {
        var s = line
        s = s.replace(Regex("\\[[^\\]]*\\]"), " ")
        s = s.replace(FULL_DATE_REGEX, " ")
        s = s.replace(DATE_TIME_REGEX, " ")
        s = s.replace(NON_PAYMENT_AMOUNT_REGEX, " ")
        s = s.replace(AMOUNT_REGEX, " ")
        s = s.replace(ISSUER_PLUS_DIGITS_REGEX, " ")
        s = s.replace(Regex("[0-9*]{3,4}-[0-9*]{2,4}-[0-9*]{2,4}|\\([0-9*]{3,4}\\)"), " ")
        val removeWords = listOf(
            "Web발신", "오동호님", "이희정님", "오동호 님", "이희정 님", "고객님",
            "체크승인", "신용승인", "승인취소", "결제취소", "결제완료", "승인", "일시불",
            "개월", "할부", "체크카드", "신용카드", "출금", "사용",
            card.name, "${card.issuer}카드", card.issuer, card.cardNumberDigits
        ) + card.smsMatchKeywords
        for (w in removeWords) {
            if (w.isNotBlank()) {
                s = s.replace(w, " ", ignoreCase = true)
            }
        }
        return s.replace(Regex("\\s+"), " ").trim(' ', '-', ':', '/', '(', ')')
    }

    private fun scoreMerchantCandidate(candidate: String): Int {
        var score = candidate.length
        if (candidate.any { it in '가'..'힣' || it.isLetter() }) score += 10
        if (candidate.contains("잔액") || candidate.contains("누적")) score -= 20
        return score
    }

    /**
     * 샘플 메시지에서 자동 인식 키워드(카드사+4자리 번호 우선 추출!)와 가맹점 줄 위치 추출
     */
    fun suggestKeywordsFromSample(sampleMessage: String, card: CardProfile): List<String> {
        val issuerDigitPhrases = extractIssuerDigitPhrases(sampleMessage)
        val digits = extractCardDigitTokens(sampleMessage)
        val bracket = Regex("\\[([^\\]]+)\\]").findAll(sampleMessage)
            .map { it.groupValues[1].trim() }
            .filter { !it.equals("Web발신", ignoreCase = true) && !it.equals("국외발신", ignoreCase = true) }
            .toList()

        return when {
            issuerDigitPhrases.isNotEmpty() -> issuerDigitPhrases.take(2)
            digits.isNotEmpty() -> {
                val header = bracket.firstOrNull() ?: card.issuer
                listOf(header, digits.first()).distinct().filter { it.isNotBlank() }
            }
            bracket.isNotEmpty() -> bracket.take(2)
            card.cardNumberDigits.length == 4 -> listOf(card.issuer, card.cardNumberDigits).filter { it.isNotBlank() }
            else -> listOf(card.issuer).filter { it.isNotBlank() }
        }
    }

    fun buildCustomPatternFromSample(
        sampleMessage: String,
        card: CardProfile,
        customKeywordInput: String
    ): CustomMessagePattern {
        val keywords = if (customKeywordInput.isNotBlank()) {
            customKeywordInput.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        } else {
            suggestKeywordsFromSample(sampleMessage, card)
        }

        val lines = sampleMessage.lines().map { it.trim() }.filter { it.isNotBlank() }
        val bestLineIdx = lines.indices.maxByOrNull { idx ->
            val cleaned = cleanMerchantToken(lines[idx], card)
            if (cleaned.isEmpty()) -100 else scoreMerchantCandidate(cleaned)
        }

        return CustomMessagePattern(
            id = UUID.randomUUID().toString(),
            cardId = card.id,
            owner = card.owner,
            patternName = "${card.name} 맞춤 패턴",
            mustContainKeywords = keywords,
            sampleMessage = sampleMessage.trim(),
            merchantLineIndex = bestLineIdx
        )
    }

    /**
     * 파싱 결과를 실제 거래 데이터(실적 제외 여부 + 예상 할인액 포함)로 변환
     */
    fun toTransaction(
        parsed: ParsedMessageResult,
        rawMessage: String,
        source: String,
        prevMonthSatisfiedTier: Int
    ): CardTransaction {
        val zone = ZoneId.systemDefault()
        val dt = Instant.ofEpochMilli(parsed.timestamp).atZone(zone)
        val ym = dt.format(DateTimeFormatter.ofPattern("yyyy-MM"))

        val matchedRule = findMatchingBenefitForTx(
            card = parsed.card,
            merchant = parsed.merchant,
            category = parsed.category,
            amount = parsed.amount,
            satisfiedTier = prevMonthSatisfiedTier
        )

        val estimatedBenefit = if (parsed.isCancelled || matchedRule == null) {
            0L
        } else {
            calculateRuleBenefitForTx(matchedRule, parsed.amount, prevMonthSatisfiedTier)
        }

        val autoExcludedByKeyword = parsed.card.autoExcludeKeywords.any { kw ->
            parsed.merchant.contains(kw, ignoreCase = true)
        }
        val excludedByBenefitRule = matchedRule?.excludesFromPerformanceWhenApplied == true && estimatedBenefit > 0L

        return CardTransaction(
            id = UUID.randomUUID().toString(),
            cardId = parsed.card.id,
            owner = parsed.card.owner,
            amount = parsed.amount,
            merchant = parsed.merchant,
            category = parsed.category,
            timestamp = parsed.timestamp,
            yearMonth = ym,
            year = dt.year,
            excludeFromPerformance = autoExcludedByKeyword || excludedByBenefitRule,
            estimatedBenefitAmount = estimatedBenefit,
            matchedBenefitId = matchedRule?.id,
            rawMessage = rawMessage,
            source = source,
            isCancelled = parsed.isCancelled
        )
    }

    private fun findMatchingBenefitForTx(
        card: CardProfile,
        merchant: String,
        category: BenefitCategory,
        amount: Long,
        satisfiedTier: Int
    ): BenefitRule? {
        val eligibleRules = card.benefits.filter { rule ->
            val tierOk = when {
                rule.requiredPrevMonthSpend == 0L -> true
                card.tier1Target == 0L -> true
                rule.requiredPrevMonthSpend <= card.tier1Target -> satisfiedTier >= 1
                card.tier2Target > 0L && rule.requiredPrevMonthSpend <= card.tier2Target -> satisfiedTier >= 2
                else -> satisfiedTier >= 1
            }
            val minPayOk = amount >= rule.minPaymentPerTx
            val merchantMatch = rule.category == category ||
                rule.keywords.any { kw -> kw.isNotBlank() && merchant.contains(kw, ignoreCase = true) } ||
                rule.category == BenefitCategory.ALL
            tierOk && minPayOk && merchantMatch
        }

        return eligibleRules.maxByOrNull { rule ->
            val specificityBonus = if (rule.category == BenefitCategory.ALL) 0L else 100_000L
            specificityBonus + calculateRuleBenefitForTx(rule, amount, satisfiedTier)
        }
    }

    fun calculateRuleBenefitForTx(rule: BenefitRule, amount: Long, satisfiedTier: Int): Long {
        if (amount < rule.minPaymentPerTx) return 0L
        if (rule.fixedDiscountAmount > 0L && rule.ratePercent == 0.0) {
            return rule.fixedDiscountAmount
        }
        val activeRate = if (satisfiedTier >= 2 && rule.tier2RatePercent > 0.0) {
            rule.tier2RatePercent
        } else {
            rule.ratePercent
        }
        val rateValue = (amount * (activeRate / 100.0)).roundToLong()
        return if (rule.fixedDiscountAmount > 0L) maxOf(rateValue, rule.fixedDiscountAmount) else rateValue
    }

    /**
     * 여러 개의 결제 문자를 한 번에 복사·붙여넣기 한 경우 개별 메시지 블록으로 분리
     */
    fun splitIntoCandidateMessages(rawBatch: String): List<String> {
        val normalized = rawBatch.replace("\r\n", "\n").trim()
        if (normalized.isEmpty()) return emptyList()

        val blankSeparated = normalized.split(Regex("\\n\\s*\\n+|\\n-{3,}\\n"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        if (blankSeparated.size > 1) return blankSeparated

        val lines = normalized.lines()
        val blocks = mutableListOf<StringBuilder>()
        val headerRegex = Regex("^\\[(Web발신|국외발신|KB국민|국민카드|삼성카드|현대카드|우리카드|하나카드|토스뱅크|새마을금고|대구로페이|네이버페이|카카오페이|iM뱅크|BC).*\\]")

        for (line in lines) {
            val trimmed = line.trim()
            if (trimmed.isEmpty()) continue
            val isNewHeader = headerRegex.containsMatchIn(trimmed) &&
                blocks.isNotEmpty() &&
                blocks.last().toString().contains("원")
            if (isNewHeader || blocks.isEmpty()) {
                blocks.add(StringBuilder(trimmed))
            } else {
                blocks.last().append("\n").append(trimmed)
            }
        }
        return blocks.map { it.toString().trim() }.filter { it.isNotEmpty() }
    }

    /**
     * 중복 결제 판별:
     * 1) 동일 원문 메시지 & 1분 이내
     * 2) 삼성페이 + 카드사 문자 동시 수신 대비: 동일 소유자 & 동일 금액 & 동일 취소여부 & 3분 이내
     */
    fun isDuplicate(candidate: CardTransaction, existing: List<CardTransaction>): Boolean {
        return existing.any { tx ->
            val sameAmountAndCancel = tx.amount == candidate.amount && tx.isCancelled == candidate.isCancelled
            if (!sameAmountAndCancel) return@any false

            val timeDiff = abs(tx.timestamp - candidate.timestamp)
            val exactRawSame = tx.rawMessage.isNotBlank() &&
                tx.rawMessage == candidate.rawMessage &&
                timeDiff <= 60_000L

            val crossChannelSame = tx.owner == candidate.owner &&
                (tx.cardId == candidate.cardId || tx.source != candidate.source) &&
                timeDiff <= 180_000L

            exactRawSame || crossChannelSame
        }
    }
}
