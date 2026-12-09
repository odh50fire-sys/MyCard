package com.couplecard.manager.ui

import android.app.Application
import android.content.Context
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.couplecard.manager.CoupleCardApp
import com.couplecard.manager.data.model.*
import com.couplecard.manager.data.remote.KakaoPlaceHelper
import com.couplecard.manager.data.remote.ResolvedPlaceInfo
import com.couplecard.manager.domain.parser.CardMessageParser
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

    /**
     * 사용자가 메시지/카톡 알림톡 텍스트를 복사·붙여넣기 했을 때 즉시 거래 추가 + 선택 시 패턴 학습 등록
     */
    fun pasteAndIngestMessage(
        rawMessage: String,
        selectedCardId: String?,
        registerAsPattern: Boolean,
        customKeywordHint: String,
        onResult: (Boolean, String) -> Unit
    ) {
        viewModelScope.launch {
            val tx = repository.ingestIncomingMessage(
                rawText = rawMessage,
                senderOrPackage = "USER_PASTE",
                timestampMillis = System.currentTimeMillis(),
                source = "PASTE",
                forcedCardId = selectedCardId
            )

            if (tx == null) {
                onResult(false, "결제 금액(OO,OOO원) 또는 매칭 카드를 찾지 못했습니다. 카드를 직접 선택해 다시 시도해 주세요.")
                return@launch
            }

            val card = cards.value.find { it.id == tx.cardId }
            if (registerAsPattern && card != null) {
                val pattern = CardMessageParser.buildCustomPatternFromSample(
                    sampleMessage = rawMessage,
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

        val parsed = com.couplecard.manager.domain.parser.ParsedMessageResult(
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
