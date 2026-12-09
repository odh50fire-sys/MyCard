package com.couplecard.manager.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.couplecard.manager.data.model.*
import com.couplecard.manager.domain.engine.BenefitAndRecommendationEngine
import com.couplecard.manager.domain.engine.EnrichedBenefitItem
import com.couplecard.manager.ui.MainViewModel
import com.couplecard.manager.ui.theme.*
import java.time.YearMonth
import java.time.format.DateTimeFormatter

@Composable
fun BenefitsHubScreen(viewModel: MainViewModel) {
    var subTab by remember { mutableIntStateOf(0) } // 0: 혜택찾기(실전 결제 즉시 검색), 1: 혜택상세(4단 전체 리스트)

    Column(modifier = Modifier.fillMaxSize()) {
        TabRow(
            selectedTabIndex = subTab,
            containerColor = CardWhite,
            contentColor = PrimaryBlue
        ) {
            Tab(
                selected = subTab == 0,
                onClick = { subTab = 0 },
                text = { Text("🔍 혜택찾기 (결제 전 검색)", fontWeight = FontWeight.Bold) }
            )
            Tab(
                selected = subTab == 1,
                onClick = { subTab = 1 },
                text = { Text("📋 혜택상세 (전체 현황)", fontWeight = FontWeight.Bold) }
            )
        }

        if (subTab == 0) {
            BenefitFinderTab(viewModel = viewModel)
        } else {
            BenefitDetailsTab(viewModel = viewModel)
        }
    }
}

