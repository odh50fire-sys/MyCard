package com.couplecard.manager.domain.engine

import com.couplecard.manager.data.model.*
import java.time.Instant
import java.time.ZoneId
import kotlin.math.roundToLong

data class PersonTaxResult(
    val title: String,
    val annualSalary: Long,
    val threshold25Percent: Long,
    val basicDeductionCap: Long,
    val creditSpend: Long,
    val checkAndPrepaidSpend: Long,
    val totalSpend: Long,
    val remainingToThreshold: Long,
    val currentDeduction: Long,
    val remainingDeductionCap: Long,
    val additionalCheckNeededForMax: Long,
    val additionalCreditNeededForMax: Long,
    val marginalTaxRatePercent: Double,
    val estimatedTaxRefund: Long,
    val maxPossibleTaxRefund: Long,
    val excludedPostRetireSpend: Long = 0L
)

data class CoupleTaxReport(
    val year: Int,
    val mode: TaxFilingMode,
    val primaryResult: PersonTaxResult,
    val spouseResult: PersonTaxResult?,
    val totalEstimatedRefund: Long,
    val totalPotentialAdditionalRefund: Long,
    val strategyAdvice: List<String>
)

object TaxDeductionEngine {

    fun calculateBasicCap(annualSalary: Long): Long = when {
        annualSalary <= 70_000_000L -> 3_000_000L
        annualSalary <= 120_000_000L -> 2_500_000L
        else -> 2_000_000L
    }

    /**
     * 총급여 기반 일반적인 근로소득 과세표준 구간별 실질 한계세율(지방소득세 10% 포함) 추정
     */
    fun estimateMarginalTaxRatePercent(annualSalary: Long): Double = when {
        annualSalary <= 14_000_000L -> 0.0
        annualSalary <= 26_000_000L -> 6.6
        annualSalary <= 78_000_000L -> 16.5
        annualSalary <= 125_000_000L -> 26.4
        annualSalary <= 200_000_000L -> 38.5
        else -> 41.8
    }

