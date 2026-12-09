package com.couplecard.manager.domain.engine

import com.couplecard.manager.data.model.*
import com.couplecard.manager.domain.parser.CardMessageParser
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import kotlin.math.roundToLong

data class EnrichedBenefitItem(
    val card: CardProfile,
    val rule: BenefitRule,
    val satisfiedPrevTier: Int,
    val isCurrentlyActive: Boolean,
    val activeRatePercent: Double,
    val activeMonthlyCap: Long,
    val usedCapThisMonth: Long,
    val remainingCapThisMonth: Long,
    val isCapExhausted: Boolean,
    val estimatedSavingForSample: Long
)

data class CategorizedBenefitSections(
    val noPerformanceNeeded: List<EnrichedBenefitItem>,      // 1. 실적 안 채워도 받는 무실적 혜택 (최상단)
    val list1Satisfied: List<EnrichedBenefitItem>,           // 2. 리스트1 중 전월 실적 달성 완료
    val list1Unsatisfied: List<EnrichedBenefitItem>,         // 3. 리스트1 중 전월 실적 미달성
    val list2Benefits: List<EnrichedBenefitItem>             // 4. 리스트2(실적 미관리 카드)의 조건부 혜택
)

data class MonthlyRebalanceRecommendation(
    val title: String,
    val summary: String,
    val estimatedExtraMonthlyGain: Long,
    val fromCardName: String,
    val toCardName: String,
    val categoryLabel: String
)

data class RebalanceReport(
    val prevYearMonth: String,
    val hasPrevMonthData: Boolean,
    val prevMonthTxCount: Int,
    val recommendations: List<MonthlyRebalanceRecommendation>
)

object BenefitAndRecommendationEngine {

    /**
     * 이번 달 카드별/혜택별 이미 소진한 할인·적립 한도 계산 (추가기능 ③)
     */
    fun computeUsedCapInfo(
        card: CardProfile,
        rule: BenefitRule,
        satisfiedPrevTier: Int,
        currentMonthTxs: List<CardTransaction>
    ): Triple<Long, Long, Boolean> {
        val cardTxs = currentMonthTxs.filter { it.cardId == card.id && !it.isCancelled }

        // 통합 할인한도형 카드(예: 새마을금고 카카오페이 체크 15만->5천, 30만->1만, 50만->1.5만) 우선 확인
        val sharedCap = if (card.sharedMonthlyCapTiers.isNotEmpty() && rule.requiredPrevMonthSpend > 0L) {
            card.sharedMonthlyCapTiers[satisfiedPrevTier] ?: 0L
        } else 0L

        val activeCap = when {
            sharedCap > 0L -> sharedCap
            satisfiedPrevTier >= 3 && rule.tier3MonthlyCapAmount > 0L -> rule.tier3MonthlyCapAmount
            satisfiedPrevTier >= 2 && rule.tier2MonthlyCapAmount > 0L -> rule.tier2MonthlyCapAmount
            else -> rule.monthlyCapAmount
        }

        if (activeCap <= 0L) {
            // 한도 제한 없음 (무제한)
            val used = cardTxs.filter { it.matchedBenefitId == rule.id }.sumOf { it.estimatedBenefitAmount }
            return Triple(0L, used, false)
        }

        val usedAmount = if (sharedCap > 0L) {
            cardTxs.sumOf { it.estimatedBenefitAmount }
        } else {
            cardTxs.filter { it.matchedBenefitId == rule.id }.sumOf { it.estimatedBenefitAmount }
        }

        val exhausted = usedAmount >= activeCap
        return Triple(activeCap, usedAmount, exhausted)
    }

    fun isRuleSatisfied(card: CardProfile, rule: BenefitRule, satisfiedPrevTier: Int): Boolean {
        if (rule.requiredPrevMonthSpend <= 0L) return true
        if (card.tier1Target <= 0L) return true
        return when {
            card.tier3Target > 0L && rule.requiredPrevMonthSpend >= card.tier3Target -> satisfiedPrevTier >= 3
            card.tier2Target > 0L && rule.requiredPrevMonthSpend >= card.tier2Target -> satisfiedPrevTier >= 2
            else -> satisfiedPrevTier >= 1
        }
    }

