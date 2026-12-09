package com.couplecard.manager.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.couplecard.manager.data.model.*
import com.couplecard.manager.data.remote.FirebaseSyncManager
import com.couplecard.manager.domain.parser.CardMessageParser
import com.couplecard.manager.ui.MainViewModel
import com.couplecard.manager.ui.theme.*
import java.util.UUID

@Composable
fun SettingsScreen(
    viewModel: MainViewModel,
    onRequestSmsPermission: () -> Unit
) {
    val context = LocalContext.current
    val deviceOwner by viewModel.deviceOwner.collectAsState()
    val collectOnlyOwner by viewModel.collectOnlyDeviceOwnerCards.collectAsState()
    val cards by viewModel.cards.collectAsState()
    val transactions by viewModel.transactions.collectAsState()
    val customPatterns by viewModel.customPatterns.collectAsState()
    val firebaseConfig by viewModel.firebaseConfig.collectAsState()
    val syncStatus by viewModel.syncStatus.collectAsState()

    var editingCard by remember { mutableStateOf<CardProfile?>(null) }
    var isCreatingNewCard by remember { mutableStateOf(false) }
    var deletingCardTarget by remember { mutableStateOf<CardProfile?>(null) }
    var showPatternRegisterDialog by remember { mutableStateOf(false) }
    var showFirebaseSetupDialog by remember { mutableStateOf(false) }
    var showClearAllTxConfirm by remember { mutableStateOf(false) }

    val performanceCards = remember(cards) {
        cards.filter { it.tier1Target > 0L }.sortedBy { it.sortOrder }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. 내 스마트폰 소유자 & 문자/알림 자동 수집 권한 설정
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = CardWhite),
                shape = RoundedCornerShape(18.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("📱 1. 내 기기 사용자 및 자동 수집 권한", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "내 폰에서는 내 명의 카드 문자를, 와이프 폰에서는 와이프 명의 카드 문자를 우선 매칭합니다.",
                        fontSize = 12.sp,
                        color = SlateTextSecondary
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CardOwner.entries.forEach { owner ->
                            FilterChip(
                                selected = deviceOwner == owner,
                                onClick = {
                                    viewModel.repository.setDeviceOwner(owner)
                                    viewModel.repository.completeFirstSetup()
                                    viewModel.showToast("이 스마트폰 사용자가 [${owner.displayName}] 님으로 설정되었습니다.")
                                },
                                label = { Text("${owner.displayName} 스마트폰", fontWeight = FontWeight.Bold) }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onRequestSmsPermission,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("문자(SMS) 권한 허용", fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = {
                                runCatching {
                                    context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("앱푸시 알림 접근 허용", fontSize = 12.sp)
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "💡 만약 스위치가 회색으로 잠겨 있으면: 폰 [설정 → 애플리케이션 → 부부 카드매니저 → 우측 상단 ⋮ → 제한된 설정 허용]을 한 번 눌러주세요.",
                        fontSize = 11.sp,
                        color = AmberWarn
                    )

                    HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp), color = Color(0xFFF1F5F9))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "내 기기(${deviceOwner.displayName}) 소유 카드만 자동 수집",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                            Text(
                                text = "켜두면 내 폰에서 배우자 명의 카드가 기본 규칙으로 잘못 수집되지 않습니다. (직접 패턴 등록한 카드는 예외)",
                                fontSize = 11.sp,
                                color = SlateTextSecondary
                            )
                        }
                        Switch(
                            checked = collectOnlyOwner,
                            onCheckedChange = {
                                viewModel.repository.setCollectOnlyDeviceOwnerCards(it)
                            }
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    OutlinedButton(
                        onClick = { showClearAllTxConfirm = true },
                        enabled = transactions.isNotEmpty(),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null, tint = RoseRed, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "수집된 이용내역 일괄 삭제 (${transactions.size}건)",
                            color = if (transactions.isNotEmpty()) RoseRed else SlateTextSecondary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }

        // 2. 실시간 부부 데이터 연동 설정 (Google Firebase 무료 DB + 카카오 로컬 보조키)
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
                        Text("☁️ 2. 부부 실시간 데이터 연동 (Firebase)", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                        StatusPill(
                            text = if (firebaseConfig.enabled) "ON" else "OFF",
                            bgColor = if (firebaseConfig.enabled) EmeraldLight else Color(0xFFF1F5F9),
                            textColor = if (firebaseConfig.enabled) EmeraldGreen else SlateTextSecondary
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "상태: $syncStatus",
                        fontSize = 12.sp,
                        color = if (syncStatus.contains("실시간")) EmeraldGreen else SlateTextSecondary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { showFirebaseSetupDialog = true },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("연동 설정 / 코드 붙여넣기", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }

                        if (firebaseConfig.projectId.isNotBlank() && firebaseConfig.apiKey.isNotBlank()) {
                            OutlinedButton(
                                onClick = {
                                    val shareCode = FirebaseSyncManager.exportCoupleShareCode(firebaseConfig)
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("CoupleCardSync", shareCode))
                                    viewModel.showToast("부부 연동 코드가 복사되었습니다! 카톡으로 배우자에게 보내 붙여넣으세요.")
                                }
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("코드복사", fontSize = 12.sp)
                            }
                        }
                    }

                    if (firebaseConfig.enabled) {
                        Spacer(modifier = Modifier.height(6.dp))
                        TextButton(
                            onClick = {
                                viewModel.repository.syncAllLocalToCloud()
                                viewModel.showToast("현재 폰의 전체 카드 및 결제 내역을 클라우드에 동기화했습니다.")
                            }
                        ) {
                            Text("🔄 지금 전체 데이터 클라우드 강제 동기화", fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        // 3. APK 첫 사용 시 각 카드별 이전 달 실적 충족 여부 체크
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = CardWhite),
                shape = RoundedCornerShape(18.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("✅ 3. 이전 달 실적 충족 여부 체크 (첫 달/수동 설정)", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "앱 설치 직후 지난달 문자 데이터가 없을 때 아래 체크 상태를 기준으로 [혜택상세]와 [혜택찾기]가 작동합니다. '고정'을 켜면 문자 내역과 무관하게 선택한 구간으로 강제 유지됩니다.",
                        fontSize = 11.sp,
                        color = SlateTextSecondary
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    performanceCards.forEachIndexed { index, card ->
                        if (index > 0) {
                            HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp), color = Color(0xFFF1F5F9))
                        }
                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${card.name} (${card.owner.displayName})",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    modifier = Modifier.weight(1f)
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("수동고정", fontSize = 11.sp, color = SlateTextSecondary)
                                    Switch(
                                        checked = card.useManualPrevMonthOverride,
                                        onCheckedChange = { checked ->
                                            viewModel.repository.updateCardPrevMonthManualStatus(
                                                cardId = card.id,
                                                satisfiedTier = card.initialPrevMonthSatisfiedTier,
                                                forceManualOverride = checked
                                            )
                                        }
                                    )
                                }
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                val maxTier = when {
                                    card.tier3Target > 0L -> 3
                                    card.tier2Target > 0L -> 2
                                    else -> 1
                                }
                                (0..maxTier).forEach { tier ->
                                    val label = when (tier) {
                                        0 -> "미충족"
                                        1 -> if (maxTier == 1) "충족(${formatManWon(card.tier1Target)})" else "1차(${formatManWon(card.tier1Target)})"
                                        2 -> "2차(${formatManWon(card.tier2Target)})"
                                        else -> "3차(${formatManWon(card.tier3Target)})"
                                    }
                                    FilterChip(
                                        selected = card.initialPrevMonthSatisfiedTier == tier,
                                        onClick = {
                                            viewModel.repository.updateCardPrevMonthManualStatus(
                                                cardId = card.id,
                                                satisfiedTier = tier,
                                                forceManualOverride = card.useManualPrevMonthOverride
                                            )
                                        },
                                        label = { Text(label, fontSize = 11.sp) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 4. 문자 복사·붙여넣기 커스텀 패턴 등록 관리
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
                        Column(modifier = Modifier.weight(1f)) {
                            Text("✉️ 4. 카드별 문자 패턴 직접 복붙 등록", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                            Text(
                                text = "12종 기본 파서 외에 추가 인식 패턴을 메시지 복사·붙여넣기로 등록합니다.",
                                fontSize = 11.sp,
                                color = SlateTextSecondary
                            )
                        }
                        Button(onClick = { showPatternRegisterDialog = true }) {
                            Text("+ 패턴 등록", fontSize = 12.sp)
                        }
                    }

                    if (customPatterns.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        customPatterns.forEach { pat ->
                            val cName = cards.find { it.id == pat.cardId }?.name ?: "삭제된 카드"
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("$cName · 키워드: ${pat.mustContainKeywords.joinToString()}", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    Text(pat.sampleMessage.replace("\n", " "), fontSize = 11.sp, color = SlateTextSecondary, maxLines = 1)
                                }
                                IconButton(onClick = { viewModel.repository.deleteCustomPattern(pat.id) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "패턴 삭제", tint = RoseRed)
                                }
                            }
                        }
                    }
                }
            }
        }

        // 5. 보유 카드 관리 (신규 카드 추가 · 수정 · 삭제)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "💳 5. 보유 카드 등록 · 수정 · 삭제 (${cards.size}장)",
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 15.sp
                )
                Button(
                    onClick = {
                        isCreatingNewCard = true
                        editingCard = CardProfile(
                            id = "custom_${UUID.randomUUID().toString().take(8)}",
                            owner = deviceOwner,
                            cardType = CardType.CREDIT,
                            colorHex = 0xFF1D4ED8,
                            isTargetPerformanceList = true
                        )
                    }
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("신규 카드 등록", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        items(cards, key = { "SET_${it.id}" }) { card ->
            Card(
                colors = CardDefaults.cardColors(containerColor = CardWhite),
                shape = RoundedCornerShape(14.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        CardColorDot(card.colorHex, sizeDp = 12)
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(card.name, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            val perfDesc = if (card.tier1Target <= 0L) "무실적" else "실적 ${formatManWon(card.tier1Target)}"
                            val digitTag = if (card.cardNumberDigits.isNotBlank()) " · 끝/식별(${card.cardNumberDigits})" else ""
                            Text(
                                text = "${card.owner.displayName} · ${card.issuer}$digitTag · ${card.cardType.label} · $perfDesc",
                                fontSize = 11.sp,
                                color = SlateTextSecondary
                            )
                        }
                    }

                    Row {
                        IconButton(onClick = {
                            isCreatingNewCard = false
                            editingCard = card
                        }) {
                            Icon(Icons.Default.Edit, contentDescription = "수정", tint = PrimaryBlue)
                        }
                        IconButton(onClick = { deletingCardTarget = card }) {
                            Icon(Icons.Default.Delete, contentDescription = "삭제", tint = RoseRed)
                        }
                    }
                }
            }
        }
    }

    // 삭제 확인 다이얼로그
    deletingCardTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingCardTarget = null },
            title = { Text("보유 카드 삭제", fontWeight = FontWeight.Bold) },
            text = { Text("[${target.name}] 카드를 목록에서 삭제하시겠습니까?") },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = RoseRed),
                    onClick = {
                        viewModel.repository.deleteCard(target.id)
                        deletingCardTarget = null
                        viewModel.showToast("[${target.name}] 카드가 삭제되었습니다.")
                    }
                ) {
                    Text("삭제")
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingCardTarget = null }) { Text("취소") }
            }
        )
    }

    // 신규 카드 등록 / 기존 카드 편집 다이얼로그
    editingCard?.let { card ->
        CardEditorDialog(
            initial = card,
            isNew = isCreatingNewCard,
            onSave = { saved ->
                viewModel.repository.upsertCard(saved)
                editingCard = null
                viewModel.showToast("[${saved.name}] 카드 정보가 저장되었습니다.")
            },
            onDismiss = { editingCard = null }
        )
    }

    // 문자 패턴 복붙 전용 등록 다이얼로그
    if (showPatternRegisterDialog && cards.isNotEmpty()) {
        PatternPasteRegisterDialog(
            cards = cards,
            defaultOwner = deviceOwner,
            onSavePattern = { pattern ->
                viewModel.repository.addCustomPattern(pattern)
                showPatternRegisterDialog = false
                viewModel.showToast("새 문자 인식 패턴이 등록되었습니다.")
            },
            onDismiss = { showPatternRegisterDialog = false }
        )
    }

    // Firebase 실시간 연동 & 카카오 로컬 API 보조키 설정 다이얼로그
    if (showFirebaseSetupDialog) {
        FirebaseConfigDialog(
            current = firebaseConfig,
            onSave = { updated ->
                viewModel.repository.updateFirebaseConfig(updated, pushAllExisting = true)
                showFirebaseSetupDialog = false
                viewModel.showToast("데이터 연동 설정이 반영되었습니다.")
            },
            onDismiss = { showFirebaseSetupDialog = false }
        )
    }

    if (showClearAllTxConfirm) {
        AlertDialog(
            onDismissRequest = { showClearAllTxConfirm = false },
            title = { Text("수집된 이용내역 전체 일괄 삭제", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "현재 저장된 모든 이용내역(${transactions.size}건)을 삭제하시겠습니까?\n삭제 후 메인 화면에서 [메시지 수집 및 분석]을 누르면 수정된 카드번호 4자리/패턴 규칙으로 다시 깨끗하게 수집됩니다."
                )
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = RoseRed),
                    onClick = {
                        viewModel.clearAllTransactions()
                        showClearAllTxConfirm = false
                    }
                ) {
                    Text("전체 삭제")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearAllTxConfirm = false }) { Text("취소") }
            }
        )
    }
}

