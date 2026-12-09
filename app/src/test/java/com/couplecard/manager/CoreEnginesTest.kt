package com.couplecard.manager.domain

import com.couplecard.manager.data.model.*
import com.couplecard.manager.data.preset.DefaultCardsPreset
import com.couplecard.manager.domain.engine.BenefitAndRecommendationEngine
import com.couplecard.manager.domain.engine.TaxDeductionEngine
import com.couplecard.manager.domain.parser.CardMessageParser
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

class CoreEnginesTest {

    private val cards = DefaultCardsPreset.createInitial12Cards()

    @Test
    fun presetContainsAll12CoupleCards() {
        assertEquals(12, cards.size)
        assertEquals(8, cards.count { it.owner == CardOwner.DONGHO })
        assertEquals(4, cards.count { it.owner == CardOwner.HEEJUNG })
    }

    @Test
    fun smsParserRecognizesOwnersDistinctlyForSharedIssuers() {
        val kbMsg = "[KB국민카드]\n오동호님 12/09 12:30\nGS칼텍스\n50,000원 일시불\n누적 420,000원"
        val donghoParsed = CardMessageParser.parsePaymentMessage(
            rawText = kbMsg,
            senderOrPackage = "15881688",
            deviceOwner = CardOwner.DONGHO,
            cards = cards,
            customPatterns = emptyList()
        )
        assertNotNull(donghoParsed)
        assertEquals("dongho_kb_tantan_auto", donghoParsed?.card?.id)
        assertEquals(50_000L, donghoParsed?.amount)
        assertEquals(BenefitCategory.FUEL, donghoParsed?.category)

        val wifeKbMsg = "[KB국민카드]\n이희정님 12/09 13:00\n쿠팡(COUPANG)\n34,500원 일시불"
        val wifeParsed = CardMessageParser.parsePaymentMessage(
            rawText = wifeKbMsg,
            senderOrPackage = "15881688",
            deviceOwner = CardOwner.HEEJUNG,
            cards = cards,
            customPatterns = emptyList()
        )
        assertNotNull(wifeParsed)
        assertEquals("heejung_coupang_wow_kb", wifeParsed?.card?.id)
        assertEquals(34_500L, wifeParsed?.amount)
        assertEquals(BenefitCategory.COUPANG, wifeParsed?.category)
    }

    @Test
    fun customPatternFromSampleMatchesFutureMessages() {
        val mgCard = cards.first { it.id == "heejung_kakaopay_mg_check" }
        val sample = "[MG체크]\n이희정님 12/09 14:10\n스타벅스 대구점\n5,500원 승인\n잔액 120,000원"
        val pattern = CardMessageParser.buildCustomPatternFromSample(
            sampleMessage = sample,
            card = mgCard,
            customKeywordInput = "MG체크"
        )

        val parsed = CardMessageParser.parsePaymentMessage(
            rawText = "[MG체크]\n이희정님 12/10 09:00\n메가MGC커피\n4,000원 승인",
            deviceOwner = CardOwner.HEEJUNG,
            cards = cards,
            customPatterns = listOf(pattern)
        )
        assertNotNull(parsed)
        assertEquals(mgCard.id, parsed?.card?.id)
        assertEquals(4_000L, parsed?.amount)
        assertTrue(parsed?.matchedByCustomPattern == true)
    }

    @Test
    fun duplicateDetectionMergesSamsungPayAndSmsWithin3Minutes() {
        val kbCard = cards.first { it.id == "dongho_kb_tantan_auto" }
        val now = System.currentTimeMillis()
        val tx1 = CardTransaction(
            cardId = kbCard.id,
            owner = CardOwner.DONGHO,
            amount = 22_000L,
            merchant = "이마트",
            timestamp = now,
            source = "SMS"
        )
        val tx2 = CardTransaction(
            cardId = kbCard.id,
            owner = CardOwner.DONGHO,
            amount = 22_000L,
            merchant = "이마트(삼성페이)",
            timestamp = now + 45_000L,
            source = "PUSH"
        )
        assertTrue(CardMessageParser.isDuplicate(tx2, listOf(tx1)))
    }

    @Test
    fun taxEngineHandlesMidyearRetirementInMay() {
        val zone = ZoneId.systemDefault()
        val beforeRetireTs = LocalDate.of(2027, 4, 15).atStartOfDay(zone).toInstant().toEpochMilli()
        val afterRetireTs = LocalDate.of(2027, 7, 10).atStartOfDay(zone).toInstant().toEpochMilli()

        val txs = listOf(
            CardTransaction(
                cardId = "heejung_coupang_wow_kb",
                owner = CardOwner.HEEJUNG,
                amount = 5_000_000L,
                merchant = "쿠팡",
                timestamp = beforeRetireTs,
                yearMonth = "2027-04",
                year = 2027
            ),
            CardTransaction(
                cardId = "heejung_costco_hyundai_ed2",
                owner = CardOwner.HEEJUNG,
                amount = 2_000_000L,
                merchant = "코스트코",
                timestamp = afterRetireTs,
                yearMonth = "2027-07",
                year = 2027
            )
        )

        val settings = TaxSettings(
            mode = TaxFilingMode.SPOUSE_MIDYEAR_RETIRE,
            donghoAnnualSalary = 70_000_000L,
            heejungAnnualSalary = 18_000_000L,
            retirementMonth = 5
        )

        val report = TaxDeductionEngine.analyzeYearEndTax(2027, cards, txs, settings)
        assertEquals(5_000_000L, report.spouseResult?.creditSpend)
        assertEquals(2_000_000L, report.spouseResult?.excludedPostRetireSpend)
    }