    fun analyzeYearEndTax(
        year: Int,
        cards: List<CardProfile>,
        transactions: List<CardTransaction>,
        settings: TaxSettings
    ): CoupleTaxReport {
        val cardMap = cards.associateBy { it.id }
        val yearTxs = transactions.filter { it.year == year }

        fun sumByType(txPool: List<CardTransaction>, isCredit: Boolean): Long {
            return txPool.filter { tx ->
                val cType = cardMap[tx.cardId]?.cardType ?: CardType.CREDIT
                if (isCredit) cType == CardType.CREDIT else cType != CardType.CREDIT
            }.sumOf { if (it.isCancelled) -it.amount else it.amount }.coerceAtLeast(0L)
        }

        val donghoTxs = yearTxs.filter { it.owner == CardOwner.DONGHO }
        val heejungTxs = yearTxs.filter { it.owner == CardOwner.HEEJUNG }

        return when (settings.mode) {
            TaxFilingMode.DUAL_INCOME -> {
                val donghoRes = computeSinglePerson(
                    title = "오동호 님 (본인 정산)",
                    annualSalary = settings.donghoAnnualSalary,
                    creditSpend = sumByType(donghoTxs, true),
                    checkSpend = sumByType(donghoTxs, false) + settings.donghoExtraCashReceipt,
                    customRate = settings.donghoCustomTaxRatePercent
                )
                val heejungRes = computeSinglePerson(
                    title = "이희정 님 (본인 정산)",
                    annualSalary = settings.heejungAnnualSalary,
                    creditSpend = sumByType(heejungTxs, true),
                    checkSpend = sumByType(heejungTxs, false) + settings.heejungExtraCashReceipt,
                    customRate = settings.heejungCustomTaxRatePercent
                )

                val advice = buildDualIncomeAdvice(donghoRes, heejungRes)
                val totalRefund = donghoRes.estimatedTaxRefund + heejungRes.estimatedTaxRefund
                val maxRefund = donghoRes.maxPossibleTaxRefund + heejungRes.maxPossibleTaxRefund

                CoupleTaxReport(
                    year = year,
                    mode = settings.mode,
                    primaryResult = donghoRes,
                    spouseResult = heejungRes,
                    totalEstimatedRefund = totalRefund,
                    totalPotentialAdditionalRefund = (maxRefund - totalRefund).coerceAtLeast(0L),
                    strategyAdvice = advice
                )
            }

            TaxFilingMode.SPOUSE_MIDYEAR_RETIRE -> {
                val zone = ZoneId.systemDefault()
                val retireMonth = settings.retirementMonth.coerceIn(1, 12)
                val heejungWorkingTxs = heejungTxs.filter { tx ->
                    Instant.ofEpochMilli(tx.timestamp).atZone(zone).monthValue <= retireMonth
                }
                val heejungPostRetireTxs = heejungTxs.filter { tx ->
                    Instant.ofEpochMilli(tx.timestamp).atZone(zone).monthValue > retireMonth
                }
                val postRetireLostSpend = heejungPostRetireTxs
                    .sumOf { if (it.isCancelled) -it.amount else it.amount }
                    .coerceAtLeast(0L)

                // 만약 퇴직 연도 1~5월 총급여가 500만 원 이하라면 부양가족 합산 가능 안내
                val canMergeAsDependent = settings.heejungAnnualSalary <= 5_000_000L

                val donghoRes = computeSinglePerson(
                    title = "오동호 님 (연중 계속 근무)",
                    annualSalary = settings.donghoAnnualSalary,
                    creditSpend = sumByType(donghoTxs, true),
                    checkSpend = sumByType(donghoTxs, false) + settings.donghoExtraCashReceipt,
                    customRate = settings.donghoCustomTaxRatePercent
                )
                val heejungRes = computeSinglePerson(
                    title = "이희정 님 (1~${retireMonth}월 근무분만 공제 대상)",
                    annualSalary = settings.heejungAnnualSalary,
                    creditSpend = sumByType(heejungWorkingTxs, true),
                    checkSpend = sumByType(heejungWorkingTxs, false) + settings.heejungExtraCashReceipt,
                    customRate = settings.heejungCustomTaxRatePercent,
                    excludedPostRetireSpend = postRetireLostSpend
                )

                val advice = mutableListOf<String>()
                if (canMergeAsDependent) {
                    advice += "희정님의 1~${retireMonth}월 세전 총급여가 500만 원 이하이므로 기본공제 대상 배우자 요건을 충족합니다! 상단 모드를 [외벌이 합산]으로 바꾸어 동호님 앞으로 1~12월 전체 카드를 합산 공제받으실 수 있습니다."
                } else {
                    advice += "⚠️ 희정님의 1~${retireMonth}월 총급여가 500만 원을 초과하므로 올해는 부부 카드 합산이 불가하며, 퇴직 후(${retireMonth + 1}~12월) 희정님 명의 카드 사용액은 양쪽 모두 공제받지 못합니다."
                    advice += "✅ ${retireMonth + 1}월부터는 모든 생활비 결제를 동호님 명의 신용/체크카드로 집중 사용하시고, 내년 1월부터 [외벌이 합산 모드]로 전환하세요."
                    if (postRetireLostSpend > 0L) {
                        advice += "현재 퇴직월 이후 희정님 명의로 결제된 %,d원이 공제 제외 구간에 있습니다.".format(postRetireLostSpend)
                    }
                }
                advice += buildSingleTargetActionTip(donghoRes)

                val totalRefund = donghoRes.estimatedTaxRefund + heejungRes.estimatedTaxRefund
                val maxRefund = donghoRes.maxPossibleTaxRefund + heejungRes.maxPossibleTaxRefund

                CoupleTaxReport(
                    year = year,
                    mode = settings.mode,
                    primaryResult = donghoRes,
                    spouseResult = heejungRes,
                    totalEstimatedRefund = totalRefund,
                    totalPotentialAdditionalRefund = (maxRefund - totalRefund).coerceAtLeast(0L),
                    strategyAdvice = advice
                )
            }

            TaxFilingMode.SINGLE_INCOME -> {
                val combinedCredit = sumByType(donghoTxs, true) + sumByType(heejungTxs, true)
                val combinedCheck = sumByType(donghoTxs, false) + sumByType(heejungTxs, false) +
                    settings.donghoExtraCashReceipt + settings.heejungExtraCashReceipt

                val mergedRes = computeSinglePerson(
                    title = "오동호 님 (부부 카드 전체 합산 정산)",
                    annualSalary = settings.donghoAnnualSalary,
                    creditSpend = combinedCredit,
                    checkSpend = combinedCheck,
                    customRate = settings.donghoCustomTaxRatePercent
                )

                val advice = mutableListOf(
                    "외벌이(부양가족 합산) 모드로 동호님·희정님 두 분 명의의 신용·체크·지역화폐 사용액이 모두 동호님 연말정산에 합산됩니다.",
                    buildSingleTargetActionTip(mergedRes)
                )

                CoupleTaxReport(
                    year = year,
                    mode = settings.mode,
                    primaryResult = mergedRes,
                    spouseResult = null,
                    totalEstimatedRefund = mergedRes.estimatedTaxRefund,
                    totalPotentialAdditionalRefund = (mergedRes.maxPossibleTaxRefund - mergedRes.estimatedTaxRefund).coerceAtLeast(0L),
                    strategyAdvice = advice
                )
            }
        }
    }