@Composable
private fun PatternPasteRegisterDialog(
    cards: List<CardProfile>,
    defaultOwner: CardOwner,
    onSavePattern: (CustomMessagePattern) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sorted = remember(cards, defaultOwner) {
        cards.filter { it.owner == defaultOwner } + cards.filter { it.owner != defaultOwner }
    }
    var selectedCard by remember { mutableStateOf(sorted.first()) }
    var sampleMsg by remember { mutableStateOf("") }
    var keywordsInput by remember { mutableStateOf("") }
    var userEditedKeywords by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("카드 문자 패턴 복사·붙여넣기 등록", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CardDropdownSelector(
                    cards = sorted,
                    selected = selectedCard,
                    onSelect = {
                        selectedCard = it
                        if (!userEditedKeywords && sampleMsg.isNotBlank()) {
                            keywordsInput = CardMessageParser.suggestKeywordsFromSample(sampleMsg, it).joinToString(", ")
                        }
                    }
                )
                OutlinedButton(
                    onClick = {
                        runCatching {
                            val smsIntent = Intent(Intent.ACTION_MAIN).apply {
                                addCategory(Intent.CATEGORY_APP_MESSAGING)
                            }
                            context.startActivity(smsIntent)
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("💬 메시지 앱 열어서 카드 문자 복사하기", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                OutlinedTextField(
                    value = sampleMsg,
                    onValueChange = {
                        sampleMsg = it
                        if (!userEditedKeywords) {
                            keywordsInput = if (it.isBlank()) "" else {
                                CardMessageParser.suggestKeywordsFromSample(it, selectedCard).joinToString(", ")
                            }
                        }
                    },
                    label = { Text("카드사에서 받은 실제 문자/알림 붙여넣기") },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = keywordsInput,
                    onValueChange = {
                        keywordsInput = it
                        userEditedKeywords = it.isNotBlank()
                    },
                    label = { Text("필수 포함 키워드 (자동 추출됨 · 쉼표 구분)") },
                    placeholder = { Text("예: 삼성0331 또는 KB국민카드, 8054") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "💡 카드번호 4자리(예: 0331, 8054)가 포함되면 같은 카드사의 다른 번호(예: 7202, 0477)와 엄격히 구분됩니다.",
                    fontSize = 11.sp,
                    color = PrimaryBlue
                )
            }
        },
        confirmButton = {
            Button(
                enabled = sampleMsg.isNotBlank(),
                onClick = {
                    val pattern = CardMessageParser.buildCustomPatternFromSample(
                        sampleMessage = sampleMsg,
                        card = selectedCard,
                        customKeywordInput = keywordsInput
                    )
                    onSavePattern(pattern)
                }
            ) {
                Text("패턴 등록 완료")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("취소") }
        }
    )
}

@Composable
private fun FirebaseConfigDialog(
    current: FirebaseSyncConfig,
    onSave: (FirebaseSyncConfig) -> Unit,
    onDismiss: () -> Unit
) {
    var enabled by remember { mutableStateOf(current.enabled || current.projectId.isBlank()) }
    var quickPaste by remember { mutableStateOf("") }
    var projectId by remember { mutableStateOf(current.projectId) }
    var apiKey by remember { mutableStateOf(current.apiKey) }
    var appId by remember { mutableStateOf(current.applicationId) }
    var roomCode by remember { mutableStateOf(current.coupleRoomCode.ifBlank { "dongho-heejung-card" }) }
    var kakaoKey by remember { mutableStateOf(current.kakaoRestApiKey) }
    var parseNotice by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("무료 Google Firebase 실시간 연동 설정", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("실시간 클라우드 동기화 활성화", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Switch(checked = enabled, onCheckedChange = { enabled = it })
                }

                OutlinedTextField(
                    value = quickPaste,
                    onValueChange = { text ->
                        quickPaste = text
                        FirebaseSyncManager.parseFlexibleConfigInput(text, roomCode, kakaoKey)?.let { parsed ->
                            projectId = parsed.projectId
                            apiKey = parsed.apiKey
                            appId = parsed.applicationId
                            roomCode = parsed.coupleRoomCode
                            if (parsed.kakaoRestApiKey.isNotBlank()) kakaoKey = parsed.kakaoRestApiKey
                            enabled = true
                            parseNotice = "✅ 연동 정보가 자동으로 추출되었습니다! 아래 [저장 및 연결]을 누르세요."
                        }
                    },
                    label = { Text("원터치 붙여넣기 (COUPLE_SYNC 코드 / firebaseConfig / google-services.json)") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )

                parseNotice?.let {
                    Text(it, fontSize = 11.sp, color = EmeraldGreen, fontWeight = FontWeight.Bold)
                }

                OutlinedTextField(
                    value = projectId,
                    onValueChange = { projectId = it.trim() },
                    label = { Text("Firebase Project ID") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it.trim() },
                    label = { Text("Firebase API Key") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = roomCode,
                    onValueChange = { roomCode = it.trim() },
                    label = { Text("부부 공유 방 코드 (두 폰이 동일하게 입력)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                OutlinedTextField(
                    value = kakaoKey,
                    onValueChange = { kakaoKey = it.trim() },
                    label = { Text("(선택) 카카오 REST API 키 · 혜택찾기 상호→업종 자동변환") },
                    placeholder = { Text("비워두어도 기본 키워드 검색은 100% 작동합니다") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                onSave(
                    FirebaseSyncConfig(
                        enabled = enabled && projectId.isNotBlank() && apiKey.isNotBlank(),
                        projectId = projectId,
                        apiKey = apiKey,
                        applicationId = appId.ifBlank { "1:000000000000:web:couplecard" },
                        coupleRoomCode = roomCode.ifBlank { "dongho-heejung-card" },
                        kakaoRestApiKey = kakaoKey
                    )
                )
            }) {
                Text("저장 및 연결")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("닫기") }
        }
    )
}

@Composable
private fun CardEditorDialog(
    initial: CardProfile,
    isNew: Boolean,
    onSave: (CardProfile) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf(initial.name) }
    var issuer by remember { mutableStateOf(initial.issuer) }
    var owner by remember { mutableStateOf(initial.owner) }
    var cardType by remember { mutableStateOf(initial.cardType) }
    var tier1ManWon by remember { mutableStateOf((initial.tier1Target / 10_000L).toString()) }
    var tier2ManWon by remember { mutableStateOf((initial.tier2Target / 10_000L).toString()) }
    var cardDigits by remember { mutableStateOf(initial.cardNumberDigits) }
    var smsKeywords by remember { mutableStateOf(initial.smsMatchKeywords.joinToString(", ")) }
    var benefits by remember { mutableStateOf(initial.benefits) }

    // 새 혜택 간편 추가 입력란
    var newBenTitle by remember { mutableStateOf("") }
    var newBenCategory by remember { mutableStateOf(BenefitCategory.ALL) }
    var newBenRate by remember { mutableStateOf("") }
    var newBenCapManOrWon by remember { mutableStateOf("") }
    var newBenNoPerf by remember { mutableStateOf(false) }
    var newBenKeywords by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (isNew) "신규 카드 등록" else "${initial.name} 편집",
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("카드 이름") },
                    placeholder = { Text("예: 현대카드 M") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = issuer,
                    onValueChange = { issuer = it },
                    label = { Text("카드사 / 발행처") },
                    placeholder = { Text("예: 현대, 신한, KB국민, 삼성") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CardOwner.entries.forEach { o ->
                        FilterChip(
                            selected = owner == o,
                            onClick = { owner = o },
                            label = { Text(o.displayName) }
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CardType.entries.forEach { ct ->
                        FilterChip(
                            selected = cardType == ct,
                            onClick = { cardType = ct },
                            label = { Text(ct.label, fontSize = 11.sp) }
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = tier1ManWon,
                        onValueChange = { tier1ManWon = it.filter { c -> c.isDigit() } },
                        label = { Text("1차 실적(만원, 무실적=0)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = tier2ManWon,
                        onValueChange = { tier2ManWon = it.filter { c -> c.isDigit() } },
                        label = { Text("2차 실적(만원, 선택)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedTextField(
                    value = cardDigits,
                    onValueChange = { cardDigits = it.filter { c -> c.isDigit() }.take(4) },
                    label = { Text("카드번호 식별 4자리 (같은 카드사 구분용, 예: 0331, 8054)") },
                    placeholder = { Text("비워두면 일반 카드사명 매칭 (다른 4자리 등록 시 엄격 구분)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = smsKeywords,
                    onValueChange = { smsKeywords = it },
                    label = { Text("문자 매칭 키워드 (쉼표 구분)") },
                    placeholder = { Text("예: 삼성0331, 삼성카드") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Text("등록된 혜택 (${benefits.size}개)", fontWeight = FontWeight.Bold, fontSize = 13.sp)

                benefits.forEach { b ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${b.category.emoji} ${b.title}",
                            fontSize = 12.sp,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { benefits = benefits.filterNot { it.id == b.id } },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = "혜택 삭제", tint = RoseRed, modifier = Modifier.size(16.dp))
                        }
                    }
                }

                Text("+ 새 혜택 항목 추가", fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = PrimaryBlue)
                CategoryDropdownSelector(selected = newBenCategory, onSelect = { newBenCategory = it })
                OutlinedTextField(
                    value = newBenTitle,
                    onValueChange = { newBenTitle = it },
                    label = { Text("혜택 설명 제목") },
                    placeholder = { Text("예: 스타벅스 10% 할인") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newBenRate,
                        onValueChange = { newBenRate = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("할인·적립률(%)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = newBenCapManOrWon,
                        onValueChange = { newBenCapManOrWon = it.filter { c -> c.isDigit() } },
                        label = { Text("월 한도(원, 무제한=0)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = newBenKeywords,
                    onValueChange = { newBenKeywords = it },
                    label = { Text("매칭 가맹점 키워드 (쉼표 구분)") },
                    placeholder = { Text("예: 스타벅스, 투썸, 커피") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = newBenNoPerf, onCheckedChange = { newBenNoPerf = it })
                    Text("전월 실적 안 채워도 제공되는 무실적 혜택", fontSize = 12.sp)
                }
                OutlinedButton(
                    enabled = newBenTitle.isNotBlank(),
                    onClick = {
                        val t1 = (tier1ManWon.toLongOrNull() ?: 0L) * 10_000L
                        val added = BenefitRule(
                            title = newBenTitle.trim(),
                            category = newBenCategory,
                            keywords = newBenKeywords.split(",").map { it.trim() }.filter { it.isNotEmpty() },
                            requiredPrevMonthSpend = if (newBenNoPerf) 0L else t1,
                            ratePercent = newBenRate.toDoubleOrNull() ?: 0.0,
                            monthlyCapAmount = newBenCapManOrWon.toLongOrNull() ?: 0L,
                            description = if (newBenNoPerf) "무실적 제공" else "전월 실적 충족 시 제공"
                        )
                        benefits = benefits + added
                        newBenTitle = ""
                        newBenRate = ""
                        newBenCapManOrWon = ""
                        newBenKeywords = ""
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("위 혜택을 이 카드에 추가")
                }
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank(),
                onClick = {
                    val t1 = (tier1ManWon.toLongOrNull() ?: 0L) * 10_000L
                    val t2 = (tier2ManWon.toLongOrNull() ?: 0L) * 10_000L
                    val finalBenefits = if (newBenTitle.isNotBlank()) {
                        benefits + BenefitRule(
                            title = newBenTitle.trim(),
                            category = newBenCategory,
                            keywords = newBenKeywords.split(",").map { it.trim() }.filter { it.isNotEmpty() },
                            requiredPrevMonthSpend = if (newBenNoPerf) 0L else t1,
                            ratePercent = newBenRate.toDoubleOrNull() ?: 0.0,
                            monthlyCapAmount = newBenCapManOrWon.toLongOrNull() ?: 0L
                        )
                    } else benefits

                    val kwList = smsKeywords.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                        .ifEmpty { listOf(issuer.ifBlank { name }) }

                    onSave(
                        initial.copy(
                            name = name.trim(),
                            issuer = issuer.trim().ifBlank { name.trim() },
                            owner = owner,
                            cardType = cardType,
                            tier1Target = t1,
                            tier2Target = t2,
                            cardNumberDigits = cardDigits.trim(),
                            smsMatchKeywords = kwList,
                            benefits = finalBenefits
                        )
                    )
                }
            ) {
                Text("카드 저장")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("취소") }
        }
    )
}