@Composable
private fun BenefitFinderTab(viewModel: MainViewModel) {
    val deviceOwner by viewModel.deviceOwner.collectAsState()
    val cards by viewModel.cards.collectAsState()
    val transactions by viewModel.transactions.collectAsState()
    val kakaoPlaces by viewModel.kakaoPlaces.collectAsState()
    val firebaseConfig by viewModel.firebaseConfig.collectAsState()

    var isTogetherMode by remember { mutableStateOf(true) } // true: 부부 같이, false: 나 혼자 결제
    var query by remember { mutableStateOf("") }
    var selectedQuickCategory by remember { mutableStateOf<BenefitCategory?>(null) }
    var sampleAmount by remember { mutableLongStateOf(30_000L) }

    val nowYm = remember { YearMonth.now() }
    val nowYmStr = remember { nowYm.format(DateTimeFormatter.ofPattern("yyyy-MM")) }
    val currentMonthTxs = remember(transactions, nowYmStr) {
        transactions.filter { it.yearMonth == nowYmStr }
    }

    val quickCategories = remember {
        listOf(
            BenefitCategory.FUEL,
            BenefitCategory.COSTCO,
            BenefitCategory.COUPANG,
            BenefitCategory.MART,
            BenefitCategory.CAFE,
            BenefitCategory.DINING,
            BenefitCategory.CONVENIENCE,
            BenefitCategory.TELECOM_APT,
            BenefitCategory.AUTO,
            BenefitCategory.ONLINE,
            BenefitCategory.CULTURE,
            BenefitCategory.TRAVEL
        )
    }

    val kakaoCategory = kakaoPlaces.firstOrNull()?.mappedCategory

    val matchedBenefits = remember(
        query, selectedQuickCategory, kakaoCategory, isTogetherMode,
        deviceOwner, cards, currentMonthTxs, sampleAmount
    ) {
        BenefitAndRecommendationEngine.searchApplicableBenefits(
            query = query,
            selectedCategory = selectedQuickCategory,
            kakaoResolvedCategory = kakaoCategory,
            isTogetherMode = isTogetherMode,
            deviceOwner = deviceOwner,
            cards = cards,
            currentMonthTxs = currentMonthTxs,
            tierResolver = { card -> viewModel.repository.getSatisfiedPrevMonthTier(card, nowYm) },
            sampleAmount = sampleAmount
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. 혼자 결제 vs 부부 같이 있음 스위치 (추가 추천 기능 ①)
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = CardWhite),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = !isTogetherMode,
                            onClick = { isTogetherMode = false },
                            label = { Text("👤 ${deviceOwner.displayName} 혼자 결제") },
                            modifier = Modifier.weight(1f)
                        )
                        FilterChip(
                            selected = isTogetherMode,
                            onClick = { isTogetherMode = true },
                            label = { Text("👫 부부 같이 외출 (전체 카드)") },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    OutlinedTextField(
                        value = query,
                        onValueChange = {
                            query = it
                            if (it.length >= 2 && firebaseConfig.kakaoRestApiKey.isNotBlank()) {
                                viewModel.lookupKakaoPlace(it)
                            } else {
                                viewModel.clearKakaoPlaces()
                            }
                        },
                        label = { Text("상호명 · 가맹점명 입력 (예: GS칼텍스, 이마트, 스타벅스)") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        trailingIcon = {
                            if (query.isNotEmpty() || selectedQuickCategory != null) {
                                IconButton(onClick = {
                                    query = ""
                                    selectedQuickCategory = null
                                    viewModel.clearKakaoPlaces()
                                }) {
                                    Icon(Icons.Default.Clear, contentDescription = "지우기")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (kakaoPlaces.isNotEmpty()) {
                        val first = kakaoPlaces.first()
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "📍 카카오 장소 매칭: ${first.placeName} → [${first.mappedCategory.emoji} ${first.mappedCategory.label}]",
                            fontSize = 11.sp,
                            color = PrimaryBlue,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // 업종 원터치 퀵 태그
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(quickCategories) { cat ->
                            val selected = selectedQuickCategory == cat
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    selectedQuickCategory = if (selected) null else cat
                                },
                                label = { Text("${cat.emoji} ${cat.label}", fontSize = 12.sp) }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // 예상 결제금액 선택 (정액할인 및 최소결제금액 조건 비교용)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("예상 결제액:", fontSize = 11.sp, color = SlateTextSecondary)
                        listOf(10_000L, 30_000L, 50_000L, 100_000L).forEach { amt ->
                            val active = sampleAmount == amt
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (active) PrimaryBlueLight else Color(0xFFF1F5F9))
                                    .clickable { sampleAmount = amt }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = formatManWon(amt),
                                    fontSize = 11.sp,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                    color = if (active) PrimaryBlue else SlateTextSecondary
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. 검색 결과 리스트
        if (query.isBlank() && selectedQuickCategory == null) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = CardWhite),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Text(
                            text = "💡 결제 전 상호명을 입력하거나 업종 태그를 눌러보세요!",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "전월 실적을 이미 충족했거나 무실적으로 지금 당장 혜택을 받을 수 있는 카드들을 예상 할인액 순으로 모두 찾아드립니다. (이번 달 할인 한도가 소진된 카드는 자동으로 알려줍니다.)",
                            fontSize = 12.sp,
                            color = SlateTextSecondary
                        )
                    }
                }
            }
        } else if (matchedBenefits.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = CardWhite),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Text(
                        text = "현재 조건에서 즉시 적용 가능한 혜택이 없습니다. [설정]에서 지난달 실적 충족 여부를 확인해 보세요.",
                        fontSize = 13.sp,
                        color = SlateTextSecondary,
                        modifier = Modifier.padding(20.dp)
                    )
                }
            }
        } else {
            item {
                Text(
                    text = "✅ 지금 바로 혜택 가능한 매칭 결과 (${matchedBenefits.size}개)",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
            }
            items(matchedBenefits, key = { "${it.card.id}_${it.rule.id}" }) { item ->
                BenefitItemCard(
                    item = item,
                    sampleAmount = sampleAmount,
                    highlightRankBadge = !item.isCapExhausted && item == matchedBenefits.firstOrNull { !it.isCapExhausted }
                )
            }
        }
    }
}