    private fun computeSinglePerson(
        title: String,
        annualSalary: Long,
        creditSpend: Long,
        checkSpend: Long,
        customRate: Double?,
        excludedPostRetireSpend: Long = 0L
    ): PersonTaxResult {
        val threshold = (annualSalary * 0.25).roundToLong()
        val cap = calculateBasicCap(annualSalary)
        val totalSpend = creditSpend + checkSpend
        val remainingToThreshold = (threshold - totalSpend).coerceAtLeast(0L)

        // 세법상 25% 최저사용금액은 공제율이 낮은 신용카드(15%)부터 먼저 차감되어 납세자에게 유리하게 계산됨
        val rawDeduction: Long = if (totalSpend <= threshold) {
            0L
        } else if (creditSpend >= threshold) {
            val taxableCredit = creditSpend - threshold
            ((taxableCredit * 0.15) + (checkSpend * 0.30)).roundToLong()
        } else {
            val remainingThresholdAfterCredit = threshold - creditSpend
            val taxableCheck = (checkSpend - remainingThresholdAfterCredit).coerceAtLeast(0L)
            (taxableCheck * 0.30).roundToLong()
        }

        val currentDeduction = minOf(rawDeduction, cap)
        val remainingCap = (cap - currentDeduction).coerceAtLeast(0L)

        val checkMoreForMax = remainingToThreshold + (remainingCap / 0.30).roundToLong()
        val creditMoreForMax = remainingToThreshold + (remainingCap / 0.15).roundToLong()

        val ratePercent = customRate ?: estimateMarginalTaxRatePercent(annualSalary)
        val estRefund = (currentDeduction * (ratePercent / 100.0)).roundToLong()
        val maxRefund = (cap * (ratePercent / 100.0)).roundToLong()

        return PersonTaxResult(
            title = title,
            annualSalary = annualSalary,
            threshold25Percent = threshold,
            basicDeductionCap = cap,
            creditSpend = creditSpend,
            checkAndPrepaidSpend = checkSpend,
            totalSpend = totalSpend,
            remainingToThreshold = remainingToThreshold,
            currentDeduction = currentDeduction,
            remainingDeductionCap = remainingCap,
            additionalCheckNeededForMax = if (remainingCap == 0L) 0L else checkMoreForMax,
            additionalCreditNeededForMax = if (remainingCap == 0L) 0L else creditMoreForMax,
            marginalTaxRatePercent = ratePercent,
            estimatedTaxRefund = estRefund,
            maxPossibleTaxRefund = maxRefund,
            excludedPostRetireSpend = excludedPostRetireSpend
        )
    }

    private fun buildSingleTargetActionTip(res: PersonTaxResult): String = when {
        res.remainingDeductionCap == 0L ->
            "🎉 ${res.title.substringBefore(" ")} 님은 이미 기본 소득공제 한도(%,d원)를 100%% 달성했습니다! 남은 기간은 순수 할인·적립률이 가장 높은 신용카드를 사용하세요.".format(res.basicDeductionCap)
        res.remainingToThreshold > 0L ->
            "💡 총급여 25%% 공제 문턱까지 %,d원 남았습니다. 문턱 도달 전까지는 혜택 좋은 신용카드를 쓰시고, 초과 후 체크카드·대구로페이·Npay머니로 %,d원을 더 쓰면 최대 한도를 채웁니다.".format(
                res.remainingToThreshold,
                (res.basicDeductionCap / 0.30).roundToLong()
            )
        else ->
            "✅ 25%% 문턱을 넘었습니다! 지금부터 체크카드·지역화폐(30%% 공제)로 약 %,d원(또는 신용카드로 %,d원)을 더 쓰면 공제 한도를 꽉 채워 최대 %,d원 환급받습니다.".format(
                res.additionalCheckNeededForMax,
                res.additionalCreditNeededForMax,
                res.maxPossibleTaxRefund
            )
    }

    private fun buildDualIncomeAdvice(d: PersonTaxResult, h: PersonTaxResult): List<String> {
        val tips = mutableListOf<String>()
        tips += buildSingleTargetActionTip(d)
        tips += buildSingleTargetActionTip(h)

        // 부부 중 지금 당장 지출을 몰아주었을 때 한계 절세 효율이 높은 쪽 추천
        val dPassed = d.remainingToThreshold == 0L && d.remainingDeductionCap > 0L
        val hPassed = h.remainingToThreshold == 0L && h.remainingDeductionCap > 0L

        when {
            dPassed && !hPassed ->
                tips += "📌 부부 공동 지출 가이드: 현재 동호님만 25% 문턱을 넘어 지출 즉시 공제가 쌓이는 구간입니다. 공동 생활비는 동호님 체크/지역화폐 카드를 우선 활용하세요."
            hPassed && !dPassed ->
                tips += "📌 부부 공동 지출 가이드: 현재 희정님이 25% 문턱을 넘어 즉시 공제 구간에 진입해 있습니다. 한도 달성 전까지 희정님 카드를 우선 활용하면 유리합니다."
            dPassed && hPassed -> {
                val preferred = if (d.marginalTaxRatePercent >= h.marginalTaxRatePercent) "동호님" else "희정님"
                tips += "📌 두 분 모두 공제 적립 구간입니다. 한계세율이 더 높은 ${preferred} 명의의 공제 한도를 먼저 꽉 채우는 것이 환급액 극대화에 유리합니다."
            }
        }
        return tips
    }
}
