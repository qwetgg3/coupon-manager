package com.discount.coupon.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LocalOffer
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.animateColor
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.discount.coupon.ui.AppViewModel
import com.discount.coupon.ui.components.GradientText
import com.discount.coupon.util.ChartGranularity
import com.discount.coupon.util.DateUtils
import com.discount.coupon.util.SavingEntry
import com.discount.coupon.util.SavingKind
import com.discount.coupon.util.SavingPoint
import com.discount.coupon.util.SavingStats
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

private enum class MarkerMode { ALL, NONE }

@Composable
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
fun ChartScreen(vm: AppViewModel, onBack: () -> Unit) {
    val coupons by vm.coupons.collectAsStateWithLifecycle()
    val manualSavings by vm.manualSavings.collectAsStateWithLifecycle()
    val zone = remember { ZoneId.systemDefault() }
    val today = remember { LocalDate.now(zone) }
    val entries = remember(coupons, manualSavings) { SavingStats.entries(coupons, manualSavings) }
    var granularity by remember { mutableStateOf(ChartGranularity.WEEK) }
    var periodOffset by remember { mutableStateOf(0) }
    var selectedKey by remember { mutableStateOf<String?>(null) }
    var showPeriodPicker by remember { mutableStateOf(false) }

    val month = remember(today, periodOffset) { java.time.YearMonth.from(today).plusMonths(periodOffset.toLong()) }
    val year = remember(today, periodOffset) { today.year + periodOffset }
    val weekStart = remember(today, periodOffset) {
        today.minusDays((today.dayOfWeek.value - 1).toLong()).plusWeeks(periodOffset.toLong())
    }
    val currentSeries = remember(entries, granularity, month, year, weekStart) {
        when (granularity) {
            ChartGranularity.WEEK -> SavingStats.daySeries(entries, weekStart, weekStart.plusDays(6), zone)
            ChartGranularity.MONTH -> SavingStats.daySeries(entries, month.atDay(1), month.atEndOfMonth(), zone)
            ChartGranularity.YEAR -> SavingStats.monthSeries(entries, java.time.YearMonth.of(year, 1), java.time.YearMonth.of(year, 12), zone)
            ChartGranularity.ALL -> {
                val first = entries.minOfOrNull { java.time.Instant.ofEpochMilli(it.time).atZone(zone).toLocalDate() }
                    ?.let { java.time.YearMonth.from(it) } ?: java.time.YearMonth.from(today)
                SavingStats.monthSeries(entries, first, java.time.YearMonth.from(today), zone)
            }
        }
    }
    val periodEntries = remember(entries, granularity, month, year, weekStart) {
        when (granularity) {
            ChartGranularity.WEEK -> entries.filter { val d = java.time.Instant.ofEpochMilli(it.time).atZone(zone).toLocalDate(); !d.isBefore(weekStart) && !d.isAfter(weekStart.plusDays(6)) }
            ChartGranularity.MONTH -> entries.filter { java.time.YearMonth.from(java.time.Instant.ofEpochMilli(it.time).atZone(zone).toLocalDate()) == month }
            ChartGranularity.YEAR -> entries.filter { java.time.Instant.ofEpochMilli(it.time).atZone(zone).year == year }
            ChartGranularity.ALL -> entries
        }
    }
    val previousEntries = remember(entries, granularity, month, year, weekStart) {
        when (granularity) {
            ChartGranularity.WEEK -> entries.filter { val d = java.time.Instant.ofEpochMilli(it.time).atZone(zone).toLocalDate(); !d.isBefore(weekStart.minusWeeks(1)) && d.isBefore(weekStart) }
            ChartGranularity.MONTH -> {
                val previous = month.minusMonths(1)
                entries.filter { java.time.YearMonth.from(java.time.Instant.ofEpochMilli(it.time).atZone(zone).toLocalDate()) == previous }
            }
            ChartGranularity.YEAR -> entries.filter { java.time.Instant.ofEpochMilli(it.time).atZone(zone).year == year - 1 }
            ChartGranularity.ALL -> emptyList()
        }
    }
    val total = SavingStats.total(periodEntries)
    val previousTotal = SavingStats.total(previousEntries)
    val delta = total - previousTotal
    val deltaText = when {
        periodEntries.isEmpty() -> "添加记录后，这里会自动生成趋势"
        granularity == ChartGranularity.ALL -> "全部历史累计"
        else -> {
            val sign = if (delta >= 0) "+" else "−"
            "$sign¥${DateUtils.money(kotlin.math.abs(delta))} 较前期"
        }
    }
    val rangeText = when (granularity) {
        ChartGranularity.WEEK -> "${weekStart}\n${weekStart.plusDays(6)}"
        ChartGranularity.MONTH -> "${month.year}年${month.monthValue}月"
        ChartGranularity.YEAR -> "${year}年"
        ChartGranularity.ALL -> "从第一笔省钱记录至今"
    }
    val selectedPoint = currentSeries.firstOrNull { it.key == selectedKey }
    val sources = remember(periodEntries) { SavingStats.sourceTotals(periodEntries).take(6) }

    Scaffold(
        containerColor = Color.Transparent,
        
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().liquidGlassBackdrop().padding(innerPadding),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 40.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp, bottom = 2.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    GradientText(
                        text = "省钱数据总览",
                        style = MaterialTheme.typography.headlineMedium,
                        maxLines = 1,
                    )
                    Text(
                        text = "把每一笔优惠与补充收入，变成清晰的趋势",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF536B86),
                    )
                }
            }
            item {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    ChartGranularity.entries.forEach { option ->
                        FilterChip(
                            modifier = Modifier.glassPressFeedback { granularity = option; periodOffset = 0; selectedKey = null },
                            selected = granularity == option,
                            onClick = { granularity = option; periodOffset = 0; selectedKey = null },
                            label = { Text(option.label) },
                        )
                    }
                }
            }
            if (granularity != ChartGranularity.ALL) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color.White.copy(alpha = 0.70f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.90f)),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            TextButton(onClick = { periodOffset--; selectedKey = null }) { Text("‹") }
                            TextButton(onClick = { showPeriodPicker = true }) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(rangeText, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, lineHeight = 20.sp)
                                    Text("⌄ 选择日期", style = MaterialTheme.typography.labelSmall, color = Color(0xFF397FC1))
                                }
                            }
                            TextButton(onClick = { periodOffset++; selectedKey = null }, enabled = periodOffset < 0) { Text("›") }
                        }
                    }
                }
            }
            item {
                Column(
                    modifier = Modifier.fillMaxWidth()
                        .shadow(12.dp, RoundedCornerShape(28.dp), ambientColor = Color(0xFF8D78D6).copy(alpha = 0.16f))
                        .background(
                            Brush.linearGradient(listOf(Color(0xF7F2EEFF), Color(0xEAE9E7FF), Color(0xE4E7F2FF), Color(0xE8EAF7F0))),
                            RoundedCornerShape(28.dp),
                        )
                        .then(rememberGlassLight(Color(0xFF9A83D8)))
                        .border(1.dp, Color.White.copy(alpha = 0.92f), RoundedCornerShape(28.dp))
                        .padding(19.dp),
                ) {
                    Text(if (granularity == ChartGranularity.ALL) "累计实际省钱" else if (granularity == ChartGranularity.WEEK) "本周实际省钱" else "本周期实际省钱", color = Color(0xFF625A80), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(5.dp))
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text("¥", color = Color(0xFF655A91), fontSize = 19.sp, modifier = Modifier.padding(bottom = 5.dp))
                        AnimatedStatText(DateUtils.money(total), large = true)
                    }
                    AnimatedStatText(deltaText, small = true, fallbackColor = if (delta >= 0) Color(0xFF218B78) else Color(0xFFB45B65))
                    Spacer(Modifier.height(15.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SummaryMetric("优惠券", SavingStats.couponTotal(periodEntries), modifier = Modifier.weight(1f), accentIndex = 0)
                        SummaryMetric("手动补录", SavingStats.manualTotal(periodEntries), modifier = Modifier.weight(1f), accentIndex = 1)
                        SummaryMetric("记录笔数", periodEntries.size.toDouble(), count = true, modifier = Modifier.weight(1f), accentIndex = 2)
                    }
                }
            }
            item {
                ChartCard(
                    series = currentSeries,
                    selectedKey = selectedKey,
                    markerMode = MarkerMode.ALL,
                    title = when (granularity) {
                        ChartGranularity.WEEK -> "近7天每日变化"
                        ChartGranularity.MONTH -> "本月每日变化"
                        ChartGranularity.YEAR -> "年度月度变化"
                        ChartGranularity.ALL -> "历史月度变化"
                    },
                    onSelect = { selectedKey = it },
                )
            }
            item {
                Column(
                    modifier = Modifier.fillMaxWidth()
                        .background(Color.White.copy(alpha = 0.76f), RoundedCornerShape(22.dp))
                        .then(rememberGlassLight(Color(0xFF168C78)))
                        .padding(16.dp),
                ) {
                    Text("省钱来源", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(10.dp))
                    if (sources.isEmpty()) {
                        Text("当前周期暂无记录", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    } else {
                        sources.forEach { (name, amount) ->
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 5.dp)) {
                                Text(name, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, maxLines = 1)
                                Text("¥${DateUtils.money(amount)}", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                            }
                            val fraction = if (total > 0) (amount / total).toFloat().coerceIn(0f, 1f) else 0f
                            androidx.compose.foundation.layout.Box(
                                Modifier.fillMaxWidth().height(6.dp).background(Color(0xFFE7EDF4), RoundedCornerShape(50))
                            ) {
                                androidx.compose.foundation.layout.Box(
                                    Modifier.fillMaxWidth(fraction).height(6.dp).background(
                                        Brush.horizontalGradient(listOf(Color(0xFF39B8AE), Color(0xFF557FE8), Color(0xFF8B69D9))),
                                        RoundedCornerShape(50),
                                    )
                                )
                            }
                        }
                    }
                }
            }
            item {
                Text(
                    "统计口径：已使用优惠券按实际使用时间计入；手动补录按记录时间计入；已过期优惠券不计入。月份和年份均按自然日历统计。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    if (showPeriodPicker && granularity != ChartGranularity.ALL) {
        val anchorDate = when (granularity) {
            ChartGranularity.WEEK -> weekStart
            ChartGranularity.MONTH -> month.atDay(1)
            ChartGranularity.YEAR -> LocalDate.of(year, 1, 1)
            ChartGranularity.ALL -> today
        }
        val pickerState = androidx.compose.material3.rememberDatePickerState(
            initialSelectedDateMillis = anchorDate.atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli(),
            initialDisplayMode = androidx.compose.material3.DisplayMode.Input,
        )
        androidx.compose.material3.DatePickerDialog(
            onDismissRequest = { showPeriodPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { millis ->
                        val picked = java.time.Instant.ofEpochMilli(millis).atZone(java.time.ZoneOffset.UTC).toLocalDate()
                        periodOffset = when (granularity) {
                            ChartGranularity.WEEK -> {
                                val currentMonday = today.minusDays((today.dayOfWeek.value - 1).toLong())
                                val pickedMonday = picked.minusDays((picked.dayOfWeek.value - 1).toLong())
                                java.time.temporal.ChronoUnit.WEEKS.between(currentMonday, pickedMonday).toInt()
                            }
                            ChartGranularity.MONTH -> java.time.temporal.ChronoUnit.MONTHS.between(
                                java.time.YearMonth.from(today), java.time.YearMonth.from(picked)
                            ).toInt()
                            ChartGranularity.YEAR -> picked.year - today.year
                            ChartGranularity.ALL -> 0
                        }
                        selectedKey = null
                    }
                    showPeriodPicker = false
                }) { Text("跳转") }
            },
            dismissButton = { TextButton(onClick = { showPeriodPicker = false }) { Text("取消") } },
        ) {
            androidx.compose.material3.DatePicker(state = pickerState, showModeToggle = false, title = {
                Text("选择要查看的日期", modifier = Modifier.padding(start = 24.dp, top = 16.dp))
            }, headline = {
                Text(
                    when (granularity) {
                        ChartGranularity.WEEK -> "跳转到所选日期所在周"
                        ChartGranularity.MONTH -> "跳转到所选月份"
                        ChartGranularity.YEAR -> "跳转到所选年份"
                        ChartGranularity.ALL -> "全部历史"
                    },
                    modifier = Modifier.padding(start = 24.dp)
                )
            })
        }
    }
    if (selectedPoint != null) {
        SavingDetailDialog(point = selectedPoint, onDismiss = { selectedKey = null })
    }
}