    fun buildEnrichedBenefit(
        card: CardProfile,
        rule: BenefitRule,
        satisfiedPrevTier: Int,
        currentMonthTxs: List<CardTransaction>,
        samplePaymentAmount: Long = 30_000L
    ): EnrichedBenefitItem {
        val active = isRuleSatisfied(card, rule, satisfiedPrevTier)
        val activeRate = if (satisfiedPrevTier >= 2 && rule.tier2RatePercent > 0.0) {
            rule.tier2RatePercent
        } else {
            rule.ratePercent
        }
        val (cap, used, exhausted) = computeUsedCapInfo(card, rule, satisfiedPrevTier, currentMonthTxs)
        val remaining = if (cap > 0L) (cap - used).coerceAtLeast(0L) else Long.MAX_VALUE

        val rawSaving = if (!active || exhausted) {
            0L
        } else {
            val calc = CardMessageParser.calculateRuleBenefitForTx(rule, samplePaymentAmount, maxOf(satisfiedPrevTier, 1))
            if (cap > 0L) minOf(calc, remaining) else calc
        }

        return EnrichedBenefitItem(
            card = card,
            rule = rule,
            satisfiedPrevTier = satisfiedPrevTier,
            isCurrentlyActive = active,
            activeRatePercent = activeRate,
            activeMonthlyCap = cap,
            usedCapThisMonth = used,
            remainingCapThisMonth = if (cap > 0L) remaining else 0L,
            isCapExhausted = exhausted,
            estimatedSavingForSample = rawSaving
        )
    }

    /**
     * [혜택상세] 요구사항에 맞춘 4단계 섹션 분류
     */
    fun buildBenefitDetailSections(
        cards: List<CardProfile>,
        currentMonthTxs: List<CardTransaction>,
        tierResolver: (CardProfile) -> Int,
        ownerFilter: OwnerFilter
    ): CategorizedBenefitSections {
        val filteredCards = cards.filter {
            when (ownerFilter) {
                OwnerFilter.ALL -> true
                OwnerFilter.DONGHO -> it.owner == CardOwner.DONGHO
                OwnerFilter.HEEJUNG -> it.owner == CardOwner.HEEJUNG
            }
        }.sortedBy { it.sortOrder }

        val noPerf = mutableListOf<EnrichedBenefitItem>()
        val list1Ok = mutableListOf<EnrichedBenefitItem>()
        val list1NotYet = mutableListOf<EnrichedBenefitItem>()
        val list2Items = mutableListOf<EnrichedBenefitItem>()

        // 각 섹션 정렬 시 전월실적 미충족 상태여도 원래 할인율/정액 기준으로 높은 혜택이 먼저 보이도록 계산값 반영
        fun buildForDetailSort(card: CardProfile, rule: BenefitRule, tier: Int): EnrichedBenefitItem {
            val item = buildEnrichedBenefit(card, rule, tier, currentMonthTxs)
            return if (item.estimatedSavingForSample > 0L) item
            else {
                val potentialSaving = CardMessageParser.calculateRuleBenefitForTx(rule, 30_000L, maxOf(tier, 1))
                item.copy(estimatedSavingForSample = potentialSaving)
            }
        }

        for (card in filteredCards) {
            val tier = tierResolver(card)
            for (rule in card.benefits) {
                val item = buildForDetailSort(card, rule, tier)
                when {
                    rule.requiredPrevMonthSpend == 0L -> noPerf += item
                    card.isTargetPerformanceList && item.isCurrentlyActive -> list1Ok += item
                    card.isTargetPerformanceList && !item.isCurrentlyActive -> list1NotYet += item
                    else -> list2Items += item
                }
            }
        }

        val benefitOrderComparator = compareByDescending<EnrichedBenefitItem> { !it.isCapExhausted }
            .thenByDescending { it.estimatedSavingForSample }
            .thenByDescending { it.activeRatePercent }
            .thenByDescending { it.rule.fixedDiscountAmount }

        return CategorizedBenefitSections(
            noPerformanceNeeded = noPerf.sortedWith(benefitOrderComparator),
            list1Satisfied = list1Ok.sortedWith(benefitOrderComparator),
            list1Unsatisfied = list1NotYet.sortedWith(benefitOrderComparator),
            list2Benefits = list2Items.sortedWith(benefitOrderComparator)
        )
    }

