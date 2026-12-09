package com.couplecard.manager.data.repository

import android.content.Context
import com.couplecard.manager.data.model.*
import com.couplecard.manager.data.preset.DefaultCardsPreset
import com.couplecard.manager.data.remote.FirebaseSyncManager
import com.couplecard.manager.domain.parser.CardMessageParser
import com.google.gson.Gson
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class CardRepository(private val context: Context) {

    private val gson = Gson()
    private val prefs = context.getSharedPreferences("couple_card_prefs", Context.MODE_PRIVATE)
    private val storageFile = File(context.filesDir, "couple_card_bundle_v1.json")
    private val mutex = Mutex()
    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val firebaseManager = FirebaseSyncManager(context, gson)

    private val _deviceOwner = MutableStateFlow(loadDeviceOwner())
    val deviceOwner: StateFlow<CardOwner> = _deviceOwner.asStateFlow()

    private val _collectOnlyDeviceOwnerCards = MutableStateFlow(
        prefs.getBoolean("collect_only_device_owner", true)
    )
    val collectOnlyDeviceOwnerCards: StateFlow<Boolean> = _collectOnlyDeviceOwnerCards.asStateFlow()

    @Volatile
    private var suppressRemoteTxMergeUntil: Long = 0L

    private val _isFirstSetupCompleted = MutableStateFlow(prefs.getBoolean("first_setup_done", false))
    val isFirstSetupCompleted: StateFlow<Boolean> = _isFirstSetupCompleted.asStateFlow()

    private val _cards = MutableStateFlow<List<CardProfile>>(emptyList())
    val cards: StateFlow<List<CardProfile>> = _cards.asStateFlow()

    private val _transactions = MutableStateFlow<List<CardTransaction>>(emptyList())
    val transactions: StateFlow<List<CardTransaction>> = _transactions.asStateFlow()

    private val _customPatterns = MutableStateFlow<List<CustomMessagePattern>>(emptyList())
    val customPatterns: StateFlow<List<CustomMessagePattern>> = _customPatterns.asStateFlow()

    private val _taxSettings = MutableStateFlow(TaxSettings())
    val taxSettings: StateFlow<TaxSettings> = _taxSettings.asStateFlow()

    private val _firebaseConfig = MutableStateFlow(loadFirebaseConfig())
    val firebaseConfig: StateFlow<FirebaseSyncConfig> = _firebaseConfig.asStateFlow()

    private val _syncStatus = MutableStateFlow("로컬 저장소 활성")
    val syncStatus: StateFlow<String> = _syncStatus.asStateFlow()

    private val _lastScanSummary = MutableStateFlow("아직 스캔 내역이 없습니다.")
    val lastScanSummary: StateFlow<String> = _lastScanSummary.asStateFlow()

    init {
        loadLocalBundle()
        if (_firebaseConfig.value.enabled) {
            connectFirebase(_firebaseConfig.value)
        }
    }

    private fun loadDeviceOwner(): CardOwner {
        val raw = prefs.getString("device_owner", CardOwner.DONGHO.name) ?: CardOwner.DONGHO.name
        return runCatching { CardOwner.valueOf(raw) }.getOrDefault(CardOwner.DONGHO)
    }

    fun setDeviceOwner(owner: CardOwner) {
        prefs.edit().putString("device_owner", owner.name).apply()
        _deviceOwner.value = owner
    }

    fun setCollectOnlyDeviceOwnerCards(onlyOwner: Boolean) {
        prefs.edit().putBoolean("collect_only_device_owner", onlyOwner).apply()
        _collectOnlyDeviceOwnerCards.value = onlyOwner
    }

    fun completeFirstSetup() {
        prefs.edit().putBoolean("first_setup_done", true).apply()
        _isFirstSetupCompleted.value = true
    }

    private fun loadFirebaseConfig(): FirebaseSyncConfig {
        val raw = prefs.getString("firebase_config_json", null) ?: return FirebaseSyncConfig()
        return runCatching { gson.fromJson(raw, FirebaseSyncConfig::class.java) }.getOrDefault(FirebaseSyncConfig())
    }

    private fun loadLocalBundle() {
        val bundle = if (storageFile.exists()) {
            runCatching {
                gson.fromJson(storageFile.readText(Charsets.UTF_8), CoupleSharedBundle::class.java)
            }.getOrNull()
        } else null

        if (bundle != null && bundle.cards.isNotEmpty()) {
            _cards.value = bundle.cards.sortedBy { it.sortOrder }
            _transactions.value = bundle.transactions.sortedByDescending { it.timestamp }
            _customPatterns.value = bundle.customPatterns
            _taxSettings.value = bundle.taxSettings
        } else {
            val initialCards = DefaultCardsPreset.createInitial12Cards()
            _cards.value = initialCards
            _transactions.value = emptyList()
            _customPatterns.value = emptyList()
            _taxSettings.value = TaxSettings()
            persistLocalNow()
        }
    }

    private fun persistLocalNow() {
        runCatching {
            val bundle = CoupleSharedBundle(
                cards = _cards.value,
                transactions = _transactions.value,
                customPatterns = _customPatterns.value,
                taxSettings = _taxSettings.value,
                updatedAt = System.currentTimeMillis()
            )
            val tmpFile = File(context.filesDir, "couple_card_bundle_v1.tmp")
            tmpFile.writeText(gson.toJson(bundle), Charsets.UTF_8)
            if (storageFile.exists()) storageFile.delete()
            tmpFile.renameTo(storageFile)
        }
    }

    fun updateFirebaseConfig(newConfig: FirebaseSyncConfig, pushAllExisting: Boolean = true) {
        prefs.edit().putString("firebase_config_json", gson.toJson(newConfig)).apply()
        _firebaseConfig.value = newConfig
        if (newConfig.enabled) {
            val ok = connectFirebase(newConfig)
            if (ok && pushAllExisting) {
                syncAllLocalToCloud()
            }
        } else {
            firebaseManager.disconnect()
            _syncStatus.value = "오프라인 (로컬 전용 모드)"
        }
    }

    fun syncAllLocalToCloud() {
        repoScope.launch {
            firebaseManager.pushMetaState(_cards.value, _customPatterns.value, _taxSettings.value)
            firebaseManager.upsertTransactions(_transactions.value)
        }
    }

    private fun connectFirebase(config: FirebaseSyncConfig): Boolean {
        return firebaseManager.connect(
            config = config,
            onMetaChanged = { remoteCards, remotePatterns, remoteTax ->
                repoScope.launch {
                    mutex.withLock {
                        if (!remoteCards.isNullOrEmpty()) {
                            _cards.value = remoteCards.sortedBy { it.sortOrder }
                        }
                        if (remotePatterns != null) {
                            _customPatterns.value = remotePatterns
                        }
                        if (remoteTax != null) {
                            _taxSettings.value = remoteTax
                        }
                        persistLocalNow()
                    }
                }
            },
            onTransactionsChanged = { remoteTxs ->
                repoScope.launch {
                    mutex.withLock {
                        if (System.currentTimeMillis() < suppressRemoteTxMergeUntil) {
                            return@withLock
                        }
                        if (remoteTxs.isNotEmpty() || _transactions.value.isEmpty()) {
                            val mergedMap = LinkedHashMap<String, CardTransaction>()
                            _transactions.value.forEach { mergedMap[it.id] = it }
                            remoteTxs.forEach { mergedMap[it.id] = it }
                            _transactions.value = mergedMap.values.sortedByDescending { it.timestamp }
                            persistLocalNow()
                        }
                    }
                }
            },
            onSyncStatus = { status ->
                _syncStatus.value = status
            }
        )
    }

    /**
     * 특정 카드의 지정 월 기준 '전월 실적 달성 구간(0, 1, 2, 3)' 계산
     * - 전월 데이터가 전혀 없는 첫 달이거나 사용자가 수동 오버라이드를 켠 경우 initialPrevMonthSatisfiedTier를 사용
     */
    fun getSatisfiedPrevMonthTier(card: CardProfile, targetMonth: YearMonth = YearMonth.now()): Int {
        if (card.tier1Target <= 0L) return 1 // 무실적 카드는 항상 기본 충족
        if (card.useManualPrevMonthOverride) return card.initialPrevMonthSatisfiedTier

        val prevYmStr = targetMonth.minusMonths(1).format(DateTimeFormatter.ofPattern("yyyy-MM"))
        val prevMonthTxs = _transactions.value.filter { it.cardId == card.id && it.yearMonth == prevYmStr }

        // 전월 거래 데이터가 아직 수집되지 않은 첫 사용 달에는 설정의 초기 체크값을 그대로 적용
        if (prevMonthTxs.isEmpty() && !card.performanceAdjustments.containsKey(prevYmStr)) {
            return card.initialPrevMonthSatisfiedTier
        }

        val prevPerformanceSpend = getRecognizedPerformanceSpend(card, prevYmStr)
        return when {
            card.tier3Target > 0L && prevPerformanceSpend >= card.tier3Target -> 3
            card.tier2Target > 0L && prevPerformanceSpend >= card.tier2Target -> 2
            prevPerformanceSpend >= card.tier1Target -> 1
            else -> 0
        }
    }

    /**
     * 지정 월("YYYY-MM")의 실적 인정 금액 합계 (취소건 차감, 실적제외 체크건 제외, 수동 보정값 합산)
     */
    fun getRecognizedPerformanceSpend(card: CardProfile, yearMonth: String): Long {
        val txSum = _transactions.value
            .filter { it.cardId == card.id && it.yearMonth == yearMonth && !it.excludeFromPerformance }
            .sumOf { if (it.isCancelled) -it.amount else it.amount }
        val adjustment = card.performanceAdjustments[yearMonth] ?: 0L
        return (txSum + adjustment).coerceAtLeast(0L)
    }

    suspend fun ingestIncomingMessage(
        rawText: String,
        senderOrPackage: String,
        timestampMillis: Long,
        source: String,
        forcedCardId: String? = null
    ): CardTransaction? = mutex.withLock {
        val parsed = CardMessageParser.parsePaymentMessage(
            rawText = rawText,
            senderOrPackage = senderOrPackage,
            receivedAtMillis = timestampMillis,
            deviceOwner = _deviceOwner.value,
            cards = _cards.value,
            customPatterns = _customPatterns.value,
            forcedCardId = forcedCardId,
            onlyDeviceOwnerBuiltIn = _collectOnlyDeviceOwnerCards.value
        ) ?: return@withLock null

        val txYm = YearMonth.from(Instant.ofEpochMilli(parsed.timestamp).atZone(ZoneId.systemDefault()))
        val satisfiedTier = getSatisfiedPrevMonthTier(parsed.card, txYm)
        val candidate = CardMessageParser.toTransaction(parsed, rawText, source, satisfiedTier)

        if (forcedCardId == null && CardMessageParser.isDuplicate(candidate, _transactions.value)) {
            return@withLock null
        }

        val updated = (listOf(candidate) + _transactions.value).sortedByDescending { it.timestamp }
        _transactions.value = updated
        persistLocalNow()
        repoScope.launch { firebaseManager.upsertTransactions(listOf(candidate)) }
        candidate
    }

    suspend fun ingestBatchMessages(
        rawMessages: List<Triple<String, String, Long>>,
        source: String = "SMS"
    ): Int = mutex.withLock {
        val currentList = _transactions.value.toMutableList()
        val newlyAdded = mutableListOf<CardTransaction>()

        for ((body, sender, dateMillis) in rawMessages) {
            val parsed = CardMessageParser.parsePaymentMessage(
                rawText = body,
                senderOrPackage = sender,
                receivedAtMillis = dateMillis,
                deviceOwner = _deviceOwner.value,
                cards = _cards.value,
                customPatterns = _customPatterns.value,
                onlyDeviceOwnerBuiltIn = _collectOnlyDeviceOwnerCards.value
            ) ?: continue

            val txYm = YearMonth.from(Instant.ofEpochMilli(parsed.timestamp).atZone(ZoneId.systemDefault()))
            val satisfiedTier = getSatisfiedPrevMonthTier(parsed.card, txYm)
            val candidate = CardMessageParser.toTransaction(parsed, body, source, satisfiedTier)

            if (!CardMessageParser.isDuplicate(candidate, currentList)) {
                currentList.add(candidate)
                newlyAdded.add(candidate)
            }
        }

        if (newlyAdded.isNotEmpty()) {
            _transactions.value = currentList.sortedByDescending { it.timestamp }
            persistLocalNow()
            repoScope.launch { firebaseManager.upsertTransactions(newlyAdded) }
        }
        val nowTime = Instant.now().atZone(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("MM/dd HH:mm"))
        _lastScanSummary.value = "$nowTime 스캔 완료 (${rawMessages.size}건 검사 · 신규 ${newlyAdded.size}건 반영)"
        newlyAdded.size
    }

    fun addOrUpdateManualTransaction(tx: CardTransaction) {
        repoScope.launch {
            mutex.withLock {
                val list = _transactions.value.toMutableList()
                val idx = list.indexOfFirst { it.id == tx.id }
                if (idx >= 0) list[idx] = tx else list.add(tx)
                _transactions.value = list.sortedByDescending { it.timestamp }
                persistLocalNow()
            }
            firebaseManager.upsertTransactions(listOf(tx))
        }
    }

    fun toggleTransactionPerformanceExclude(txId: String) {
        repoScope.launch {
            var updatedTx: CardTransaction? = null
            mutex.withLock {
                _transactions.value = _transactions.value.map { tx ->
                    if (tx.id == txId) {
                        val toggled = tx.copy(excludeFromPerformance = !tx.excludeFromPerformance)
                        updatedTx = toggled
                        toggled
                    } else tx
                }
                persistLocalNow()
            }
            updatedTx?.let { firebaseManager.upsertTransactions(listOf(it)) }
        }
    }

    fun deleteTransaction(txId: String) {
        repoScope.launch {
            mutex.withLock {
                _transactions.value = _transactions.value.filterNot { it.id == txId }
                persistLocalNow()
            }
            firebaseManager.deleteTransaction(txId)
        }
    }

    fun clearAllTransactions(onDone: (Int) -> Unit = {}) {
        repoScope.launch {
            var deletedIds: List<String> = emptyList()
            mutex.withLock {
                suppressRemoteTxMergeUntil = System.currentTimeMillis() + 5_000L
                deletedIds = _transactions.value.map { it.id }
                _transactions.value = emptyList()
                _lastScanSummary.value = "이용내역 전체 삭제됨 · 다시 메시지 수집을 실행하세요"
                persistLocalNow()
            }
            if (deletedIds.isNotEmpty()) {
                firebaseManager.deleteTransactionsByIds(deletedIds)
            }
            onDone(deletedIds.size)
        }
    }

    fun clearMonthTransactions(yearMonth: String, onDone: (Int) -> Unit = {}) {
        repoScope.launch {
            var deletedIds: List<String> = emptyList()
            mutex.withLock {
                suppressRemoteTxMergeUntil = System.currentTimeMillis() + 5_000L
                deletedIds = _transactions.value.filter { it.yearMonth == yearMonth }.map { it.id }
                _transactions.value = _transactions.value.filterNot { it.yearMonth == yearMonth }
                persistLocalNow()
            }
            if (deletedIds.isNotEmpty()) {
                firebaseManager.deleteTransactionsByIds(deletedIds)
            }
            onDone(deletedIds.size)
        }
    }

    fun upsertCard(card: CardProfile) {
        repoScope.launch {
            mutex.withLock {
                val current = _cards.value.toMutableList()
                val idx = current.indexOfFirst { it.id == card.id }
                if (idx >= 0) {
                    current[idx] = card
                } else {
                    val nextOrder = (current.maxOfOrNull { it.sortOrder } ?: 0) + 1
                    current.add(card.copy(sortOrder = nextOrder))
                }
                _cards.value = current.sortedBy { it.sortOrder }
                persistLocalNow()
            }
            firebaseManager.pushMetaState(_cards.value, _customPatterns.value, _taxSettings.value)
        }
    }

    fun deleteCard(cardId: String) {
        repoScope.launch {
            mutex.withLock {
                _cards.value = _cards.value.filterNot { it.id == cardId }
                persistLocalNow()
            }
            firebaseManager.pushMetaState(_cards.value, _customPatterns.value, _taxSettings.value)
        }
    }

    fun moveCardBetweenLists(cardId: String, toTargetList1: Boolean) {
        repoScope.launch {
            mutex.withLock {
                val maxOrder = (_cards.value.maxOfOrNull { it.sortOrder } ?: 0) + 1
                _cards.value = _cards.value.map { card ->
                    if (card.id == cardId) {
                        card.copy(isTargetPerformanceList = toTargetList1, sortOrder = maxOrder)
                    } else card
                }.sortedBy { it.sortOrder }
                persistLocalNow()
            }
            firebaseManager.pushMetaState(_cards.value, _customPatterns.value, _taxSettings.value)
        }
    }

    fun moveCardSortOrder(cardId: String, moveUp: Boolean) {
        repoScope.launch {
            mutex.withLock {
                val targetCard = _cards.value.find { it.id == cardId } ?: return@withLock
                val sameGroup = _cards.value
                    .filter { it.isTargetPerformanceList == targetCard.isTargetPerformanceList }
                    .sortedBy { it.sortOrder }
                    .toMutableList()

                val idx = sameGroup.indexOfFirst { it.id == cardId }
                val swapIdx = if (moveUp) idx - 1 else idx + 1
                if (idx < 0 || swapIdx !in sameGroup.indices) return@withLock

                val a = sameGroup[idx]
                val b = sameGroup[swapIdx]
                sameGroup[idx] = b.copy(sortOrder = a.sortOrder)
                sameGroup[swapIdx] = a.copy(sortOrder = b.sortOrder)

                val replacedMap = sameGroup.associateBy { it.id }
                _cards.value = _cards.value.map { replacedMap[it.id] ?: it }.sortedBy { it.sortOrder }
                persistLocalNow()
            }
            firebaseManager.pushMetaState(_cards.value, _customPatterns.value, _taxSettings.value)
        }
    }

    fun updateCardPerformanceAdjustment(cardId: String, yearMonth: String, adjustmentAmount: Long) {
        repoScope.launch {
            mutex.withLock {
                _cards.value = _cards.value.map { card ->
                    if (card.id == cardId) {
                        val map = card.performanceAdjustments.toMutableMap()
                        if (adjustmentAmount == 0L) map.remove(yearMonth) else map[yearMonth] = adjustmentAmount
                        card.copy(performanceAdjustments = map)
                    } else card
                }
                persistLocalNow()
            }
            firebaseManager.pushMetaState(_cards.value, _customPatterns.value, _taxSettings.value)
        }
    }

    fun updateCardPrevMonthManualStatus(cardId: String, satisfiedTier: Int, forceManualOverride: Boolean) {
        repoScope.launch {
            mutex.withLock {
                _cards.value = _cards.value.map { card ->
                    if (card.id == cardId) {
                        card.copy(
                            initialPrevMonthSatisfiedTier = satisfiedTier,
                            useManualPrevMonthOverride = forceManualOverride
                        )
                    } else card
                }
                persistLocalNow()
            }
            firebaseManager.pushMetaState(_cards.value, _customPatterns.value, _taxSettings.value)
        }
    }

    fun addCustomPattern(pattern: CustomMessagePattern) {
        repoScope.launch {
            mutex.withLock {
                _customPatterns.value = listOf(pattern) + _customPatterns.value
                // 샘플/키워드에 4자리 카드번호(예: 0331, 8054)가 있으면 해당 카드의 식별번호도 자동 보강
                val extractedDigit = CardMessageParser.extractCardDigitTokens(
                    "${pattern.mustContainKeywords.joinToString(" ")} ${pattern.sampleMessage}"
                ).firstOrNull()
                if (!extractedDigit.isNullOrBlank()) {
                    _cards.value = _cards.value.map { card ->
                        if (card.id == pattern.cardId && card.cardNumberDigits.isBlank()) {
                            card.copy(cardNumberDigits = extractedDigit)
                        } else card
                    }
                }
                persistLocalNow()
            }
            firebaseManager.pushMetaState(_cards.value, _customPatterns.value, _taxSettings.value)
        }
    }

    fun deleteCustomPattern(patternId: String) {
        repoScope.launch {
            mutex.withLock {
                _customPatterns.value = _customPatterns.value.filterNot { it.id == patternId }
                persistLocalNow()
            }
            firebaseManager.pushMetaState(_cards.value, _customPatterns.value, _taxSettings.value)
        }
    }

    fun updateTaxSettings(newSettings: TaxSettings) {
        repoScope.launch {
            mutex.withLock {
                _taxSettings.value = newSettings
                persistLocalNow()
            }
            firebaseManager.pushMetaState(_cards.value, _customPatterns.value, _taxSettings.value)
        }
    }
}