@Composable
private fun SummaryMetric(
    label: String,
    value: Double,
    count: Boolean = false,
    modifier: Modifier = Modifier,
    accentIndex: Int = 0,
) {
    val transition = rememberInfiniteTransition(label = "summaryMetricColor")
    val accent by transition.animateColor(
        initialValue = listOf(Color(0xFF8A70C8), Color(0xFF638ACB), Color(0xFF4D9E91))[accentIndex],
        targetValue = listOf(Color(0xFF638ACB), Color(0xFF4D9E91), Color(0xFF8A70C8))[accentIndex],
        animationSpec = infiniteRepeatable(tween(3200), repeatMode = RepeatMode.Reverse),
        label = "metricAccent",
    )
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(19.dp),
        color = Color.White.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.96f)),
        shadowElevation = 6.dp,
    ) {
        Column(
            modifier = Modifier
                .then(rememberGlassLight(accent.copy(alpha = 0.72f)))
                .padding(horizontal = 10.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = Color(0xFF625F7B), maxLines = 1)
            Text(
                if (count) value.toInt().toString() else "¥${DateUtils.money(value)}",
                style = MaterialTheme.typography.titleSmall,
                color = accent,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun AnimatedStatText(
    text: String,
    large: Boolean = false,
    small: Boolean = false,
    fallbackColor: Color = Color(0xFF7566B5),
) {
    val transition = rememberInfiniteTransition(label = "mainStatTextColor")
    val animatedColor by transition.animateColor(
        initialValue = Color(0xFF7C67C5),
        targetValue = Color(0xFF4C91B8),
        animationSpec = infiniteRepeatable(tween(3600), repeatMode = RepeatMode.Reverse),
        label = "mainStatColor",
    )
    Text(
        text = text,
        color = if (small) fallbackColor else animatedColor,
        style = if (large) MaterialTheme.typography.headlineLarge.copy(fontSize = 36.sp, fontWeight = FontWeight.ExtraBold) else MaterialTheme.typography.labelMedium,
        maxLines = 1,
    )
}
private fun dateRange(start: LocalDate, end: LocalDate): String =
    if (start == end) {
        "${start.year}年${start.monthValue}月${start.dayOfMonth}日"
    } else {
        "${start.year}年${start.monthValue}月${start.dayOfMonth}日 - " +
            "${end.year}年${end.monthValue}月${end.dayOfMonth}日"
    }

private fun pageRangeText(points: List<SavingPoint>): String {
    val start = points.firstOrNull()?.startDate
    val end = points.lastOrNull()?.endDate
    return if (start != null && end != null) {
        dateRange(start, end)
    } else {
        "暂无数据"
    }
}

@Composable
private fun PageControls(
    page: Int,
    pageCount: Int,
    rangeText: String,
    onPrev: () -> Unit,
    onNext: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = Color.White.copy(alpha = 0.68f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.92f)),
        shadowElevation = 10.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(rememberGlassLight(Color(0xFF7655C9)))
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            Text(
                text = rangeText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                OutlinedButton(onClick = onPrev, enabled = page > 0) { Text("上一页") }
                Text(
                    text = "第 ${page + 1} / $pageCount 页",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton(onClick = onNext, enabled = page < pageCount - 1) { Text("下一页") }
            }
        }
    }
}

@Composable
private fun ChartSummaryCard(title: String, total: Double, subtitle: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                brush = Brush.linearGradient(listOf(Color(0xDFFFFFFF), Color(0xCFE5F2FF), Color(0xDCECE7FF))),
                shape = RoundedCornerShape(24.dp),
            )
            .then(rememberGlassLight(Color(0xFF7655C9)))
            .padding(horizontal = 20.dp, vertical = 18.dp),
    ) {
        Text(
            text = title,
            color = Color(0xFF24415F),
            style = MaterialTheme.typography.labelMedium,
        )
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = "¥",
                color = Color(0xFF24415F),
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(bottom = 5.dp),
            )
            Spacer(Modifier.width(3.dp))
            GradientText(
                text = DateUtils.money(total),
                style = MaterialTheme.typography.headlineLarge.copy(fontSize = 34.sp),
                maxLines = 1,
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = subtitle,
            color = Color(0xFF526A86),
            style = MaterialTheme.typography.labelSmall,
        )
    }
}