    @Test
    fun benefitFinderRespectsTogetherModeAndExhaustedCaps() {
        val nowYm = YearMonth.now()
        val ymStr = "%04d-%02d".format(nowYm.year, nowYm.monthValue)
        val exhaustedTx = CardTransaction(
            cardId = "dongho_kb_tantan_auto",
            owner = CardOwner.DONGHO,
            amount = 200_000L,
            merchant = "GS칼텍스",
            category = BenefitCategory.FUEL,
            yearMonth = ymStr,
            year = nowYm.year,
            matchedBenefitId = "kb_auto_fuel",
            estimatedBenefitAmount = 20_000L
        )

        val results = BenefitAndRecommendationEngine.searchApplicableBenefits(
            query = "GS칼텍스",
            selectedCategory = BenefitCategory.FUEL,
            kakaoResolvedCategory = null,
            isTogetherMode = true,
            deviceOwner = CardOwner.DONGHO,
            cards = cards,
            currentMonthTxs = listOf(exhaustedTx),
            tierResolver = { 1 },
            sampleAmount = 50_000L
        )

        val kbFuel = results.firstOrNull { it.rule.id == "kb_auto_fuel" }
        assertNotNull(kbFuel)
        assertTrue(kbFuel?.isCapExhausted == true)
    }

    @Test
    fun batchPasteSplitsMultipleMessagesCleanly() {
        val batch = """
            [KB국민카드]
            오동호님 12/09 10:00
            GS칼텍스
            40,000원 일시불

            [삼성카드]
            오동호님 12/09 12:30
            이마트 대구점
            65,000원 일시불
        """.trimIndent()
        val blocks = CardMessageParser.splitIntoCandidateMessages(batch)
        assertEquals(2, blocks.size)
        val p1 = CardMessageParser.parsePaymentMessage(blocks[0], deviceOwner = CardOwner.DONGHO, cards = cards, customPatterns = emptyList())
        val p2 = CardMessageParser.parsePaymentMessage(blocks[1], deviceOwner = CardOwner.DONGHO, cards = cards, customPatterns = emptyList())
        assertEquals(40_000L, p1?.amount)
        assertEquals(65_000L, p2?.amount)
    }

    @Test
    fun strictFourDigitCardIdentificationSeparatesSameIssuerCards() {
        val samsung0331Msg = "[Web발신]\n삼성0331승인 오*호\n15,000원 일시불\n12/09 14:20 스타벅스"
        val samsung7202Msg = "[Web발신]\n삼성7202승인 오*호\n28,000원 일시불\n12/09 15:10 이마트"
        val kb8054Msg = "[Web발신]\n[KB국민카드]\nKB국민카드8054\n오동호님 12/09 16:00\nGS칼텍스 50,000원 일시불"
        val kb0477Msg = "[Web발신]\n[KB국민카드]\nKB국민카드0477\n오동호님 12/09 16:10\n쿠팡 33,000원 일시불"

        val samsungCard = cards.first { it.id == "dongho_samsung_shinsegae_sfc" }
        val kbCard = cards.first { it.id == "dongho_kb_tantan_auto" }

        val samsungPattern = CardMessageParser.buildCustomPatternFromSample(
            sampleMessage = samsung0331Msg,
            card = samsungCard,
            customKeywordInput = ""
        )
        val kbPattern = CardMessageParser.buildCustomPatternFromSample(
            sampleMessage = kb8054Msg,
            card = kbCard,
            customKeywordInput = ""
        )

        val patterns = listOf(samsungPattern, kbPattern)

        // 0331 & 8054만 매칭되고 7202 & 0477은 반드시 무시되어야 함
        val okSamsung = CardMessageParser.parsePaymentMessage(samsung0331Msg, deviceOwner = CardOwner.DONGHO, cards = cards, customPatterns = patterns)
        val blockedSamsung = CardMessageParser.parsePaymentMessage(samsung7202Msg, deviceOwner = CardOwner.DONGHO, cards = cards, customPatterns = patterns)
        val okKb = CardMessageParser.parsePaymentMessage(kb8054Msg, deviceOwner = CardOwner.DONGHO, cards = cards, customPatterns = patterns)
        val blockedKb = CardMessageParser.parsePaymentMessage(kb0477Msg, deviceOwner = CardOwner.DONGHO, cards = cards, customPatterns = patterns)

        assertEquals(samsungCard.id, okSamsung?.card?.id)
        assertNull(blockedSamsung)
        assertEquals(kbCard.id, okKb?.card?.id)
        assertNull(blockedKb)
    }

    @Test
    fun ownerIsolationBlocksSpouseCardsOnBuiltInFallback() {
        val hyundaiMsg = "[현대카드]\n이희정님 승인\n120,000원 일시불\n코스트코 대구점"
        val blocked = CardMessageParser.parsePaymentMessage(
            rawText = hyundaiMsg,
            deviceOwner = CardOwner.DONGHO,
            cards = cards,
            customPatterns = emptyList(),
            onlyDeviceOwnerBuiltIn = true
        )
        assertNull(blocked)
    }

    @Test
    fun benefitDetailsSortByHighestDiscountDescending() {
        val sections = BenefitAndRecommendationEngine.buildBenefitDetailSections(
            cards = cards,
            currentMonthTxs = emptyList(),
            tierResolver = { 1 },
            ownerFilter = OwnerFilter.ALL
        )
        val savings = sections.noPerformanceNeeded.map { it.estimatedSavingForSample }
        assertEquals(savings.sortedDescending(), savings)
    }
}