@Composable
private fun BenefitDetailsTab(viewModel: MainViewModel) {
    val cards by viewModel.cards.collectAsState()
    val transactions by viewModel.transactions.collectAsState()
    val ownerFilter by viewModel.ownerFilter.collectAsState()

    val nowYm = remember { YearMonth.now() }
    val nowYmStr = remember { nowYm.format(DateTimeFormatter.ofPattern("yyyy-MM")) }
    val currentMonthTxs = remember(transactions, nowYmStr) {
        transactions.filter { it.yearMonth == nowYmStr }
    }

    val sections = remember(cards, currentMonthTxs, ownerFilter) {
        BenefitAndRecommendationEngine.buildBenefitDetailSections(
            cards = cards,
            currentMonthTxs = currentMonthTxs,
            tierResolver = { card -> viewModel.repository.getSatisfiedPrevMonthTier(card, nowYm) },
            ownerFilter = ownerFilter
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            OwnerFilterBar(
                selected = ownerFilter,
                onSelect = { viewModel.setOwnerFilter(it) }
            )
        }

        // 섹션 1: 무실적 혜택 (최상단 우선 표시 · 할인 높은 순)
        item {
            SectionHeader(
                title = "🌟 1. 실적 안 채워도 항상 받는 무실적 혜택 (${sections.noPerformanceNeeded.size})",
                subtitle = "전월 실적에 상관없이 언제든 즉시 적용됩니다. (할인 혜택 높은 순 정렬)"
            )
        }
        items(sections.noPerformanceNeeded, key = { "S1_${it.card.id}_${it.rule.id}" }) { item ->
            BenefitItemCard(item = item)
        }

        // 섹션 2: 실적필요 중 전월 실적 완벽 달성 카드 혜택
        item {
            Spacer(modifier = Modifier.height(6.dp))
            SectionHeader(
                title = "🟢 2. [실적필요] 중 전월 실적 달성 완료 (${sections.list1Satisfied.size})",
                subtitle = "지난달 실적을 충족하여 이번 달 바로 혜택을 받을 수 있습니다. (할인 높은 순)"
            )
        }
        if (sections.list1Satisfied.isEmpty()) {
            item { EmptySectionHint("전월 실적을 달성한 [실적필요] 조건부 혜택이 없습니다.") }
        } else {
            items(sections.list1Satisfied, key = { "S2_${it.card.id}_${it.rule.id}" }) { item ->
                BenefitItemCard(item = item)
            }
        }

        // 섹션 3: 실적필요 중 전월 실적 미충족 카드 혜택
        item {
            Spacer(modifier = Modifier.height(6.dp))
            SectionHeader(
                title = "🟡 3. [실적필요] 중 전월 실적 미달성 (${sections.list1Unsatisfied.size})",
                subtitle = "지난달 실적이 부족해 이번 달은 비활성 상태입니다. (할인 높은 순)"
            )
        }
        if (sections.list1Unsatisfied.isEmpty()) {
            item { EmptySectionHint("미달성 상태인 [실적필요] 혜택이 없습니다.") }
        } else {
            items(sections.list1Unsatisfied, key = { "S3_${it.card.id}_${it.rule.id}" }) { item ->
                BenefitItemCard(item = item)
            }
        }

        // 섹션 4: 실적제외 (실적 채우지 않을 카드) 혜택
        item {
            Spacer(modifier = Modifier.height(6.dp))
            SectionHeader(
                title = "⚪ 4. [실적제외] 카드의 조건부 혜택 (${sections.list2Benefits.size})",
                subtitle = "실적을 채우지 않기로 분류해 둔 카드들의 조건부 혜택입니다. (할인 높은 순)"
            )
        }
        if (sections.list2Benefits.isEmpty()) {
            item { EmptySectionHint("[실적제외]로 옮겨둔 조건부 혜택 카드가 없습니다.") }
        } else {
            items(sections.list2Benefits, key = { "S4_${it.card.id}_${it.rule.id}" }) { item ->
                BenefitItemCard(item = item)
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String, subtitle: String) {
    Column {
        Text(text = title, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, color = SlateTextPrimary)
        Text(text = subtitle, fontSize = 11.sp, color = SlateTextSecondary)
    }
}

@Composable
private fun EmptySectionHint(text: String) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFFF8FAFC)),
        shape = RoundedCornerShape(12.dp)
    ) {
        Text(
            text = text,
            fontSize = 12.sp,
            color = SlateTextSecondary,
            modifier = Modifier.padding(14.dp)
        )
    }
}