@Composable
private fun ChartCard(
    series: List<SavingPoint>,
    selectedKey: String?,
    markerMode: MarkerMode,
    title: String,
    onSelect: (String) -> Unit,
) {
    val primary = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val textMeasurer = rememberTextMeasurer()
    val labelStyle = TextStyle(color = labelColor, fontSize = 13.sp)
    val maxValue = remember(series) { max(series.maxOfOrNull { it.amount } ?: 0.0, 1.0) }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = Color.White.copy(alpha = 0.70f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.94f)),
        shadowElevation = 12.dp,
    ) {
        Column(modifier = Modifier.then(rememberGlassLight(Color(0xFF3985C8))).padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(240.dp)
                    .pointerInput(series, markerMode) {
                        detectTapGestures { offset ->
                            if (series.isEmpty() || markerMode == MarkerMode.NONE) return@detectTapGestures
                            val left = 32.dp.toPx()
                            val right = 12.dp.toPx()
                            val rightEdge = size.width - right
                            val plotBottom = size.height - 28.dp.toPx()
                            if (offset.x < left || offset.x > rightEdge ||
                                offset.y < 16.dp.toPx() || offset.y > plotBottom
                            ) return@detectTapGestures
                            val plotWidth = (rightEdge - left).coerceAtLeast(1f)
                            val count = series.size
                            val index = if (count == 1) {
                                0
                            } else {
                                (((offset.x - left) / plotWidth) * (count - 1))
                                    .roundToInt()
                                    .coerceIn(0, count - 1)
                            }
                            onSelect(series[index].key)
                        }
                    },
            ) {
                val left = 32.dp.toPx()
                val right = 12.dp.toPx()
                val top = 16.dp.toPx()
                val bottom = 28.dp.toPx()
                val plotWidth = (size.width - left - right).coerceAtLeast(1f)
                val plotHeight = (size.height - top - bottom).coerceAtLeast(1f)

                for (i in 0..4) {
                    val y = top + plotHeight * i / 4f
                    drawLine(
                        color = gridColor,
                        start = Offset(left, y),
                        end = Offset(left + plotWidth, y),
                        strokeWidth = 1.dp.toPx(),
                    )
                    val value = maxValue * (1f - i / 4f)
                    drawText(
                        textMeasurer = textMeasurer,
                        text = axisLabel(value),
                        topLeft = Offset(2.dp.toPx(), y - 7.dp.toPx()),
                        style = labelStyle,
                    )
                }

                if (series.none { it.amount > 0.0 }) {
                    val headline = textMeasurer.measure("暂无省钱数据", TextStyle(color = Color(0xFF6C829A), fontSize = 15.sp, fontWeight = FontWeight.SemiBold))
                    val hint = textMeasurer.measure("记录产生后，趋势曲线会在这里呈现", TextStyle(color = Color(0xFF8A9AAF), fontSize = 12.sp))
                    val centerY = top + plotHeight * 0.48f
                    drawText(textMeasurer, "暂无省钱数据", Offset(left + (plotWidth - headline.size.width) / 2f, centerY - 16.dp.toPx()), style = TextStyle(color = Color(0xFF6C829A), fontSize = 15.sp, fontWeight = FontWeight.SemiBold))
                    drawText(textMeasurer, "记录产生后，趋势曲线会在这里呈现", Offset(left + (plotWidth - hint.size.width) / 2f, centerY + 10.dp.toPx()), style = TextStyle(color = Color(0xFF8A9AAF), fontSize = 12.sp))
                    return@Canvas
                }
                val count = series.size
                val points = series.mapIndexed { index, point ->
                    val x = if (count == 1) {
                        left + plotWidth / 2f
                    } else {
                        left + plotWidth * index / (count - 1)
                    }
                    val y = top + plotHeight * (1f - (point.amount / maxValue).toFloat())
                    Offset(x, y)
                }

                if (count >= 2) {
                    // Use a gentle Catmull-Rom-to-Bezier conversion. The curve still
                    // passes through every real data point; only the corners are softened.
                    val curvePath = smoothCurvePath(points, top, top + plotHeight)
                    val fillPath = Path().apply {
                        addPath(curvePath)
                        lineTo(points.last().x, top + plotHeight)
                        lineTo(points.first().x, top + plotHeight)
                        close()
                    }
                    drawPath(
                        fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(primary.copy(alpha = 0.20f), primary.copy(alpha = 0.015f)),
                            startY = top,
                            endY = top + plotHeight,
                        ),
                    )

                    val linePath = curvePath
                    drawPath(
                        path = linePath,
                        color = primary,
                        style = Stroke(
                            width = 2.5.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round,
                        ),
                    )
                }

                series.forEachIndexed { index, point ->
                    if (markerMode == MarkerMode.ALL) {
                        drawMarker(
                            center = points[index],
                            color = primary,
                            selected = point.key == selectedKey,
                        )
                    }
                }

                val labelStep = max(1, ceil(count / 6.0).toInt())
                series.forEachIndexed { index, point ->
                    if (index % labelStep == 0 || index == count - 1) {
                        val layout = textMeasurer.measure(point.label, labelStyle)
                        val x = (points[index].x - layout.size.width / 2f)
                            .coerceIn(0f, (size.width - layout.size.width).coerceAtLeast(0f))
                        drawText(
                            textMeasurer = textMeasurer,
                            text = point.label,
                            topLeft = Offset(x, top + plotHeight + 8.dp.toPx()),
                            style = labelStyle,
                        )
                    }
                }
            }
        }
    }
}

