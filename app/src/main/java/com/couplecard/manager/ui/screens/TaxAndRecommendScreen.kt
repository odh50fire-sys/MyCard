package com.couplecard.manager.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.couplecard.manager.data.model.*
import com.couplecard.manager.domain.engine.BenefitAndRecommendationEngine
import com.couplecard.manager.domain.engine.PersonTaxResult
import com.couplecard.manager.domain.engine.TaxDeductionEngine
import com.couplecard.manager.ui.MainViewModel
import com.couplecard.manager.ui.theme.*
import java.time.YearMonth

@Composable
fun TaxDeductionScreen(viewModel: MainViewModel) {
    val cards by viewModel.cards.collectAsState()
    val transactions by viewModel.transactions.collectAsState()
    val taxSettings by viewModel.taxSettings.collectAsState()
    val selectedYm by viewModel.selectedYearMonth.collectAsState()

    var showSalaryEditDialog by remember { mutableStateOf(false) }
    var targetTaxYear by remember(selectedYm.year) { mutableIntStateOf(selectedYm.year) }

    val report = remember(targetTaxYear, cards, transactions, taxSettings) {
        TaxDeductionEngine.analyzeYearEndTax(
            year = targetTaxYear,
            cards = cards,
            transactions = transactions,
            settings = taxSettings
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. 근무 형태 모드 선택 (맞벌이 / 내년 5월 중도퇴직 / 외벌이 합산)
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
                            IconButton(
                                onClick = { targetTaxYear -= 1 },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(Icons.Default.ChevronLeft, contentDescription = "이전 연도")
                            }
                            Text(
                                text = "🧾 ${report.year}년 귀속",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 15.sp
                            )
                            IconButton(
                                onClick = { targetTaxYear += 1 },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(Icons.Default.ChevronRight, contentDescription = "다음 연도")
                            }
                        }
                        TextButton(onClick = { showSalaryEditDialog = true }) {
                            Text("총급여 · 퇴직월 설정", fontWeight = FontWeight.Bold)
                        }
                    }

                    TaxFilingMode.entries.forEach { mode ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            RadioButton(
                                selected = taxSettings.mode == mode,
                                onClick = {
                                    viewModel.repository.updateTaxSettings(taxSettings.copy(mode = mode))
                                }
                            )
                            Column {
                                Text(mode.label, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                Text(mode.description, fontSize = 11.sp, color = SlateTextSecondary)
                            }
                        }
                    }
                }
            }
        }

        // 2. 부부 합산 예상 환급(절세) 세액 하이라이트 배너
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = PrimaryBlue),
                shape = RoundedCornerShape(18.dp)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text(
                        text = "${report.year}년 현재 카드 공제 예상 환급(절세) 세액",
                        fontSize = 12.sp,
                        color = Color(0xFFBFDBFE)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = formatWon(report.totalEstimatedRefund),
                        fontSize = 24.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White
                    )
                    if (report.totalPotentialAdditionalRefund > 0L) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "남은 공제 한도를 모두 채우면 최대 +${formatWon(report.totalPotentialAdditionalRefund)} 추가 절세 가능!",
                            fontSize = 12.sp,
                            color = Color(0xFFFEF08A),
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        // 3. 개인별 상세 문턱(25%) & 추가 필요 지출 가이드 카드
        item {
            PersonTaxCard(result = report.primaryResult)
        }

        report.spouseResult?.let { spouseRes ->
            item {
                PersonTaxCard(result = spouseRes)
            }
        }

        // 4. 부부 맞춤 절세 액션 가이드
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFFEFF6FF)),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "💡 맞춤형 카드 사용 가이드",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 14.sp,
                        color = Color(0xFF1E3A8A)
                    )
                    report.strategyAdvice.forEach { tip ->
                        Text(
                            text = "• $tip",
                            fontSize = 12.sp,
                            color = SlateTextPrimary,
                            lineHeight = 18.sp
                        )
                    }
                }
            }
        }
    }

    if (showSalaryEditDialog) {
        TaxSettingsEditDialog(
            current = taxSettings,
            onSave = {
                viewModel.repository.updateTaxSettings(it)
                showSalaryEditDialog = false
            },
            onDismiss = { showSalaryEditDialog = false }
        )
    }
}