    /**
     * [혜택찾기] 상호명 / 업종 태그 / 카카오 로컬 업종 보조 결과에 매칭되며
     * 현재 즉시 혜택을 받을 수 있는(무실적 또는 전월 실적 충족) 혜택들을 할인 금액 순으로 정렬해 반환
     */
    fun searchApplicableBenefits(
        query: String,
        selectedCategory: BenefitCategory?,
        kakaoResolvedCategory: BenefitCategory?,
        isTogetherMode: Boolean,
        deviceOwner: CardOwner,
        cards: List<CardProfile>,
        currentMonthTxs: List<CardTransaction>,
        tierResolver: (CardProfile) -> Int,
        sampleAmount: Long = 30_000L
    ): List<EnrichedBenefitItem> {
        val q = query.trim()
        if (q.isEmpty() && selectedCategory == null) return emptyList()

        val inferredCategory = selectedCategory
            ?: kakaoResolvedCategory?.takeIf { it != BenefitCategory.ALL }
            ?: if (q.isNotEmpty()) CardMessageParser.inferCategory(q) else BenefitCategory.ALL

        val availableCards = if (isTogetherMode) {
            cards
        } else {
            cards.filter { it.owner == deviceOwner }
        }

        val matched = mutableListOf<EnrichedBenefitItem>()

        for (card in availableCards) {
            val tier = tierResolver(card)
            for (rule in card.benefits) {
                val enriched = buildEnrichedBenefit(card, rule, tier, currentMonthTxs, sampleAmount)
                // 요구사항: 실적을 채웠거나, 실적을 안 채워도 받을 수 있는 혜택만 표시
                if (!enriched.isCurrentlyActive) continue

                val keywordHit = q.isNotEmpty() && (
                    rule.keywords.any { kw -> kw.contains(q, ignoreCase = true) || q.contains(kw, ignoreCase = true) } ||
                        rule.title.contains(q, ignoreCase = true) ||
                        card.name.contains(q, ignoreCase = true)
                    )

                val categoryHit = inferredCategory != BenefitCategory.ALL && rule.category == inferredCategory
                val universalFallbackHit = rule.category == BenefitCategory.ALL

                if (keywordHit || categoryHit || universalFallbackHit) {
                    matched += enriched
                }
            }
        }

        // 정렬: 1) 한도 미소진 우선, 2) 특화 혜택(키워드/카테고리 일치) 우선 + 예상 혜택금액 높은 순
        return matched.sortedWith(
            compareByDescending<EnrichedBenefitItem> { !it.isCapExhausted }
                .thenByDescending { item ->
                    val specificBonus = if (item.rule.category != BenefitCategory.ALL) 1 else 0
                    item.estimatedSavingForSample * 10 + specificBonus
                }
                .thenByDescending { it.activeRatePercent }
        )
    }

