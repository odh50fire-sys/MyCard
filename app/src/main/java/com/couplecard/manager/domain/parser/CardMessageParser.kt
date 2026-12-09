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

    fun parsePaymentMessage(
        rawText: String,
        senderOrPackage: String = "",
        receivedAtMillis: Long = System.currentTimeMillis(),
        deviceOwner: CardOwner,
        cards: List<CardProfile>,
        customPatterns: List<CustomMessagePattern>,
        forcedCardId: String? = null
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

        // 2. 카드 매칭 (강제 선택 > 사용자 등록 복붙 패턴 > 내 기기 소유자 카드사 매칭 > 전체 카드 매칭)
        var matchedCustomPattern: CustomMessagePattern? = null
        val combinedContext = "$senderOrPackage ${PACKAGE_ISSUER_HINTS[senderOrPackage].orEmpty()} $text"

        val matchedCard: CardProfile = when {
            forcedCardId != null -> cards.find { it.id == forcedCardId }
            else -> {
                val ownerPatterns = customPatterns.filter { it.owner == deviceOwner } +
                    customPatterns.filter { it.owner != deviceOwner }
                matchedCustomPattern = ownerPatterns.firstOrNull { pattern ->
                    pattern.mustContainKeywords.isNotEmpty() &&
                        pattern.mustContainKeywords.all { kw ->
                            combinedContext.contains(kw, ignoreCase = true)
                        }
                }
                if (matchedCustomPattern != null) {
                    cards.find { it.id == matchedCustomPattern.cardId }
                } else {
                    matchCardByBuiltInRules(combinedContext, deviceOwner, cards)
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

    private fun matchCardByBuiltInRules(
        combinedText: String,
        deviceOwner: CardOwner,
        cards: List<CardProfile>
    ): CardProfile? {
        val ownerCards = cards.filter { it.owner == deviceOwner }
        val otherCards = cards.filter { it.owner != deviceOwner }

        // 소유자 본인의 카드부터 우선 매칭 (KB국민·삼성카드 부부 중복 완벽 분리)
        findBestCardInPool(combinedText, ownerCards)?.let { return it }
        return findBestCardInPool(combinedText, otherCards)
    }

    private fun findBestCardInPool(text: String, pool: List<CardProfile>): CardProfile? {
        if (pool.isEmpty()) return null

        // 구체적인 상품/페이 키워드 먼저 검사 후 카드사 일반 키워드 검사
        var bestCard: CardProfile? = null
        var bestScore = 0

        for (card in pool) {
            var score = 0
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
        // 카드 자체 혜택 키워드에 직접 걸리면 해당 카테고리를 우선 부여
        card?.benefits?.forEach { rule ->
            if (rule.category != BenefitCategory.ALL &&
                rule.keywords.any { kw -> kw.isNotBlank() && m.contains(kw.uppercase()) }
            ) {
                return rule.category
            }
        }
        // 공통 업종 사전 매칭 (코스트코·쿠팡·주유 등 특화 업종 먼저 체크)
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
        s = s.replace(Regex("[0-9*]{3,4}-[0-9*]{2,4}-[0-9*]{2,4}|\\([0-9*]{3,4}\\)"), " ")
        val removeWords = listOf(
            "Web발신", "오동호님", "이희정님", "오동호 님", "이희정 님", "고객님",
            "체크승인", "신용승인", "승인취소", "결제취소", "결제완료", "승인", "일시불",
            "개월", "할부", "체크카드", "신용카드", "출금", "사용",
            card.name, "${card.issuer}카드", card.issuer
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
     * 사용자가 복사·붙여넣기 한 샘플 메시지로부터 자동 인식 키워드와 가맹점 줄 위치를 추출해 패턴 생성
     */
    fun buildCustomPatternFromSample(
        sampleMessage: String,
        card: CardProfile,
        customKeywordInput: String
    ): CustomMessagePattern {
        val keywords = if (customKeywordInput.isNotBlank()) {
            customKeywordInput.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        } else {
            // 메시지 내 [대괄호] 헤더나 첫 줄 카드사 키워드를 자동 추출
            val bracket = Regex("\\[([^\\]]+)\\]").findAll(sampleMessage)
                .map { it.groupValues[1].trim() }
                .filter { !it.equals("Web발신", ignoreCase = true) }
                .toList()
            if (bracket.isNotEmpty()) bracket.take(2)
            else listOf(card.issuer)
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
     * 사용자가 여러 개의 결제 문자를 한 번에 복사·붙여넣기 한 경우 개별 메시지 블록으로 분리
     * - 빈 줄 1개 이상 또는 "---" 구분선, 혹은 두 번째 이후 등장하는 [Web발신] / [카드사] 헤더 기준으로 분리
     */
    fun splitIntoCandidateMessages(rawBatch: String): List<String> {
        val normalized = rawBatch.replace("\r\n", "\n").trim()
        if (normalized.isEmpty()) return emptyList()

        // 1. 빈 줄이나 --- 구분선이 있으면 우선 블록 분리
        val blankSeparated = normalized.split(Regex("\\n\\s*\\n+|\\n-{3,}\\n"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        if (blankSeparated.size > 1) return blankSeparated

        // 2. 빈 줄 없이 이어 붙여넣은 경우 [Web발신] 또는 [OO카드] 패턴이 반복되면 분리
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
