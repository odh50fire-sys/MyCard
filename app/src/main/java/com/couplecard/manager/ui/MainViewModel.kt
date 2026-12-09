package com.couplecard.manager.ui

import android.app.Application
import android.content.ClipboardManager
import android.content.Context
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.couplecard.manager.CoupleCardApp
import com.couplecard.manager.data.model.*
import com.couplecard.manager.data.remote.KakaoPlaceHelper
import com.couplecard.manager.data.remote.ResolvedPlaceInfo
import com.couplecard.manager.domain.parser.CardMessageParser
import com.couplecard.manager.domain.parser.ParsedMessageResult
import com.couplecard.manager.service.SmsInboxScanner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class MainViewModel(application: Application) : AndroidViewModel(application) {

    val repository = (application as CoupleCardApp).repository

    val deviceOwner = repository.deviceOwner
    val collectOnlyDeviceOwnerCards = repository.collectOnlyDeviceOwnerCards
    val isFirstSetupCompleted = repository.isFirstSetupCompleted
    val cards = repository.cards
    val transactions = repository.transactions
    val customPatterns = repository.customPatterns
    val taxSettings = repository.taxSettings
    val firebaseConfig = repository.firebaseConfig
    val syncStatus = repository.syncStatus
    val lastScanSummary = repository.lastScanSummary

    private val _selectedYearMonth = MutableStateFlow(YearMonth.now())
    val selectedYearMonth: StateFlow<YearMonth> = _selectedYearMonth.asStateFlow()

    private val _ownerFilter = MutableStateFlow(OwnerFilter.ALL)
    val ownerFilter: StateFlow<OwnerFilter> = _ownerFilter.asStateFlow()

    private val _isScanningSms = MutableStateFlow(false)
    val isScanningSms: StateFlow<Boolean> = _isScanningSms.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _kakaoPlaces = MutableStateFlow<List<ResolvedPlaceInfo>>(emptyList())
    val kakaoPlaces: StateFlow<List<ResolvedPlaceInfo>> = _kakaoPlaces.asStateFlow()

    private val _pendingSharedText = MutableStateFlow<String?>(null)
    val pendingSharedText: StateFlow<String?> = _pendingSharedText.asStateFlow()

    fun clearToast() {
        _toastMessage.value = null
    }

    fun showToast(msg: String) {
        _toastMessage.value = msg
    }

    fun setOwnerFilter(filter: OwnerFilter) {
        _ownerFilter.value = filter
    }

    fun changeMonth(delta: Long) {
        _selectedYearMonth.value = _selectedYearMonth.value.plusMonths(delta)
    }

    fun resetToCurrentMonth() {
        _selectedYearMonth.value = YearMonth.now()
    }

    fun isNotificationListenerEnabled(context: Context): Boolean {
        return NotificationManagerCompat.getEnabledListenerPackages(context)
            .contains(context.packageName)
    }

    fun scanDeviceSmsInbox(context: Context) {
        if (_isScanningSms.value) return
        viewModelScope.launch {
            _isScanningSms.value = true
            try {
                val addedCount = SmsInboxScanner.scanAndImportToRepository(context, repository, lookbackDays = 370)
                _toastMessage.value = if (addedCount > 0) {
                    "문자 분석 완료! 신규 결제 내역 ${addedCount}건을 반영했습니다."
                } else {
                    "스캔 완료 (새로 추가된 결제 문자가 없습니다)"
                }
            } catch (e: Exception) {
                _toastMessage.value = "문자 스캔 중 오류 발생: ${e.localizedMessage ?: "권한을 확인해 주세요"}"
            } finally {
                _isScanningSms.value = false
            }
        }
    }

    fun receiveSharedText(text: String) {
        val trimmed = text.trim()
        if (trimmed.isNotEmpty()) {
            _pendingSharedText.value = trimmed
        }
    }

    fun consumeSharedText() {
        _pendingSharedText.value = null
    }

    fun readClipboardText(context: Context): String {
        return runCatching {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.trim().orEmpty()
        }.getOrDefault("")
    }

    fun previewParsedMessage(rawText: String, forcedCardId: String?): ParsedMessageResult? {
        return CardMessageParser.parsePaymentMessage(
            rawText = rawText,
            senderOrPackage = "USER_PASTE",
            receivedAtMillis = System.currentTimeMillis(),
            deviceOwner = deviceOwner.value,
            cards = cards.value,
            customPatterns = customPatterns.value,
            forcedCardId = forcedCardId,
            onlyDeviceOwnerBuiltIn = collectOnlyDeviceOwnerCards.value
        )
    }

    fun clearAllTransactions() {
        repository.clearAllTransactions { count ->
            _toastMessage.value = "수집된 이용내역 ${count}건을 모두 삭제했습니다. 이제 다시 메시지 수집을 실행하세요."
        }
    }

    fun clearMonthTransactions(yearMonth: String) {
        repository.clearMonthTransactions(yearMonth) { count ->
            _toastMessage.value = "${yearMonth} 이용내역 ${count}건을 삭제했습니다."
        }
    }

    /**
     * 사용자가 공유하기 또는 복사·붙여넣기한 1건 또는 여러 건의 메시지 텍스트를 파싱해 등록 (+ 선택 시 패턴 학습)
     */
    fun pasteAndIngestMessage(
        rawMessage: String,
        selectedCardId: String?,
        registerAsPattern: Boolean,
        customKeywordHint: String,
        source: String = "PASTE",
        onResult: (Boolean, String) -> Unit
    ) {
        viewModelScope.launch {
            val blocks = CardMessageParser.splitIntoCandidateMessages(rawMessage)
            if (blocks.isEmpty()) {
                onResult(false, "붙여넣은 내용이 비어 있습니다.")
                return@launch
            }

            if (blocks.size == 1) {
                val single = blocks.first()
                val tx = repository.ingestIncomingMessage(
                    rawText = single,
                    senderOrPackage = "USER_PASTE",
                    timestampMillis = System.currentTimeMillis(),
                    source = source,
                    forcedCardId = selectedCardId
                )

                if (tx == null) {
                    onResult(false, "결제 금액(OO,OOO원) 또는 매칭 카드를 찾지 못했습니다. 카드를 직접 선택해 다시 시도해 주세요.")
                    return@launch
                }

                val card = cards.value.find { it.id == tx.cardId }
                if (registerAsPattern && card != null) {
                    val pattern = CardMessageParser.buildCustomPatternFromSample(
                        sampleMessage = single,
                        card = card,
                        customKeywordInput = customKeywordHint
                    )
                    repository.addCustomPattern(pattern)
                    onResult(
                        true,
                        "[${card.name}] %,d원 내역 추가 및 인식 패턴(키워드: ${pattern.mustContainKeywords.joinToString()}) 저장 완료!".format(tx.amount)
                    )
                } else {
                    onResult(
                        true,
                        "[${card?.name ?: "카드"}] ${tx.merchant} %,d원 내역이 추가되었습니다.".format(tx.amount)
                    )
                }
            } else {
                var successCount = 0
                var firstSuccessCard: CardProfile? = null
                var firstSuccessSample: String? = null

                for (block in blocks) {
                    val tx = repository.ingestIncomingMessage(
                        rawText = block,
                        senderOrPackage = "USER_PASTE_BATCH",
                        timestampMillis = System.currentTimeMillis(),
                        source = source,
                        forcedCardId = selectedCardId
                    )
                    if (tx != null) {
                        successCount++
                        if (firstSuccessCard == null) {
                            firstSuccessCard = cards.value.find { it.id == tx.cardId }
                            firstSuccessSample = block
                        }
                    }
                }

                if (successCount == 0) {
                    onResult(false, "총 ${blocks.size}개 블록 중 인식된 결제 내역이 없습니다. 카드를 직접 지정해 보세요.")
                } else {
                    if (registerAsPattern && firstSuccessCard != null && firstSuccessSample != null) {
                        val pattern = CardMessageParser.buildCustomPatternFromSample(
                            sampleMessage = firstSuccessSample,
                            card = firstSuccessCard,
                            customKeywordInput = customKeywordHint
                        )
                        repository.addCustomPattern(pattern)
                    }
                    onResult(true, "일괄 분석 완료! 총 ${blocks.size}건 중 ${successCount}건의 결제 내역을 등록했습니다.")
                }
            }
        }
    }

    fun addManualTransaction(
        card: CardProfile,
        amount: Long,
        merchant: String,
        category: BenefitCategory,
        excludeFromPerformance: Boolean,
        timestampMillis: Long = System.currentTimeMillis()
    ) {
        val dt = Instant.ofEpochMilli(timestampMillis).atZone(ZoneId.systemDefault())
        val ymStr = dt.format(DateTimeFormatter.ofPattern("yyyy-MM"))
        val satisfiedTier = repository.getSatisfiedPrevMonthTier(card, YearMonth.from(dt))

        val parsed = ParsedMessageResult(
            card = card,
            amount = amount,
            merchant = merchant.ifBlank { "직접 입력" },
            category = category,
            timestamp = timestampMillis,
            isCancelled = false,
            matchedByCustomPattern = false
        )
        val autoTx = CardMessageParser.toTransaction(parsed, "", "MANUAL", satisfiedTier)
        val finalTx = autoTx.copy(
            yearMonth = ymStr,
            year = dt.year,
            excludeFromPerformance = excludeFromPerformance || autoTx.excludeFromPerformance
        )
        repository.addOrUpdateManualTransaction(finalTx)
        _toastMessage.value = "[${card.name}] ${finalTx.merchant} %,d원 추가 완료".format(amount)
    }

    fun lookupKakaoPlace(query: String) {
        val key = firebaseConfig.value.kakaoRestApiKey
        if (key.isBlank() || query.trim().length < 2) {
            _kakaoPlaces.value = emptyList()
            return
        }
        viewModelScope.launch {
            _kakaoPlaces.value = KakaoPlaceHelper.searchPlaceCategory(query, key)
        }
    }

    fun clearKakaoPlaces() {
        _kakaoPlaces.value = emptyList()
    }
}
