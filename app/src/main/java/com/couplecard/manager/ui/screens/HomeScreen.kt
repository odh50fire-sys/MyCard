package com.couplecard.manager.ui.screens

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.couplecard.manager.data.model.*
import com.couplecard.manager.ui.MainViewModel
import com.couplecard.manager.ui.theme.*
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun HomeScreen(
    viewModel: MainViewModel,
    onRequestSmsScan: () -> Unit,
    onNavigateToPerformance: () -> Unit,
    onNavigateToSettings: () -> Unit
) {
    val context = LocalContext.current
    val deviceOwner by viewModel.deviceOwner.collectAsState()
    val isFirstSetupDone by viewModel.isFirstSetupCompleted.collectAsState()
    val cards by viewModel.cards.collectAsState()
    val transactions by viewModel.transactions.collectAsState()
    val selectedYm by viewModel.selectedYearMonth.collectAsState()
    val ownerFilter by viewModel.ownerFilter.collectAsState()
    val isScanning by viewModel.isScanningSms.collectAsState()
    val lastScanSummary by viewModel.lastScanSummary.collectAsState()
    val syncStatus by viewModel.syncStatus.collectAsState()
    val pendingSharedText by viewModel.pendingSharedText.collectAsState()

    val ymStr = remember(selectedYm) { selectedYm.format(DateTimeFormatter.ofPattern("yyyy-MM")) }
    val selectedYear = selectedYm.year

    val filteredCards = remember(cards, ownerFilter) {
        cards.filter {
            when (ownerFilter) {
                OwnerFilter.ALL -> true
                OwnerFilter.DONGHO -> it.owner == CardOwner.DONGHO
                OwnerFilter.HEEJUNG -> it.owner == CardOwner.HEEJUNG
            }
        }
    }

    val filteredTxs = remember(transactions, ownerFilter) {
        transactions.filter {
            when (ownerFilter) {
                OwnerFilter.ALL -> true
                OwnerFilter.DONGHO -> it.owner == CardOwner.DONGHO
                OwnerFilter.HEEJUNG -> it.owner == CardOwner.HEEJUNG
            }
        }
    }

    val monthTotalSpend = remember(filteredTxs, ymStr) {
        filteredTxs.filter { it.yearMonth == ymStr }
            .sumOf { if (it.isCancelled) -it.amount else it.amount }
            .coerceAtLeast(0L)
    }

    val yearTotalSpend = remember(filteredTxs, selectedYear) {
        filteredTxs.filter { it.year == selectedYear }
            .sumOf { if (it.isCancelled) -it.amount else it.amount }
            .coerceAtLeast(0L)
    }

    val targetCardsList1 = remember(filteredCards) {
        filteredCards.filter { it.isTargetPerformanceList }.sortedBy { it.sortOrder }
    }

    val monthTxList = remember(filteredTxs, ymStr) {
        filteredTxs.filter { it.yearMonth == ymStr }.sortedByDescending { it.timestamp }
    }

    var showAddOrPasteDialog by remember { mutableStateOf(false) }
    var dialogInitialText by remember { mutableStateOf("") }
    var dialogInitialSource by remember { mutableStateOf("PASTE") }
    var editingTx by remember { mutableStateOf<CardTransaction?>(null) }
    var showTransactionDetails by remember { mutableStateOf(false) }
    var selectedDetailCardId by remember(ownerFilter, ymStr) { mutableStateOf<String?>(null) }
    var showClearAllConfirm by remember { mutableStateOf(false) }
    val notifEnabled = remember(isScanning, transactions.size) {
        viewModel.isNotificationListenerEnabled(context)
    }

    // 다른 앱(메시지, 카톡 등)에서 [공유 -> 부부 카드매니저]로 텍스트가 전달되면 즉시 다이얼로그 오픈!
    LaunchedEffect(pendingSharedText) {
        if (!pendingSharedText.isNullOrBlank()) {
            dialogInitialText = pendingSharedText.orEmpty()
            dialogInitialSource = "SHARE"
            showAddOrPasteDialog = true
            viewModel.consumeSharedText()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 0. 첫 실행 빠른 소유자 및 전월 실적 체크 안내 배너
            if (!isFirstSetupDone) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xFFEFF6FF)),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = "👋 처음 실행하셨나요? 이 스마트폰의 주인을 선택해 주세요",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = Color(0xFF1E3A8A)
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "선택한 주인 기준으로 문자·앱푸시를 자동 분류하며, 설정에서 각 카드의 지난달 실적 충족 여부와 Firebase 부부 연동을 켤 수 있습니다.",
                                fontSize = 12.sp,
                                color = SlateTextSecondary
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CardOwner.entries.forEach { owner ->
                                    val active = deviceOwner == owner
                                    FilterChip(
                                        selected = active,
                                        onClick = { viewModel.repository.setDeviceOwner(owner) },
                                        label = { Text("${owner.displayName} 폰") }
                                    )
                                }
                                Spacer(modifier = Modifier.weight(1f))
                                TextButton(onClick = {
                                    viewModel.repository.completeFirstSetup()
                                    onNavigateToSettings()
                                }) {
                                    Text("초기 설정 열기 →", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            // 1. 자동 메시지 데이터 수집 및 분석 카드 (+ 보조 공유/복붙)
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = CardWhite),
                    shape = RoundedCornerShape(18.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                StatusPill(
                                    text = "내 기기: ${deviceOwner.displayName}",
                                    bgColor = PrimaryBlueLight,
                                    textColor = PrimaryBlue
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                StatusPill(
                                    text = if (syncStatus.contains("실시간")) "☁️ 실시간 연동중" else "📱 로컬 모드",
                                    bgColor = if (syncStatus.contains("실시간")) EmeraldLight else Color(0xFFF1F5F9),
                                    textColor = if (syncStatus.contains("실시간")) EmeraldGreen else SlateTextSecondary
                                )
                            }
                            if (!notifEnabled) {
                                Text(
                                    text = "앱푸시 권한 켜기",
                                    fontSize = 11.sp,
                                    color = AmberWarn,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.clickable {
                                        runCatching {
                                            context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                                        }
                                    }
                                )
                            } else {
                                StatusPill("자동수집 ON", EmeraldLight, EmeraldGreen)
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Button(
                            onClick = onRequestSmsScan,
                            enabled = !isScanning,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            if (isScanning) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = Color.White,
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("내 폰 결제 문자 자동 분석 중...")
                            } else {
                                Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "${deviceOwner.displayName} 폰 메시지 수집 및 분석",
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = lastScanSummary,
                                fontSize = 11.sp,
                                color = SlateTextSecondary,
                                modifier = Modifier.weight(1f)
                            )
                            if (transactions.isNotEmpty()) {
                                TextButton(
                                    onClick = { showClearAllConfirm = true },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                    modifier = Modifier.height(26.dp)
                                ) {
                                    Text(
                                        text = "🗑️ 이용내역 일괄 삭제",
                                        fontSize = 11.sp,
                                        color = RoseRed,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 2. 부부 합산 / 오동호 / 이희정 필터 + 월 이동 바
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OwnerFilterBar(
                        selected = ownerFilter,
                        onSelect = { viewModel.setOwnerFilter(it) }
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { viewModel.changeMonth(-1) }) {
                            Icon(Icons.Default.ChevronLeft, contentDescription = "이전 달")
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.clickable { viewModel.resetToCurrentMonth() }
                        ) {
                            Text(
                                text = "${selectedYm.year}년 ${selectedYm.monthValue}월",
                                fontSize = 17.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = SlateTextPrimary
                            )
                            if (selectedYm != YearMonth.now()) {
                                Spacer(modifier = Modifier.width(6.dp))
                                StatusPill("이번 달로", PrimaryBlueLight, PrimaryBlue)
                            }
                        }
                        IconButton(onClick = { viewModel.changeMonth(1) }) {
                            Icon(Icons.Default.ChevronRight, contentDescription = "다음 달")
                        }
                    }
                }
            }

            // 3. 벤토 그리드: 이번 달 사용 합계 & 올해 누적 합계
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Card(
                        modifier = Modifier.weight(1f),
                        colors = CardDefaults.cardColors(containerColor = PrimaryBlue),
                        shape = RoundedCornerShape(18.dp)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = "${selectedYm.monthValue}월 사용 합계",
                                fontSize = 12.sp,
                                color = Color(0xFFBFDBFE)
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = formatWon(monthTotalSpend),
                                fontSize = 18.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "결제 ${monthTxList.size}건",
                                fontSize = 11.sp,
                                color = Color(0xFFDBEAFE)
                            )
                        }
                    }

                    Card(
                        modifier = Modifier.weight(1f),
                        colors = CardDefaults.cardColors(containerColor = CardWhite),
                        shape = RoundedCornerShape(18.dp),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = "${selectedYear}년 누적 사용액",
                                fontSize = 12.sp,
                                color = SlateTextSecondary
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = formatWon(yearTotalSpend),
                                fontSize = 18.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = SlateTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "${ownerFilter.label} 기준",
                                fontSize = 11.sp,
                                color = EmeraldGreen,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }

            // 4. 실적 관리 카드(리스트1) 충족 요약 섹션
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = CardWhite),
                    shape = RoundedCornerShape(18.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "🎯 실적필요 카드 현황 (${targetCardsList1.size}장)",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp
                                )
                                Text(
                                    text = "실적필요/실적제외 분류 및 정렬은 [관리]를 누르세요",
                                    fontSize = 11.sp,
                                    color = SlateTextSecondary
                                )
                            }
                            TextButton(onClick = onNavigateToPerformance) {
                                Text("관리 →", fontWeight = FontWeight.Bold)
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        targetCardsList1.forEachIndexed { idx, card ->
                            if (idx > 0) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(vertical = 10.dp),
                                    color = Color(0xFFF1F5F9)
                                )
                            }
                            val recognized = viewModel.repository.getRecognizedPerformanceSpend(card, ymStr)
                            Column {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        CardColorDot(card.colorHex)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = card.name,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = card.owner.displayName,
                                            fontSize = 11.sp,
                                            color = SlateTextSecondary
                                        )
                                    }

                                    when {
                                        card.tier1Target <= 0L -> StatusPill(
                                            text = "무실적 · ${formatWon(recognized)}",
                                            bgColor = Color(0xFFF1F5F9),
                                            textColor = SlateTextSecondary
                                        )
                                        card.tier2Target > 0L && recognized >= card.tier2Target -> StatusPill(
                                            text = "2차 달성 완료",
                                            bgColor = EmeraldLight,
                                            textColor = EmeraldGreen
                                        )
                                        recognized >= card.tier1Target -> StatusPill(
                                            text = if (card.tier2Target > 0L) "1차 달성" else "실적 달성 완료",
                                            bgColor = EmeraldLight,
                                            textColor = EmeraldGreen
                                        )
                                        else -> StatusPill(
                                            text = "${formatManWon(card.tier1Target - recognized)} 남음",
                                            bgColor = AmberLight,
                                            textColor = AmberWarn
                                        )
                                    }
                                }

                                if (card.tier1Target > 0L) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    MultiTierPerformanceBar(
                                        currentSpend = recognized,
                                        tier1 = card.tier1Target,
                                        tier2 = card.tier2Target,
                                        tier3 = card.tier3Target,
                                        accentColor = Color(card.colorHex)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 5. 해당 월 상세 결제 내역 토글 버튼 (클릭 시 먼저 카드 선택 UI 표시 -> 카드 선택 시 상세내역 표시)
            item {
                OutlinedButton(
                    onClick = {
                        showTransactionDetails = !showTransactionDetails
                        if (!showTransactionDetails) {
                            selectedDetailCardId = null
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(
                        imageVector = if (showTransactionDetails) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (showTransactionDetails) {
                            "🧾 ${selectedYm.monthValue}월 결제내역 상세 접기 (${monthTxList.size}건)"
                        } else {
                            "🧾 ${selectedYm.monthValue}월 결제내역 상세 보기 (${monthTxList.size}건)"
                        },
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                }
            }

            if (showTransactionDetails) {
                // Step 1: 카드 선택 UI
                item {
                    val txGroupedByCard = remember(monthTxList) { monthTxList.groupBy { it.cardId } }
                    val cardsForSelection = remember(filteredCards, txGroupedByCard) {
                        filteredCards.sortedByDescending { (txGroupedByCard[it.id]?.size ?: 0) }
                    }

                    Card(
                        colors = CardDefaults.cardColors(containerColor = CardWhite),
                        shape = RoundedCornerShape(16.dp),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "💳 상세 내역을 볼 카드를 선택하세요",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = SlateTextPrimary
                                )
                                if (transactions.isNotEmpty()) {
                                    TextButton(
                                        onClick = { showClearAllConfirm = true },
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                        modifier = Modifier.height(26.dp)
                                    ) {
                                        Text("전체 일괄 삭제", fontSize = 11.sp, color = RoseRed, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            if (monthTxList.isEmpty()) {
                                Text(
                                    text = "${selectedYm.monthValue}월에 수집된 결제 내역이 없습니다.",
                                    fontSize = 12.sp,
                                    color = SlateTextSecondary
                                )
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    cardsForSelection.forEach { card ->
                                        val cardTxs = txGroupedByCard[card.id].orEmpty()
                                        if (cardTxs.isNotEmpty()) {
                                            val cardSum = cardTxs.sumOf { if (it.isCancelled) -it.amount else it.amount }.coerceAtLeast(0L)
                                            val isSelected = selectedDetailCardId == card.id
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .background(if (isSelected) PrimaryBlueLight else Color(0xFFF8FAFC))
                                                    .clickable {
                                                        selectedDetailCardId = if (isSelected) null else card.id
                                                    }
                                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    CardColorDot(card.colorHex)
                                                    Spacer(modifier = Modifier.width(8.dp))
                                                    Column {
                                                        Text(
                                                            text = card.name,
                                                            fontSize = 13.sp,
                                                            fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                                            color = if (isSelected) PrimaryBlue else SlateTextPrimary,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        Text(
                                                            text = "${card.owner.displayName} · ${cardTxs.size}건",
                                                            fontSize = 11.sp,
                                                            color = SlateTextSecondary
                                                        )
                                                    }
                                                }
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Text(
                                                        text = formatWon(cardSum),
                                                        fontSize = 13.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = if (isSelected) PrimaryBlue else SlateTextPrimary
                                                    )
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Icon(
                                                        imageVector = if (isSelected) Icons.Default.KeyboardArrowUp else Icons.Default.ChevronRight,
                                                        contentDescription = null,
                                                        tint = if (isSelected) PrimaryBlue else SlateTextSecondary,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    // 카드 전체 보기 옵션 버튼 (맨 아래 보조 옵션)
                                    val allSelected = selectedDetailCardId == "__ALL__"
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(if (allSelected) PrimaryBlueLight else Color(0xFFF1F5F9))
                                            .clickable {
                                                selectedDetailCardId = if (allSelected) null else "__ALL__"
                                            }
                                            .padding(horizontal = 12.dp, vertical = 9.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "📋 전체 카드 내역 한꺼번에 보기 (${monthTxList.size}건)",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (allSelected) PrimaryBlue else SlateTextSecondary
                                        )
                                        Icon(
                                            imageVector = if (allSelected) Icons.Default.KeyboardArrowUp else Icons.Default.ChevronRight,
                                            contentDescription = null,
                                            tint = if (allSelected) PrimaryBlue else SlateTextSecondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Step 2: 카드를 선택한 경우에만 해당 카드 상세 내역 표시!
                val selectedCardTxList = remember(monthTxList, selectedDetailCardId) {
                    when (selectedDetailCardId) {
                        null -> emptyList()
                        "__ALL__" -> monthTxList
                        else -> monthTxList.filter { it.cardId == selectedDetailCardId }
                    }
                }

                if (selectedDetailCardId != null) {
                    val selectedCardName = if (selectedDetailCardId == "__ALL__") {
                        "전체 카드"
                    } else {
                        cards.find { it.id == selectedDetailCardId }?.name ?: "선택 카드"
                    }

                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "📌 $selectedCardName 상세 (${selectedCardTxList.size}건)",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = PrimaryBlue
                            )
                            Text(
                                text = "내역 탭하여 수정 / 실적제외",
                                fontSize = 11.sp,
                                color = SlateTextSecondary
                            )
                        }
                    }

                    items(selectedCardTxList, key = { it.id }) { tx ->
                        val card = cards.find { it.id == tx.cardId }
                        val timeLabel = remember(tx.timestamp) {
                            Instant.ofEpochMilli(tx.timestamp).atZone(ZoneId.systemDefault())
                                .format(DateTimeFormatter.ofPattern("MM/dd HH:mm"))
                        }
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { editingTx = tx },
                            colors = CardDefaults.cardColors(containerColor = CardWhite),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = "${tx.category.emoji} ${tx.merchant}",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 14.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (tx.isCancelled) {
                                            Spacer(modifier = Modifier.width(6.dp))
                                            StatusPill("승인취소", RoseLight, RoseRed)
                                        }
                                        if (tx.excludeFromPerformance) {
                                            Spacer(modifier = Modifier.width(6.dp))
                                            StatusPill("실적제외", AmberLight, AmberWarn)
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Text(
                                        text = "$timeLabel · ${card?.name ?: "미지정 카드"} (${tx.owner.displayName})",
                                        fontSize = 11.sp,
                                        color = SlateTextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = (if (tx.isCancelled) "-" else "") + formatWon(tx.amount),
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 14.sp,
                                        color = if (tx.isCancelled) RoseRed else SlateTextPrimary
                                    )
                                    if (tx.estimatedBenefitAmount > 0L && !tx.isCancelled) {
                                        Text(
                                            text = "혜택 +${formatWon(tx.estimatedBenefitAmount)}",
                                            fontSize = 11.sp,
                                            color = EmeraldGreen,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showClearAllConfirm) {
        AlertDialog(
            onDismissRequest = { showClearAllConfirm = false },
            title = { Text("수집된 이용내역 일괄 삭제", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "현재 저장된 모든 카드 이용내역(${transactions.size}건)을 삭제하시겠습니까?\n삭제 후에는 카드 번호·패턴 설정을 확인하고 [메시지 수집 및 분석]을 다시 실행할 수 있습니다."
                )
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = RoseRed),
                    onClick = {
                        viewModel.clearAllTransactions()
                        showClearAllConfirm = false
                    }
                ) {
                    Text("전체 삭제")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearAllConfirm = false }) { Text("취소") }
            }
        )
    }

    if (showAddOrPasteDialog) {
        AddOrPasteTransactionDialog(
            viewModel = viewModel,
            cards = cards,
            defaultOwner = deviceOwner,
            initialPasteText = dialogInitialText,
            initialSource = dialogInitialSource,
            onDismiss = {
                showAddOrPasteDialog = false
                dialogInitialText = ""
            }
        )
    }

    editingTx?.let { tx ->
        EditTransactionDialog(
            tx = tx,
            cards = cards,
            onToggleExclude = {
                viewModel.repository.toggleTransactionPerformanceExclude(tx.id)
                editingTx = null
            },
            onSaveUpdated = { updated ->
                viewModel.repository.addOrUpdateManualTransaction(updated)
                editingTx = null
            },
            onDelete = {
                viewModel.repository.deleteTransaction(tx.id)
                editingTx = null
            },
            onDismiss = { editingTx = null }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddOrPasteTransactionDialog(
    viewModel: MainViewModel,
    cards: List<CardProfile>,
    defaultOwner: CardOwner,
    initialPasteText: String = "",
    initialSource: String = "PASTE",
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var tabIndex by remember { mutableIntStateOf(0) } // 0: 문자/알림 복붙, 1: 직접 수동 입력
    var pasteText by remember(initialPasteText) { mutableStateOf(initialPasteText) }
    var autoDetectCard by remember { mutableStateOf(true) }
    val ownerCards = remember(cards, defaultOwner) {
        cards.filter { it.owner == defaultOwner } + cards.filter { it.owner != defaultOwner }
    }
    var selectedCard by remember { mutableStateOf(ownerCards.firstOrNull()) }
    var saveAsPattern by remember { mutableStateOf(false) }
    var keywordHint by remember { mutableStateOf("") }
    var feedbackMsg by remember { mutableStateOf<String?>(null) }

    val previewResult = remember(pasteText, autoDetectCard, selectedCard, cards, defaultOwner) {
        if (pasteText.isBlank()) null
        else viewModel.previewParsedMessage(
            rawText = pasteText,
            forcedCardId = if (autoDetectCard) null else selectedCard?.id
        )
    }

    // 수동 입력 상태
    var manualMerchant by remember { mutableStateOf("") }
    var manualAmount by remember { mutableStateOf("") }
    var manualCategory by remember { mutableStateOf(BenefitCategory.DINING) }
    var manualExcludePerf by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (initialSource == "SHARE") "공유받은 결제 메시지 등록" else "결제 내역 추가 & 문자 복붙 인식",
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TabRow(selectedTabIndex = tabIndex) {
                    Tab(selected = tabIndex == 0, onClick = { tabIndex = 0 }, text = { Text("공유 · 문자복붙") })
                    Tab(selected = tabIndex == 1, onClick = { tabIndex = 1 }, text = { Text("직접 입력") })
                }

                if (tabIndex == 0) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val clip = viewModel.readClipboardText(context)
                                if (clip.isNotBlank()) pasteText = clip
                                else feedbackMsg = "클립보드에 복사된 텍스트가 없습니다."
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("📋 클립보드 불러오기", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        if (pasteText.isNotEmpty()) {
                            OutlinedButton(
                                onClick = { pasteText = "" }
                            ) {
                                Text("비우기", fontSize = 11.sp)
                            }
                        }
                    }

                    OutlinedTextField(
                        value = pasteText,
                        onValueChange = {
                            pasteText = it
                            feedbackMsg = null
                        },
                        label = { Text("결제 문자 · 카톡 알림 붙여넣기 (여러 건 가능)") },
                        placeholder = { Text("[KB국민카드] 오동호님 12/09 15,000원 일시불 GS칼텍스") },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (previewResult != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(EmeraldLight)
                                .padding(10.dp)
                        ) {
                            Column {
                                Text(
                                    text = "✅ 자동 인식 미리보기",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = EmeraldGreen
                                )
                                Text(
                                    text = "${previewResult.card.name} · ${previewResult.category.emoji} ${previewResult.merchant} · ${formatWon(previewResult.amount)}" +
                                        if (previewResult.isCancelled) " (승인취소)" else "",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF064E3B)
                                )
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = autoDetectCard, onCheckedChange = { autoDetectCard = it })
                        Text("카드 자동 판별 (해제 시 아래에서 직접 지정)", fontSize = 12.sp)
                    }

                    if (!autoDetectCard && selectedCard != null) {
                        CardDropdownSelector(
                            cards = ownerCards,
                            selected = selectedCard!!,
                            onSelect = { selectedCard = it }
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = saveAsPattern, onCheckedChange = { saveAsPattern = it })
                        Text("앞으로도 이 형태 메시지를 자동 인식 패턴으로 저장", fontSize = 12.sp)
                    }

                    if (saveAsPattern) {
                        OutlinedTextField(
                            value = keywordHint,
                            onValueChange = { keywordHint = it },
                            label = { Text("식별 키워드 (비워두면 자동 추출)") },
                            placeholder = { Text("예: 새마을금고, 체크승인") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    feedbackMsg?.let {
                        Text(it, fontSize = 12.sp, color = RoseRed)
                    }
                } else {
                    selectedCard?.let { current ->
                        CardDropdownSelector(
                            cards = ownerCards,
                            selected = current,
                            onSelect = { selectedCard = it }
                        )
                    }
                    OutlinedTextField(
                        value = manualMerchant,
                        onValueChange = { manualMerchant = it },
                        label = { Text("가맹점명 / 사용처") },
                        placeholder = { Text("예: 코스트코 대구혁신점") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = manualAmount,
                        onValueChange = { manualAmount = it.filter { ch -> ch.isDigit() } },
                        label = { Text("결제 금액 (원)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    CategoryDropdownSelector(
                        selected = manualCategory,
                        onSelect = { manualCategory = it }
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = manualExcludePerf, onCheckedChange = { manualExcludePerf = it })
                        Text("전월 실적 산정에서 제외 (세금·상품권 등)", fontSize = 12.sp)
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                if (tabIndex == 0) {
                    viewModel.pasteAndIngestMessage(
                        rawMessage = pasteText,
                        selectedCardId = if (autoDetectCard) null else selectedCard?.id,
                        registerAsPattern = saveAsPattern,
                        customKeywordHint = keywordHint,
                        source = initialSource
                    ) { ok, msg ->
                        if (ok) {
                            viewModel.showToast(msg)
                            onDismiss()
                        } else {
                            feedbackMsg = msg
                            autoDetectCard = false
                        }
                    }
                } else {
                    val amt = manualAmount.toLongOrNull() ?: 0L
                    val card = selectedCard
                    if (amt > 0L && card != null) {
                        viewModel.addManualTransaction(
                            card = card,
                            amount = amt,
                            merchant = manualMerchant,
                            category = manualCategory,
                            excludeFromPerformance = manualExcludePerf
                        )
                        onDismiss()
                    }
                }
            }) {
                Text(if (tabIndex == 0) "분석 및 등록" else "내역 저장")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("닫기") }
        }
    )
}

@Composable
fun EditTransactionDialog(
    tx: CardTransaction,
    cards: List<CardProfile>,
    onToggleExclude: () -> Unit,
    onSaveUpdated: (CardTransaction) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    var merchant by remember { mutableStateOf(tx.merchant) }
    var amountText by remember { mutableStateOf(tx.amount.toString()) }
    var selectedCard by remember { mutableStateOf(cards.find { it.id == tx.cardId } ?: cards.firstOrNull()) }
    var selectedCategory by remember { mutableStateOf(tx.category) }
    var isCancelled by remember { mutableStateOf(tx.isCancelled) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("결제 내역 수정 · 실적 제외 관리", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onToggleExclude,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (tx.excludeFromPerformance) "✅ 현재: 실적 제외됨 (탭하여 실적 포함으로 변경)"
                        else "⚠️ 탭하여 '전월 실적 제외 건'으로 체크",
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                }

                selectedCard?.let { card ->
                    CardDropdownSelector(cards = cards, selected = card, onSelect = { selectedCard = it })
                }

                OutlinedTextField(
                    value = merchant,
                    onValueChange = { merchant = it },
                    label = { Text("가맹점명") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it.filter { c -> c.isDigit() } },
                    label = { Text("결제 금액 (원)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                CategoryDropdownSelector(selected = selectedCategory, onSelect = { selectedCategory = it })

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = isCancelled, onCheckedChange = { isCancelled = it })
                    Text("결제 취소(환불) 건으로 처리", fontSize = 12.sp)
                }

                if (tx.rawMessage.isNotBlank()) {
                    Text(
                        text = "원문: ${tx.rawMessage}",
                        fontSize = 11.sp,
                        color = SlateTextSecondary
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val newAmt = amountText.toLongOrNull() ?: tx.amount
                val newCard = selectedCard
                onSaveUpdated(
                    tx.copy(
                        cardId = newCard?.id ?: tx.cardId,
                        owner = newCard?.owner ?: tx.owner,
                        merchant = merchant.ifBlank { tx.merchant },
                        amount = newAmt,
                        category = selectedCategory,
                        isCancelled = isCancelled
                    )
                )
            }) {
                Text("저장")
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onDelete) {
                    Text("삭제", color = RoseRed)
                }
                TextButton(onClick = onDismiss) {
                    Text("취소")
                }
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CardDropdownSelector(
    cards: List<CardProfile>,
    selected: CardProfile,
    onSelect: (CardProfile) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = !expanded }
    ) {
        OutlinedTextField(
            value = "${selected.name} (${selected.owner.displayName})",
            onValueChange = {},
            readOnly = true,
            label = { Text("결제 카드 선택") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier
                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                .fillMaxWidth()
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            cards.forEach { card ->
                DropdownMenuItem(
                    text = { Text("${card.name} (${card.owner.displayName})") },
                    onClick = {
                        onSelect(card)
                        expanded = false
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoryDropdownSelector(
    selected: BenefitCategory,
    onSelect: (BenefitCategory) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = !expanded }
    ) {
        OutlinedTextField(
            value = "${selected.emoji} ${selected.label}",
            onValueChange = {},
            readOnly = true,
            label = { Text("업종 분류") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier
                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                .fillMaxWidth()
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            BenefitCategory.entries.forEach { cat ->
                DropdownMenuItem(
                    text = { Text("${cat.emoji} ${cat.label}") },
                    onClick = {
                        onSelect(cat)
                        expanded = false
                    }
                )
            }
        }
    }
}