private fun smoothCurvePath(points: List<Offset>, minY: Float, maxY: Float): Path =
    Path().apply {
        if (points.isEmpty()) return@apply
        moveTo(points.first().x, points.first().y)
        if (points.size == 1) return@apply

        for (index in 0 until points.lastIndex) {
            val p0 = points[(index - 1).coerceAtLeast(0)]
            val p1 = points[index]
            val p2 = points[index + 1]
            val p3 = points[(index + 2).coerceAtMost(points.lastIndex)]

            // A restrained 1/6 tangent keeps the curve smooth without creating
            // exaggerated overshoot around sharp rises or drops.
            val c1 = Offset(
                x = p1.x + (p2.x - p0.x) / 6f,
                y = (p1.y + (p2.y - p0.y) / 6f).coerceIn(minY, maxY),
            )
            val c2 = Offset(
                x = p2.x - (p3.x - p1.x) / 6f,
                y = (p2.y - (p3.y - p1.y) / 6f).coerceIn(minY, maxY),
            )
            cubicTo(c1.x, c1.y, c2.x, c2.y, p2.x, p2.y)
        }
    }

private fun DrawScope.drawMarker(center: Offset, color: Color, selected: Boolean) {
    if (selected) {
        drawCircle(
            color = color.copy(alpha = 0.18f),
            radius = 11.dp.toPx(),
            center = center,
        )
    }
    val radius = if (selected) 6.dp.toPx() else 4.dp.toPx()
    drawCircle(color = color, radius = radius, center = center)
    drawCircle(
        color = Color.White,
        radius = radius,
        center = center,
        style = Stroke(width = if (selected) 2.4.dp.toPx() else 1.8.dp.toPx()),
    )
}