@Composable
private fun PersonTaxCard(result: PersonTaxResult) {
    val thresholdRatio = if (result.threshold25Percent > 0L) {
        (result.totalSpend.toFloat() / result.threshold25Percent.toFloat()).coerceIn(0f, 1f)
    } else 1f
    val capRatio = if (result.basicDeductionCap > 0L) {
        (result.currentDeduction.toFloat() / result.basicDeductionCap.toFloat()).coerceIn(0f, 1f)
    } else 1f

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
                Text(result.title, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                StatusPill(
                    text = "세율 ${result.marginalTaxRatePercent}% 적용",
                    bgColor = PrimaryBlueLight,
                    textColor = PrimaryBlue
                )
            }

            Text(
                text = "세전 총급여 ${formatManWon(result.annualSalary)} · 25% 공제 문턱 ${formatWon(result.threshold25Percent)}",
                fontSize = 11.sp,
                color = SlateTextSecondary
            )

            Spacer(modifier = Modifier.height(12.dp))

            // 1단계: 25% 최저사용금액 달성 바
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("① 총급여 25% 문턱 달성률", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    text = if (result.remainingToThreshold == 0L) "문턱 통과 완료 ✅"
                    else "${formatWon(result.remainingToThreshold)} 더 써야 공제 시작",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (result.remainingToThreshold == 0L) EmeraldGreen else AmberWarn
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            LinearProgressIndicator(
                progress = { thresholdRatio },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(9.dp)
                    .clip(RoundedCornerShape(5.dp)),
                color = if (result.remainingToThreshold == 0L) EmeraldGreen else AmberWarn,
                trackColor = Color(0xFFE2E8F0)
            )

            Spacer(modifier = Modifier.height(12.dp))

            // 2단계: 소득공제 한도 달성 바
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("② 소득공제 한도 달성 (${formatManWon(result.basicDeductionCap)})", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    text = "${formatWon(result.currentDeduction)} 공제 (예상 환급 ${formatWon(result.estimatedTaxRefund)})",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = PrimaryBlue
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            LinearProgressIndicator(
                progress = { capRatio },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(9.dp)
                    .clip(RoundedCornerShape(5.dp)),
                color = PrimaryBlue,
                trackColor = Color(0xFFE2E8F0)
            )

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFFF8FAFC))
                    .padding(10.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("신용카드(15%) 누적", fontSize = 11.sp, color = SlateTextSecondary)
                    Text(formatWon(result.creditSpend), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("체크·대구로페이·선불(30%) 누적", fontSize = 11.sp, color = SlateTextSecondary)
                    Text(formatWon(result.checkAndPrepaidSpend), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }

            if (result.remainingDeductionCap > 0L) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "👉 최대 공제까지 필요한 추가 사용액:\n" +
                        "• 체크카드·지역화폐(30%) 사용 시: +${formatWon(result.additionalCheckNeededForMax)}\n" +
                        "• 신용카드(15%)만 사용 시: +${formatWon(result.additionalCreditNeededForMax)}",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = SlateTextPrimary,
                    lineHeight = 18.sp
                )
            }

            if (result.excludedPostRetireSpend > 0L) {
                Spacer(modifier = Modifier.height(8.dp))
                StatusPill(
                    text = "⚠️ 퇴직월 이후 공제 제외 지출액: ${formatWon(result.excludedPostRetireSpend)}",
                    bgColor = RoseLight,
                    textColor = RoseRed
                )
            }
        }
    }
}