    /**
     * [카드추천] 사용 2개월 차부터 전월 실제 카드 사용 내역을 시뮬레이션하여
     * 더 유리한 카드 배치나 아깝게 놓친 실적 구간이 있을 때만 선별 추천 (억지 추천 없음)
     */
    fun analyzePreviousMonthRebalancing(
        nowMonth: YearMonth,
        cards: List<CardProfile>,
        allTransactions: List<CardTransaction>
    ): RebalanceReport {
        val prevYm = nowMonth.minusMonths(1).format(DateTimeFormatter.ofPattern("yyyy-MM"))
        val prevTxs = allTransactions.filter { it.yearMonth == prevYm && !it.isCancelled && it.amount > 0L }

        if (prevTxs.isEmpty()) {
            return RebalanceReport(
                prevYearMonth = prevYm,
                hasPrevMonthData = false,
                prevMonthTxCount = 0,
                recommendations = emptyList()
            )
        }

        val cardMap = cards.associateBy { it.id }
        val recommendations = mutableListOf<MonthlyRebalanceRecommendation>()

        // 1. 업종별 더 높은 혜택을 받을 수 있었던 카드 교체 분석 (최소 월 2,000원 이상 차이가 날 때만 추천!)
        data class SwitchBucket(
            val fromCardId: String,
            val toCardId: String,
            val category: BenefitCategory
        )

        val gainByBucket = mutableMapOf<SwitchBucket, Long>()
        val spendByBucket = mutableMapOf<SwitchBucket, Long>()

        for (tx in prevTxs) {
            val usedCard = cardMap[tx.cardId] ?: continue
            if (tx.category == BenefitCategory.ALL) continue

            val actualBenefit = tx.estimatedBenefitAmount

            // 부부 보유 카드 중 해당 업종에서 무실적이거나 목표 리스트1인 카드들과 혜택 비교
            var bestAltCard: CardProfile? = null
            var bestAltBenefit = actualBenefit

            for (candidateCard in cards) {
                if (candidateCard.id == usedCard.id) continue
                if (!candidateCard.isTargetPerformanceList && candidateCard.tier1Target > 0L) continue

                for (rule in candidateCard.benefits) {
                    val catMatch = rule.category == tx.category ||
                        rule.keywords.any { kw -> kw.isNotBlank() && tx.merchant.contains(kw, ignoreCase = true) }
                    if (!catMatch) continue

                    val simulated = CardMessageParser.calculateRuleBenefitForTx(rule, tx.amount, 1)
                    val cappedSim = if (rule.monthlyCapAmount > 0L) minOf(simulated, rule.monthlyCapAmount) else simulated
                    if (cappedSim > bestAltBenefit) {
                        bestAltBenefit = cappedSim
                        bestAltCard = candidateCard
                    }
                }
            }

            if (bestAltCard != null && (bestAltBenefit - actualBenefit) >= 300L) {
                val key = SwitchBucket(usedCard.id, bestAltCard.id, tx.category)
                gainByBucket[key] = (gainByBucket[key] ?: 0L) + (bestAltBenefit - actualBenefit)
                spendByBucket[key] = (spendByBucket[key] ?: 0L) + tx.amount
            }
        }

        gainByBucket.entries
            .filter { it.value >= 2_000L } // 억지 추천 방지: 월 최소 2,000원 이상 실질 이득만 표시
            .sortedByDescending { it.value }
            .take(4)
            .forEach { (bucket, rawGain) ->
                val fromCard = cardMap[bucket.fromCardId] ?: return@forEach
                val toCard = cardMap[bucket.toCardId] ?: return@forEach
                val maxCap = toCard.benefits.filter { it.category == bucket.category }
                    .mapNotNull { it.monthlyCapAmount.takeIf { c -> c > 0L } }
                    .maxOrNull()
                val realisticGain = if (maxCap != null) minOf(rawGain, maxCap) else rawGain
                if (realisticGain < 2_000L) return@forEach

                val movedSpend = spendByBucket[bucket] ?: 0L
                recommendations += MonthlyRebalanceRecommendation(
                    title = "${bucket.category.emoji} ${bucket.category.label} 결제는 [${toCard.name}] 활용 추천",
                    summary = "지난달 [${fromCard.name}]으로 결제한 ${bucket.category.label} 지출(%,d원)을 [${toCard.name}](${toCard.owner.displayName})로 옮기면 월 약 +%,d원의 추가 혜택을 챙길 수 있습니다.".format(
                        movedSpend,
                        realisticGain
                    ),
                    estimatedExtraMonthlyGain = realisticGain,
                    fromCardName = fromCard.name,
                    toCardName = toCard.name,
                    categoryLabel = bucket.category.label
                )
            }

        // 2. 리스트1(실적 채울 카드) 중 아깝게(목표의 65%~99%) 전월 실적을 놓친 카드 리밸런싱 제안
        val targetCards = cards.filter { it.isTargetPerformanceList && it.tier1Target > 0L }
        val nonTargetSpend = prevTxs.filter { tx ->
            val c = cardMap[tx.cardId]
            c != null && (c.tier1Target == 0L || !c.isTargetPerformanceList)
        }.sumOf { it.amount }

        for (tCard in targetCards) {
            val recognized = prevTxs.filter { it.cardId == tCard.id && !it.excludeFromPerformance }.sumOf { it.amount }
            val shortage = tCard.tier1Target - recognized
            if (shortage in 1_000L..(tCard.tier1Target * 0.35).toLong() && nonTargetSpend >= shortage) {
                val expectedUnlockValue = tCard.benefits
                    .filter { it.requiredPrevMonthSpend > 0L }
                    .sumOf { if (it.monthlyCapAmount > 0L) it.monthlyCapAmount / 2 else 10_000L }
                    .coerceAtLeast(5_000L)

                recommendations += MonthlyRebalanceRecommendation(
                    title = "🎯 [${tCard.name}] 실적 아깝게 미달 (부족액 %,d원)".format(shortage),
                    summary = "지난달 [${tCard.name}] 인정 실적이 %,d원으로 1차 목표(%,d원)에 %,d원 부족했습니다. 무실적 체크/서브카드로 쓴 일반 지출 중 일부만 이 카드로 옮기면 이번 달 전체 할인 혜택이 활성화됩니다.".format(
                        recognized,
                        tCard.tier1Target,
                        shortage
                    ),
                    estimatedExtraMonthlyGain = expectedUnlockValue,
                    fromCardName = "무실적/서브카드 지출분",
                    toCardName = tCard.name,
                    categoryLabel = "실적 집중"
                )
            }
        }

        return RebalanceReport(
            prevYearMonth = prevYm,
            hasPrevMonthData = true,
            prevMonthTxCount = prevTxs.size,
            recommendations = recommendations
        )
    }
}
