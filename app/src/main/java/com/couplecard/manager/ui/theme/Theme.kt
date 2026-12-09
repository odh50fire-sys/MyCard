package com.couplecard.manager.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.couplecard.manager.data.model.OwnerFilter
import java.text.NumberFormat
import java.util.Locale

val PrimaryBlue = Color(0xFF1D4ED8)
val PrimaryBlueLight = Color(0xFFDBEAFE)
val EmeraldGreen = Color(0xFF059669)
val EmeraldLight = Color(0xFFD1FAE5)
val AmberWarn = Color(0xFFD97706)
val AmberLight = Color(0xFFFEF3C7)
val RoseRed = Color(0xFFDC2626)
val RoseLight = Color(0xFFFEE2E2)
val SlateBg = Color(0xFFF4F6FA)
val CardWhite = Color(0xFFFFFFFF)
val SlateTextPrimary = Color(0xFF0F172A)
val SlateTextSecondary = Color(0xFF475569)
val SlateBorder = Color(0xFFE2E8F0)

private val LightColorScheme = lightColorScheme(
    primary = PrimaryBlue,
    onPrimary = Color.White,
    primaryContainer = PrimaryBlueLight,
    onPrimaryContainer = Color(0xFF1E3A8A),
    secondary = EmeraldGreen,
    onSecondary = Color.White,
    secondaryContainer = EmeraldLight,
    onSecondaryContainer = Color(0xFF064E3B),
    background = SlateBg,
    onBackground = SlateTextPrimary,
    surface = CardWhite,
    onSurface = SlateTextPrimary,
    surfaceVariant = Color(0xFFF1F5F9),
    onSurfaceVariant = SlateTextSecondary,
    outline = SlateBorder
)

@Composable
fun CoupleCardTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LightColorScheme,
        content = content
    )
}

fun formatWon(amount: Long): String {
    val nf = NumberFormat.getNumberInstance(Locale.KOREA)
    return "${nf.format(amount)}원"
}

fun formatManWon(amount: Long): String {
    return if (amount >= 10_000L && amount % 10_000L == 0L) {
        "%,d만원".format(amount / 10_000L)
    } else {
        formatWon(amount)
    }
}

@Composable
fun StatusPill(
    text: String,
    bgColor: Color,
    textColor: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(bgColor)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(
            text = text,
            color = textColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
fun OwnerFilterBar(
    selected: OwnerFilter,
    onSelect: (OwnerFilter) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFFE2E8F0))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        OwnerFilter.entries.forEach { filter ->
            val isSelected = filter == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (isSelected) CardWhite else Color.Transparent)
                    .clickable { onSelect(filter) }
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = filter.label,
                    fontSize = 13.sp,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    color = if (isSelected) PrimaryBlue else SlateTextSecondary
                )
            }
        }
    }
}

/**
 * 다단계 실적 게이지 바 (1구간 / 2구간 / 3구간 눈금 지원)
 */
@Composable
fun MultiTierPerformanceBar(
    currentSpend: Long,
    tier1: Long,
    tier2: Long = 0L,
    tier3: Long = 0L,
    accentColor: Color = PrimaryBlue
) {
    val maxTarget = maxOf(tier1, tier2, tier3).coerceAtLeast(1L)
    val progress = (currentSpend.toFloat() / maxTarget.toFloat()).coerceIn(0f, 1f)

    Column(modifier = Modifier.fillMaxWidth()) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(12.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Color(0xFFE2E8F0))
        ) {
            val totalWidth = maxWidth
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(progress)
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (currentSpend >= tier1) EmeraldGreen else accentColor)
            )

            // 다단계 목표 눈금 마커 표시
            listOf(tier1, tier2, tier3)
                .filter { it in 1 until maxTarget }
                .forEach { markerValue ->
                    val ratio = markerValue.toFloat() / maxTarget.toFloat()
                    Box(
                        modifier = Modifier
                            .offset(x = totalWidth * ratio - 1.dp)
                            .width(2.dp)
                            .fillMaxHeight()
                            .background(Color.White)
                    )
                }
        }

        Spacer(modifier = Modifier.height(5.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "인정 실적 ${formatWon(currentSpend)}",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = SlateTextPrimary
            )
            val targetDesc = buildList {
                if (tier1 > 0L) add("1차 ${formatManWon(tier1)}")
                if (tier2 > 0L) add("2차 ${formatManWon(tier2)}")
                if (tier3 > 0L) add("3차 ${formatManWon(tier3)}")
            }.joinToString(" · ")
            Text(
                text = targetDesc,
                fontSize = 11.sp,
                color = SlateTextSecondary
            )
        }
    }
}

@Composable
fun CardColorDot(colorHex: Long, sizeDp: Int = 10) {
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .background(Color(colorHex))
    )
}
