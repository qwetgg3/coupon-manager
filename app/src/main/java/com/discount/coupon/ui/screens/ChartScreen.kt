package com.discount.coupon.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.discount.coupon.ui.AppViewModel
import com.discount.coupon.ui.components.GradientText
import com.discount.coupon.ui.components.ScreenTopBar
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

private enum class DayView(val label: String) {
    FIRST_HALF("上半月"),
    SECOND_HALF("下半月"),
    WEEK("最近一周"),
}

private enum class MarkerMode {
    ALL,
    NONE,
}

private data class DayRange(val start: LocalDate, val end: LocalDate)

@Composable
fun ChartScreen(vm: AppViewModel, onBack: () -> Unit) {
    val coupons by vm.coupons.collectAsStateWithLifecycle()
    val manualSavings by vm.manualSavings.collectAsStateWithLifecycle()
    val zone = remember { ZoneId.systemDefault() }
    val today = remember { LocalDate.now() }
    val entries = remember(coupons, manualSavings) { SavingStats.entries(coupons, manualSavings) }

    var granularity by remember { mutableStateOf(ChartGranularity.DAY) }
    var dayView by remember { mutableStateOf(DayView.FIRST_HALF) }
    var monthPage by remember { mutableStateOf(Int.MAX_VALUE) }
    var yearPage by remember { mutableStateOf(Int.MAX_VALUE) }
    var weekDetail by remember { mutableStateOf<DayRange?>(null) }
    var selectedKey by remember { mutableStateOf<String?>(null) }

    val daySeries = remember(entries, dayView, today) {
        when (dayView) {
            DayView.FIRST_HALF -> SavingStats.daySeries(entries, today.minusDays(29), today.minusDays(15), zone)
            DayView.SECOND_HALF -> SavingStats.daySeries(entries, today.minusDays(14), today, zone)
            DayView.WEEK -> SavingStats.daySeries(entries, today.minusDays(6), today, zone)
        }
    }
    val monthBuckets = remember(entries, today) { SavingStats.bucketedSeries(entries, 7, today, zone) }
    val yearBuckets = remember(entries, today) { SavingStats.bucketedSeries(entries, 15, today, zone) }
    val monthPageCount = ((monthBuckets.size + 11) / 12).coerceAtLeast(1)
    val monthCurrentPage = monthPage.coerceIn(0, monthPageCount - 1)
    val monthPagePoints = remember(monthBuckets, monthCurrentPage) {
        monthBuckets.drop(monthCurrentPage * 12).take(12)
    }
    val yearPageCount = ((yearBuckets.size + 23) / 24).coerceAtLeast(1)
    val yearCurrentPage = yearPage.coerceIn(0, yearPageCount - 1)
    val yearPagePoints = remember(yearBuckets, yearCurrentPage) {
        yearBuckets.drop(yearCurrentPage * 24).take(24)
    }
    val weekDetailSeries = remember(entries, weekDetail) {
        weekDetail?.let { SavingStats.daySeries(entries, it.start, it.end, zone) } ?: emptyList()
    }

    val currentSeries = when (granularity) {
        ChartGranularity.DAY -> daySeries
        ChartGranularity.MONTH -> if (weekDetail != null) weekDetailSeries else monthPagePoints
        ChartGranularity.YEAR -> yearPagePoints
    }
    val markerMode = if (granularity == ChartGranularity.YEAR) MarkerMode.NONE else MarkerMode.ALL
    val total = remember(currentSeries) { currentSeries.sumOf { it.amount } }
    val activePeriods = remember(currentSeries) { currentSeries.count { it.amount > 0 } }
    val selectedPoint = currentSeries.firstOrNull { it.key == selectedKey }

    val rangeText = when {
        granularity == ChartGranularity.DAY -> when (dayView) {
            DayView.FIRST_HALF -> "最近一个月的上半月（${dateRange(today.minusDays(29), today.minusDays(15))}，15 天）"
            DayView.SECOND_HALF -> "最近一个月的下半月（${dateRange(today.minusDays(14), today)}，15 天）"
            DayView.WEEK -> "最近一周（${dateRange(today.minusDays(6), today)}，7 天）"
        }
        granularity == ChartGranularity.MONTH && weekDetail != null ->
            "${dateRange(weekDetail!!.start, weekDetail!!.end)}，每天一个数据点"
        granularity == ChartGranularity.MONTH ->
            "${pageRangeText(monthPagePoints)}（每 7 天一个数据点，每 12 个点一页）"
        else ->
            "${pageRangeText(yearPagePoints)}（每 15 天一个数据点，每 24 个点一页）"
    }
    val chartTitle = when {
        granularity == ChartGranularity.DAY -> "金额趋势"
        granularity == ChartGranularity.MONTH && weekDetail != null -> "7天每日曲线"
        granularity == ChartGranularity.MONTH -> "每7天金额趋势"
        else -> "每15天金额趋势"
    }
    val hint = when {
        granularity == ChartGranularity.DAY ->
            "点击数据点查看当天的优惠券与补录明细。"
        granularity == ChartGranularity.MONTH && weekDetail != null ->
            "这是所选 7 天的每日曲线，点击数据点查看当天明细。"
        granularity == ChartGranularity.MONTH ->
            "点击每 7 天的数据点，查看该 7 天的每日曲线。"
        else ->
            "每年曲线以 15 天为一个数据点，每 24 个点生成一页，不显示可点击数据点。"
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = { ScreenTopBar(title = "省钱曲线", onBack = onBack) },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .liquidGlassBackdrop()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 40.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text(
                    text = "已使用优惠券与手动补录会出现在曲线中；已过期优惠券不计入金额。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChartGranularity.entries.forEach { option ->
                        FilterChip(
                            selected = granularity == option,
                            onClick = {
                                granularity = option
                                selectedKey = null
                                weekDetail = null
                            },
                            label = { Text(option.label) },
                        )
                    }
                }
            }

            if (granularity == ChartGranularity.DAY) {
                item {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        DayView.entries.forEach { option ->
                            FilterChip(
                                selected = dayView == option,
                                onClick = {
                                    dayView = option
                                    selectedKey = null
                                },
                                label = { Text(option.label) },
                            )
                        }
                    }
                }
            }

            if (granularity == ChartGranularity.MONTH) {
                item {
                    if (weekDetail != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedButton(
                                onClick = {
                                    weekDetail = null
                                    selectedKey = null
                                },
                            ) { Text("返回每月曲线") }
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = "7天每日曲线",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    } else {
                        PageControls(
                            page = monthCurrentPage,
                            pageCount = monthPageCount,
                            rangeText = pageRangeText(monthPagePoints),
                            onPrev = {
                                monthPage = (monthCurrentPage - 1).coerceAtLeast(0)
                                selectedKey = null
                            },
                            onNext = {
                                monthPage = (monthCurrentPage + 1).coerceAtMost(monthPageCount - 1)
                                selectedKey = null
                            },
                        )
                    }
                }
            }

            if (granularity == ChartGranularity.YEAR) {
                item {
                    PageControls(
                        page = yearCurrentPage,
                        pageCount = yearPageCount,
                        rangeText = pageRangeText(yearPagePoints),
                        onPrev = {
                            yearPage = (yearCurrentPage - 1).coerceAtLeast(0)
                            selectedKey = null
                        },
                        onNext = {
                            yearPage = (yearCurrentPage + 1).coerceAtMost(yearPageCount - 1)
                            selectedKey = null
                        },
                    )
                }
            }

            item {
                Text(
                    text = rangeText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            item {
                ChartSummaryCard(
                    title = "${granularity.label}合计",
                    total = total,
                    subtitle = "当前视图共 $activePeriods 个周期有省钱记录",
                )
            }

            item {
                ChartCard(
                    series = currentSeries,
                    selectedKey = selectedKey,
                    markerMode = markerMode,
                    title = chartTitle,
                    onSelect = { key ->
                        if (granularity == ChartGranularity.MONTH && weekDetail == null) {
                            val bucket = monthPagePoints.firstOrNull { it.key == key }
                            val start = bucket?.startDate
                            val end = bucket?.endDate
                            if (start != null && end != null) {
                                weekDetail = DayRange(start, end)
                                selectedKey = null
                            }
                        } else if (granularity != ChartGranularity.YEAR) {
                            selectedKey = key
                        }
                    },
                )
            }

            item {
                Text(
                    text = hint,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    if (selectedPoint != null && granularity != ChartGranularity.YEAR) {
        SavingDetailDialog(
            point = selectedPoint,
            onDismiss = { selectedKey = null },
        )
    }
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
                            val plotWidth = (size.width - left - right).coerceAtLeast(1f)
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

                if (series.isEmpty()) return@Canvas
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
    val radius = if (selected) 6.dp.toPx() else 4.dp.toPx()
    drawCircle(color = color, radius = radius, center = center)
    drawCircle(
        color = if (selected) color else Color.White,
        radius = radius,
        center = center,
        style = Stroke(width = 2.dp.toPx()),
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