@Composable
fun BenefitItemCard(
    item: EnrichedBenefitItem,
    sampleAmount: Long? = null,
    highlightRankBadge: Boolean = false
) {
    val bgColor = when {
        item.isCapExhausted -> Color(0xFFFFFBEB)
        highlightRankBadge -> Color(0xFFEFF6FF)
        item.isCurrentlyActive -> CardWhite
        else -> Color(0xFFF8FAFC)
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = bgColor),
        shape = RoundedCornerShape(14.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = if (item.isCurrentlyActive) 1.dp else 0.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    CardColorDot(item.card.colorHex)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "${item.card.name} (${item.card.owner.displayName})",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = SlateTextSecondary
                    )
                }

                when {
                    item.isCapExhausted -> StatusPill("⚠️ 이번 달 한도 소진", RoseLight, RoseRed)
                    highlightRankBadge -> StatusPill("🏆 최고 추천", PrimaryBlue, Color.White)
                    item.rule.requiredPrevMonthSpend == 0L -> StatusPill("무실적 즉시 가능", PrimaryBlueLight, PrimaryBlue)
                    item.isCurrentlyActive -> StatusPill("전월실적 충족", EmeraldLight, EmeraldGreen)
                    else -> StatusPill("전월실적 미충족", AmberLight, AmberWarn)
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${item.rule.category.emoji} ${item.rule.title}",
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 14.sp,
                    color = SlateTextPrimary,
                    modifier = Modifier.weight(1f)
                )

                if (sampleAmount != null && item.isCurrentlyActive && !item.isCapExhausted && item.estimatedSavingForSample > 0L) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "약 +${formatWon(item.estimatedSavingForSample)}",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 14.sp,
                        color = EmeraldGreen
                    )
                } else if (sampleAmount == null && (item.activeRatePercent > 0.0 || item.rule.fixedDiscountAmount > 0L)) {
                    Spacer(modifier = Modifier.width(8.dp))
                    val badgeText = when {
                        item.rule.fixedDiscountAmount > 0L && item.activeRatePercent <= 0.0 -> formatWon(item.rule.fixedDiscountAmount)
                        item.activeRatePercent % 1.0 == 0.0 -> "${item.activeRatePercent.toInt()}%"
                        else -> "${item.activeRatePercent}%"
                    }
                    Text(
                        text = badgeText,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 14.sp,
                        color = if (item.isCurrentlyActive) PrimaryBlue else SlateTextSecondary
                    )
                }
            }

            if (item.rule.description.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = item.rule.description,
                    fontSize = 11.sp,
                    color = SlateTextSecondary
                )
            }

            // 월간 할인 한도 추적 바 (추가 추천 기능 ③)
            if (item.activeMonthlyCap > 0L) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "이번 달 혜택 사용: ${formatWon(item.usedCapThisMonth)} / 한도 ${formatWon(item.activeMonthlyCap)}",
                        fontSize = 11.sp,
                        color = if (item.isCapExhausted) RoseRed else PrimaryBlue,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "잔여 ${formatWon(item.remainingCapThisMonth)}",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (item.isCapExhausted) RoseRed else EmeraldGreen
                    )
                }
            }
        }
    }
}
