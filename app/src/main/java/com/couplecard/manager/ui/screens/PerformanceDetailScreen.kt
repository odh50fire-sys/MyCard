package com.couplecard.manager.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.couplecard.manager.data.model.*
import com.couplecard.manager.ui.MainViewModel
import com.couplecard.manager.ui.theme.*
import java.time.format.DateTimeFormatter

@Composable
fun PerformanceDetailScreen(viewModel: MainViewModel) {
    val cards by viewModel.cards.collectAsState()
    val transactions by viewModel.transactions.collectAsState()
    val selectedYm by viewModel.selectedYearMonth.collectAsState()
    val ownerFilter by viewModel.ownerFilter.collectAsState()

    val ymStr = remember(selectedYm) { selectedYm.format(DateTimeFormatter.ofPattern("yyyy-MM")) }

    val filteredCards = remember(cards, ownerFilter) {
        cards.filter {
            when (ownerFilter) {
                OwnerFilter.ALL -> true
                OwnerFilter.DONGHO -> it.owner == CardOwner.DONGHO
                OwnerFilter.HEEJUNG -> it.owner == CardOwner.HEEJUNG
            }
        }.sortedBy { it.sortOrder }
    }

    val list1TargetCards = remember(filteredCards) {
        filteredCards.filter { it.isTargetPerformanceList }
    }
    val list2NonTargetCards = remember(filteredCards) {
        filteredCards.filter { !it.isTargetPerformanceList }
    }

    var adjustingCard by remember { mutableStateOf<CardProfile?>(null) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            OwnerFilterBar(
                selected = ownerFilter,
                onSelect = { viewModel.setOwnerFilter(it) }
            )
        }

        // ==================== 리스트 1: 실적 채울 계획인 카드 ====================
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "🎯 리스트 1 · 실적 채울 계획인 카드 (${list1TargetCards.size}장)",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 15.sp,
                        color = SlateTextPrimary
                    )
                    Text(
                        text = "${selectedYm.year}년 ${selectedYm.monthValue}월 기준 · ▲▼ 버튼으로 순서 변경 및 리스트2 이동 가능",
                        fontSize = 11.sp,
                        color = SlateTextSecondary
                    )
                }
            }
        }

        if (list1TargetCards.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = CardWhite),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(
                        text = "실적을 채울 카드로 지정된 카드가 없습니다. 아래 리스트 2에서 카드를 올려주세요.",
                        fontSize = 12.sp,
                        color = SlateTextSecondary,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            itemsIndexed(list1TargetCards, key = { _, c -> "L1_${c.id}" }) { idx, card ->
                val recognized = remember(card, transactions, ymStr) {
                    viewModel.repository.getRecognizedPerformanceSpend(card, ymStr)
                }
                val excludedSum = remember(card, transactions, ymStr) {
                    transactions.filter { it.cardId == card.id && it.yearMonth == ymStr && it.excludeFromPerformance && !it.isCancelled }
                        .sumOf { it.amount }
                }
                val manualAdj = card.performanceAdjustments[ymStr] ?: 0L

                Card(
                    colors = CardDefaults.cardColors(containerColor = CardWhite),
                    shape = RoundedCornerShape(16.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                ) {
                    Column(modifier = Modifier.padding(15.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                CardColorDot(card.colorHex, sizeDp = 12)
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = card.name,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${card.owner.displayName} · ${card.cardType.label}",
                                        fontSize = 11.sp,
                                        color = SlateTextSecondary
                                    )
                                }
                            }

                            // 순서 위/아래 조절 및 리스트 2 이동 컨트롤
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { viewModel.repository.moveCardSortOrder(card.id, moveUp = true) },
                                    enabled = idx > 0,
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(Icons.Default.KeyboardArrowUp, contentDescription = "위로", modifier = Modifier.size(18.dp))
                                }
                                IconButton(
                                    onClick = { viewModel.repository.moveCardSortOrder(card.id, moveUp = false) },
                                    enabled = idx < list1TargetCards.lastIndex,
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(Icons.Default.KeyboardArrowDown, contentDescription = "아래로", modifier = Modifier.size(18.dp))
                                }
                                Spacer(modifier = Modifier.width(4.dp))
                                OutlinedButton(
                                    onClick = { viewModel.repository.moveCardBetweenLists(card.id, toTargetList1 = false) },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    modifier = Modifier.height(28.dp)
                                ) {
                                    Text("리스트2로 ↓", fontSize = 11.sp)
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        if (card.tier1Target <= 0L) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                StatusPill("전월 실적 조건 없음 (무실적 카드)", EmeraldLight, EmeraldGreen)
                                Text(
                                    text = "이번 달 사용 ${formatWon(recognized)}",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        } else {
                            MultiTierPerformanceBar(
                                currentSpend = recognized,
                                tier1 = card.tier1Target,
                                tier2 = card.tier2Target,
                                tier3 = card.tier3Target,
                                accentColor = Color(card.colorHex)
                            )

                            Spacer(modifier = Modifier.height(8.dp))

                            // 각 실적 구간별 충족 현황 체크리스트 표시
                            val tiers = buildList {
                                add("1구간 (${formatManWon(card.tier1Target)})" to card.tier1Target)
                                if (card.tier2Target > 0L) add("2구간 (${formatManWon(card.tier2Target)})" to card.tier2Target)
                                if (card.tier3Target > 0L) add("3구간 (${formatManWon(card.tier3Target)})" to card.tier3Target)
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                tiers.forEach { (label, targetAmt) ->
                                    val done = recognized >= targetAmt
                                    val remain = (targetAmt - recognized).coerceAtLeast(0L)
                                    StatusPill(
                                        text = if (done) "✅ $label 충족" else "$label: ${formatWon(remain)} 부족",
                                        bgColor = if (done) EmeraldLight else AmberLight,
                                        textColor = if (done) EmeraldGreen else AmberWarn
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val subInfo = buildList {
                                if (excludedSum > 0L) add("실적제외 ${formatWon(excludedSum)}")
                                if (manualAdj != 0L) add("수동보정 ${if (manualAdj > 0) "+" else ""}${formatWon(manualAdj)}")
                            }.joinToString(" · ")

                            Text(
                                text = subInfo.ifBlank { "카드사 앱 실적과 차이가 있으면 보정 가능" },
                                fontSize = 11.sp,
                                color = SlateTextSecondary
                            )

                            TextButton(
                                onClick = { adjustingCard = card },
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                modifier = Modifier.height(26.dp)
                            ) {
                                Text("실적 보정", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        // ==================== 리스트 2: 실적 채우지 않을 계획인 카드 ====================
        item {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "💤 리스트 2 · 실적 채우지 않을 계획인 카드 (${list2NonTargetCards.size}장)",
                fontWeight = FontWeight.ExtraBold,
                fontSize = 15.sp,
                color = SlateTextPrimary
            )
            Text(
                text = "무실적 전용으로만 쓰거나 당분간 실적을 관리하지 않을 서브 카드 목록입니다.",
                fontSize = 11.sp,
                color = SlateTextSecondary
            )
        }

        if (list2NonTargetCards.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = CardWhite),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(
                        text = "현재 모든 카드가 리스트 1에 있습니다. 실적을 챙기지 않을 카드는 [리스트2로 ↓] 버튼을 눌러 내려두세요.",
                        fontSize = 12.sp,
                        color = SlateTextSecondary,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            itemsIndexed(list2NonTargetCards, key = { _, c -> "L2_${c.id}" }) { idx, card ->
                val spend = remember(card, transactions, ymStr) {
                    viewModel.repository.getRecognizedPerformanceSpend(card, ymStr)
                }
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFF8FAFC)),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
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
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${card.owner.displayName} · 이번 달 ${formatWon(spend)}",
                                    fontSize = 11.sp,
                                    color = SlateTextSecondary
                                )
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { viewModel.repository.moveCardSortOrder(card.id, moveUp = true) },
                                enabled = idx > 0,
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(Icons.Default.KeyboardArrowUp, contentDescription = "위로", modifier = Modifier.size(18.dp))
                            }
                            IconButton(
                                onClick = { viewModel.repository.moveCardSortOrder(card.id, moveUp = false) },
                                enabled = idx < list2NonTargetCards.lastIndex,
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(Icons.Default.KeyboardArrowDown, contentDescription = "아래로", modifier = Modifier.size(18.dp))
                            }
                            Spacer(modifier = Modifier.width(4.dp))
                            Button(
                                onClick = { viewModel.repository.moveCardBetweenLists(card.id, toTargetList1 = true) },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                modifier = Modifier.height(28.dp)
                            ) {
                                Text("리스트1로 ↑", fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        }
    }

    adjustingCard?.let { card ->
        val currentRecognized = viewModel.repository.getRecognizedPerformanceSpend(card, ymStr)
        val currentAdj = card.performanceAdjustments[ymStr] ?: 0L
        val rawTxSum = (currentRecognized - currentAdj).coerceAtLeast(0L)
        var targetActualInput by remember(card, ymStr) { mutableStateOf(currentRecognized.toString()) }

        AlertDialog(
            onDismissRequest = { adjustingCard = null },
            title = { Text("${card.name} 실적 금액 보정", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "문자 합산 인정액: ${formatWon(rawTxSum)}\n카드사 앱에서 확인한 실제 이번 달 인정 실적 금액을 입력하면 차액만큼 자동 보정됩니다.",
                        fontSize = 12.sp,
                        color = SlateTextSecondary
                    )
                    OutlinedTextField(
                        value = targetActualInput,
                        onValueChange = { targetActualInput = it.filter { ch -> ch.isDigit() } },
                        label = { Text("카드사 기준 실제 인정 실적 (원)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val target = targetActualInput.toLongOrNull() ?: currentRecognized
                    val newAdj = target - rawTxSum
                    viewModel.repository.updateCardPerformanceAdjustment(card.id, ymStr, newAdj)
                    adjustingCard = null
                }) {
                    Text("보정 적용")
                }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        viewModel.repository.updateCardPerformanceAdjustment(card.id, ymStr, 0L)
                        adjustingCard = null
                    }) {
                        Text("보정 초기화")
                    }
                    TextButton(onClick = { adjustingCard = null }) {
                        Text("취소")
                    }
                }
            }
        )
    }
}