private fun axisLabel(value: Double): String =
    if (value >= 100.0) {
        value.toInt().toString()
    } else {
        String.format(Locale.CHINA, "%.1f", value).trimEnd('0').trimEnd('.').ifBlank { "0" }
    }

@Composable
private fun SavingDetailDialog(
    point: SavingPoint,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(point.fullLabel, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "合计 +¥${DateUtils.money(point.amount)}",
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                )
            }
        },
        text = {
            if (point.entries.isEmpty()) {
                Text(
                    text = "这一天没有已使用的优惠券或补录记录",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(point.entries) { entry ->
                        SavingEntryRow(entry)
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("关闭") }
        },
    )
}

@Composable
private fun SavingEntryRow(entry: SavingEntry) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.10f),
            contentColor = MaterialTheme.colorScheme.primary,
        ) {
            Icon(
                imageVector = if (entry.kind == SavingKind.COUPON) Icons.Rounded.LocalOffer else Icons.Rounded.Savings,
                contentDescription = null,
                modifier = Modifier
                    .padding(8.dp)
                    .size(18.dp),
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(entry.title, style = MaterialTheme.typography.bodyMedium, maxLines = 2)
            Text(
                text = entry.subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = "+¥${DateUtils.money(entry.amount)}",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
        )
    }
}