@Composable
private fun TaxSettingsEditDialog(
    current: TaxSettings,
    onSave: (TaxSettings) -> Unit,
    onDismiss: () -> Unit
) {
    var donghoManWon by remember { mutableStateOf((current.donghoAnnualSalary / 10_000L).toString()) }
    var heejungManWon by remember { mutableStateOf((current.heejungAnnualSalary / 10_000L).toString()) }
    var retireMonth by remember { mutableStateOf(current.retirementMonth.toString()) }
    var donghoExtraManWon by remember { mutableStateOf((current.donghoExtraCashReceipt / 10_000L).toString()) }
    var heejungExtraManWon by remember { mutableStateOf((current.heejungExtraCashReceipt / 10_000L).toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("연말정산 총급여 · 퇴직월 설정", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = donghoManWon,
                    onValueChange = { donghoManWon = it.filter { c -> c.isDigit() } },
                    label = { Text("오동호 님 연간 세전 총급여 (만원 단위)") },
                    placeholder = { Text("예: 6500 (= 6,500만원)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = heejungManWon,
                    onValueChange = { heejungManWon = it.filter { c -> c.isDigit() } },
                    label = { Text("이희정 님 연간(또는 퇴직 전) 세전 총급여 (만원)") },
                    placeholder = { Text("예: 4200 또는 5월 퇴직 시 1~5월 급여") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = retireMonth,
                    onValueChange = { retireMonth = it.filter { c -> c.isDigit() } },
                    label = { Text("배우자 퇴직 예정 월 (1~12, 내년 5월이면 5)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = donghoExtraManWon,
                    onValueChange = { donghoExtraManWon = it.filter { c -> c.isDigit() } },
                    label = { Text("오동호 앱 외 현금영수증 추가분 (만원)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = heejungExtraManWon,
                    onValueChange = { heejungExtraManWon = it.filter { c -> c.isDigit() } },
                    label = { Text("이희정 앱 외 현금영수증 추가분 (만원)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                onSave(
                    current.copy(
                        donghoAnnualSalary = (donghoManWon.toLongOrNull() ?: 0L) * 10_000L,
                        heejungAnnualSalary = (heejungManWon.toLongOrNull() ?: 0L) * 10_000L,
                        retirementMonth = (retireMonth.toIntOrNull() ?: 5).coerceIn(1, 12),
                        donghoExtraCashReceipt = (donghoExtraManWon.toLongOrNull() ?: 0L) * 10_000L,
                        heejungExtraCashReceipt = (heejungExtraManWon.toLongOrNull() ?: 0L) * 10_000L
                    )
                )
            }) {
                Text("적용")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("취소") }
        }
    )
}

@Composable
fun CardRecommendationScreen(viewModel: MainViewModel) {
    val cards by viewModel.cards.collectAsState()
    val transactions by viewModel.transactions.collectAsState()
    val selectedYm by viewModel.selectedYearMonth.collectAsState()

    val report = remember(selectedYm, cards, transactions) {
        BenefitAndRecommendationEngine.analyzePreviousMonthRebalancing(
            nowMonth = YearMonth.now(),
            cards = cards,
            allTransactions = transactions
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = CardWhite),
                shape = RoundedCornerShape(18.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "💡 전월 실제 소비 기반 카드 리밸런싱 추천",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 15.sp
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "기준 분석 월: ${report.prevYearMonth} (집계된 결제 ${report.prevMonthTxCount}건)",
                        fontSize = 12.sp,
                        color = SlateTextSecondary
                    )
                }
            }
        }

        if (!report.hasPrevMonthData) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFEFF6FF)),
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Text(
                            text = "🌱 첫 달 소비 데이터를 모으는 중입니다",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 15.sp,
                            color = Color(0xFF1E3A8A)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "앱 사용 첫 달(${YearMonth.now()})에는 이전 달 카드 사용 내역이 없으므로 무리하게 추천하지 않습니다.\n\n" +
                                "메인 화면에서 [메시지 수집 및 분석]을 실행해 지난달 문자 내역이 들어오거나, 다음 달 1일이 되면 지난달 실제 지출 패턴을 시뮬레이션하여 실적 달성과 혜택 면에서 더 유리한 카드 조합만 정확히 짚어 드립니다!",
                            fontSize = 13.sp,
                            color = SlateTextPrimary,
                            lineHeight = 20.sp
                        )
                    }
                }
            }
        } else if (report.recommendations.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = EmeraldLight),
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Text(
                            text = "👍 지난달 카드 활용이 이미 최적 상태입니다!",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 15.sp,
                            color = EmeraldGreen
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "전월(${report.prevYearMonth}) ${report.prevMonthTxCount}건의 결제 내역을 보유 카드 12종 전체와 교차 비교한 결과, 카드를 바꾸어 월 2,000원 이상 의미 있게 늘어나는 항목이나 아깝게 놓친 실적 구간이 없습니다. 지금처럼 유지하셔도 좋습니다!",
                            fontSize = 13.sp,
                            color = Color(0xFF064E3B),
                            lineHeight = 19.sp
                        )
                    }
                }
            }
        } else {
            items(report.recommendations) { rec ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = CardWhite),
                    shape = RoundedCornerShape(16.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StatusPill(rec.categoryLabel, PrimaryBlueLight, PrimaryBlue)
                            StatusPill(
                                text = "예상 추가 이득 +${formatWon(rec.estimatedExtraMonthlyGain)}/월",
                                bgColor = EmeraldLight,
                                textColor = EmeraldGreen
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = rec.title,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 14.sp
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = rec.summary,
                            fontSize = 12.sp,
                            color = SlateTextSecondary,
                            lineHeight = 18.sp
                        )
                    }
                }
            }
        }
    }
}
