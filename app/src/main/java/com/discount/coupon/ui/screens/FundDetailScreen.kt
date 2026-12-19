package com.discount.coupon.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.discount.coupon.data.FundInvestment
import com.discount.coupon.data.expectedFundAmount
import com.discount.coupon.data.roundCents
import com.discount.coupon.ui.AppViewModel
import com.discount.coupon.ui.BuiltInFund
import com.discount.coupon.ui.components.ConfirmDialog
import com.discount.coupon.ui.components.ScreenTopBar
import com.discount.coupon.util.DateUtils
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun FundDetailScreen(
    vm: AppViewModel,
    fund: BuiltInFund,
    onBack: () -> Unit,
) {
    val total by vm.reinvestTotal.collectAsStateWithLifecycle()
    val actuals by vm.fundActuals.collectAsStateWithLifecycle()
    val investments by vm.fundInvestments.collectAsStateWithLifecycle()
    val allNav by vm.fundNavRows.collectAsStateWithLifecycle()

    val navHistory = remember(allNav, fund.code) {
        allNav.filter { it.code == fund.code }.sortedBy { it.navDate }
    }

    val latestNav = navHistory.lastOrNull()
    val actual = actuals.firstOrNull { it.code == fund.code }?.amount ?: 0.0
    val expected = expectedFundAmount(total)
    val remaining = roundCents((expected - actual).coerceAtLeast(0.0))
    val progress = if (expected <= 0.0) 0f else
        (actual / expected).toFloat().coerceIn(0f, 1f)

    val records = remember(investments, fund.code) {
        investments.filter { it.code == fund.code }
    }

    // 仅使用具有有效净值和份额的记录计算持仓盈亏。
    val pricedRecords = remember(records) {
        records.filter {
            val shares = it.shares
            val nav = it.unitNav
            shares != null && shares.isFinite() && shares > 0.0 &&
                nav != null && nav.isFinite() && nav > 0.0
        }
    }

    val totalInvestedCost = roundCents(
        records.sumOf { it.amount }
    )

    val pricedCost = roundCents(
        pricedRecords.sumOf { it.amount }
    )

    val totalShares = pricedRecords.sumOf {
        it.shares ?: 0.0
    }

    val estimatedMarketValue = latestNav
        ?.unitNav
        ?.takeIf { it.isFinite() && it > 0.0 }
        ?.let { totalShares * it }

    val estimatedProfitLoss = estimatedMarketValue?.let {
        roundCents(it - pricedCost)
    }

    val estimatedReturnRate =
        if (pricedCost > 0.0 && estimatedProfitLoss != null) {
            estimatedProfitLoss / pricedCost * 100.0
        } else {
            null
        }

    val recordsWithoutShares = records.size - pricedRecords.size

    // 按历史净值日回算当时已投入的份额和估算盈亏。
    // 历史补录沿用 Repository 的 15:00 截止规则。
    val profitHistory = remember(navHistory, pricedRecords) {
        val dayFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            .apply { isLenient = false }

        val tradeDateFormat = SimpleDateFormat(
            "yyyy-MM-dd HH:mm",
            Locale.US
        ).apply {
            isLenient = false
        }

        val datedRecords = pricedRecords.mapNotNull { item ->
            val tradeDateText = item.tradeDate?.takeIf {
                it.isNotBlank()
            }

            if (tradeDateText != null) {
                val parsedTradeDate = runCatching {
                    tradeDateFormat.parse(tradeDateText)
                        ?.takeIf {
                            tradeDateFormat.format(it) == tradeDateText
                        }
                }.getOrNull() ?: return@mapNotNull null

                val calendar = java.util.Calendar.getInstance().apply {
                    time = parsedTradeDate
                }

                // 15:00 及以后，从下一自然日开始计入。
                if (
                    calendar.get(java.util.Calendar.HOUR_OF_DAY) >= 15
                ) {
                    calendar.add(
                        java.util.Calendar.DAY_OF_MONTH,
                        1
                    )
                }

                Triple(
                    item,
                    dayFormat.format(calendar.time),
                    true
                )
            } else {
                Triple(
                    item,
                    dayFormat.format(Date(item.createdAt)),
                    false
                )
            }
        }

        navHistory.mapNotNull { nav ->
            if (!nav.unitNav.isFinite() || nav.unitNav <= 0.0) {
                return@mapNotNull null
            }

            val eligible = datedRecords.filter {
                    (_, eligibleDate, isHistorical) ->
                if (isHistorical) {
                    nav.navDate >= eligibleDate
                } else {
                    nav.navDate > eligibleDate
                }
            }.map { it.first }

            if (eligible.isEmpty()) {
                return@mapNotNull null
            }

            val shares = eligible.sumOf {
                it.shares ?: 0.0
            }

            val cost = eligible.sumOf {
                it.amount
            }

            if (shares <= 0.0 || !shares.isFinite()) {
                return@mapNotNull null
            }

            nav.navDate to roundCents(
                shares * nav.unitNav - cost
            )
        }
    }

    var showInvest by remember { mutableStateOf(false) }
    var editingRecord by remember {
        mutableStateOf<FundInvestment?>(null)
    }
    var deletingRecord by remember {
        mutableStateOf<FundInvestment?>(null)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                androidx.compose.ui.graphics.Brush.verticalGradient(
                    listOf(
                        Color(0xFF061326),
                        Color(0xFF0B1932),
                        Color(0xFF080F20),
                    )
                )
            )
    ) {
        ScreenTopBar(title = "基金详情", onBack = onBack)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // 主视觉：基金身份与实时持仓总览
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(28.dp),
                color = Color(0xFF142B4D).copy(alpha = 0.92f),
                border = androidx.compose.foundation.BorderStroke(
                    1.dp, Color(0xFF68D8FF).copy(alpha = 0.30f)
                ),
                shadowElevation = 14.dp,
            ) {
                Column(
                    modifier = Modifier
                        .background(
                            androidx.compose.ui.graphics.Brush.linearGradient(
                                listOf(
                                    Color(0xFF173B68),
                                    Color(0xFF18264D),
                                    Color(0xFF29204F),
                                )
                            )
                        )
                        .then(rememberGlassLight(Color(0xFF68DFFF)))
                        .padding(20.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFF70DFFF).copy(alpha = 0.14f),
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp, Color(0xFF70DFFF).copy(alpha = 0.32f)
                            )
                        ) {
                            Icon(
                                Icons.Rounded.AccountBalanceWallet,
                                contentDescription = null,
                                tint = Color(0xFF8BE7FF),
                                modifier = Modifier.padding(11.dp).size(23.dp),
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                fund.name,
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                "${fund.code}  ·  ${fund.tag}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFB7C9E8),
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(30.dp),
                            color = Color(0xFF69E6C0).copy(alpha = 0.13f),
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp, Color(0xFF69E6C0).copy(alpha = 0.35f)
                            )
                        ) {
                            Text(
                                "LIVE PORTFOLIO",
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                color = Color(0xFF79EAC8),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }

                    Spacer(Modifier.height(24.dp))
                    Text(
                        "当前持仓估算市值",
                        color = Color(0xFFB7C9E8),
                        style = MaterialTheme.typography.labelMedium,
                    )
                    Spacer(Modifier.height(5.dp))
                    Text(
                        estimatedMarketValue?.let { "¥${DateUtils.money(it)}" } ?: "--",
                        color = Color.White,
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "累计投入 ¥${DateUtils.money(totalInvestedCost)}",
                            color = Color(0xFFD2DDF2),
                            style = MaterialTheme.typography.labelMedium,
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            "·",
                            color = Color(0xFF7B91B8),
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            "最新净值 ${latestNav?.let { String.format("%.4f", it.unitNav) } ?: "--"}",
                            color = Color(0xFFD2DDF2),
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                    Spacer(Modifier.height(18.dp))
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        color = Color.White.copy(alpha = 0.07f),
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp, Color.White.copy(alpha = 0.10f)
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 13.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("浮动盈亏", color = Color(0xFFB7C9E8), style = MaterialTheme.typography.labelSmall)
                                Text(
                                    estimatedProfitLoss?.let {
                                        "${if (it > 0) "+" else ""}¥${DateUtils.money(it)}"
                                    } ?: "--",
                                    color = when {
                                        estimatedProfitLoss == null -> Color.White
                                        estimatedProfitLoss >= 0 -> Color(0xFF65E6BC)
                                        else -> Color(0xFFFF879D)
                                    },
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.ExtraBold,
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("持仓收益率", color = Color(0xFFB7C9E8), style = MaterialTheme.typography.labelSmall)
                                Text(
                                    estimatedReturnRate?.let { "${if (it > 0) "+" else ""}${String.format("%.2f", it)}%" } ?: "--",
                                    color = Color(0xFF8BE7FF),
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }
            }

            // 净值趋势：独立图表舱
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = Color(0xFF111F38).copy(alpha = 0.92f),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF6B9CD5).copy(alpha = 0.22f)),
                shadowElevation = 8.dp,
            ) {
                Column(Modifier.padding(17.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("NET ASSET VALUE", color = Color(0xFF7EA9D7), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                            Text("净值走势", color = Color.White, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFF6A9DFF).copy(alpha = 0.13f),
                        ) {
                            Text(
                                "${navHistory.size} 个交易日",
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                color = Color(0xFF9FC8FF),
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            latestNav?.let { String.format("%.4f", it.unitNav) } ?: "--",
                            color = Color.White,
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.ExtraBold,
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            latestNav?.dailyGrowthRate?.let { String.format("%+.2f%%", it) } ?: "等待同步",
                            color = if ((latestNav?.dailyGrowthRate ?: 0.0) >= 0) Color(0xFF65E6BC) else Color(0xFFFF879D),
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(bottom = 5.dp),
                        )
                    }
                    Text(
                        "净值日期  ${latestNav?.navDate ?: "--"}",
                        color = Color(0xFF8499BA),
                        style = MaterialTheme.typography.labelSmall,
                    )
                    Spacer(Modifier.height(12.dp))
                    if (navHistory.size >= 2) {
                        Canvas(
                            Modifier.fillMaxWidth().height(158.dp)
                        ) {
                            val values = navHistory.takeLast(90).map { it.unitNav }
                            val min = values.minOrNull() ?: 0.0
                            val max = values.maxOrNull() ?: 1.0
                            val range = (max - min).takeIf { it > 0 } ?: 1.0
                            val path = Path()
                            values.forEachIndexed { index, value ->
                                val x = size.width * index / (values.size - 1)
                                val y = size.height - ((value - min) / range).toFloat() * (size.height - 18f) - 9f
                                if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
                            }
                            val glowPath = Path().apply { addPath(path) }
                            drawPath(glowPath, Color(0xFF45CFFF).copy(alpha = 0.16f), style = Stroke(width = 12.dp.toPx(), cap = StrokeCap.Round))
                            drawPath(path, Color(0xFF69DFFF), style = Stroke(width = 2.8.dp.toPx(), cap = StrokeCap.Round))
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(navHistory.takeLast(90).first().navDate, color = Color(0xFF8195B5), style = MaterialTheme.typography.labelSmall)
                            Text(latestNav?.navDate ?: "--", color = Color(0xFF8195B5), style = MaterialTheme.typography.labelSmall)
                        }
                    } else {
                        Text("同步到历史净值后，将在这里显示走势。", color = Color(0xFF9EACC5), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 24.dp))
                    }
                    Spacer(Modifier.height(12.dp))
                    HorizontalDivider(color = Color(0xFF536B91).copy(alpha = 0.35f))
                    navHistory.takeLast(5).asReversed().forEach { row ->
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(row.navDate, Modifier.weight(1f), color = Color(0xFFAABBD5), style = MaterialTheme.typography.labelMedium)
                            Text(String.format("%.4f", row.unitNav), Modifier.weight(1f), color = Color.White, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                            Text(
                                row.dailyGrowthRate?.let { String.format("%+.2f%%", it) } ?: "--",
                                color = if ((row.dailyGrowthRate ?: 0.0) >= 0) Color(0xFF65E6BC) else Color(0xFFFF879D),
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                }
            }

            // 持仓盈亏数据卡
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = Color(0xFF111F38).copy(alpha = 0.94f),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF9C83FF).copy(alpha = 0.24f)),
            ) {
                Column(Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("POSITION ANALYTICS", color = Color(0xFFAA9BFF), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.weight(1f))
                        Text("持仓分析", color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FundDetailMetric("累计投入成本", "¥${DateUtils.money(totalInvestedCost)}", Color(0xFF8BDFFF), Modifier.weight(1f))
                        FundDetailMetric("可估算市值", estimatedMarketValue?.let { "¥${DateUtils.money(it)}" } ?: "--", Color(0xFFB9A2FF), Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FundDetailMetric("有效份额", String.format("%.2f", totalShares), Color(0xFF65E6BC), Modifier.weight(1f))
                        FundDetailMetric("已计入估算", "${pricedRecords.size} / ${records.size} 笔", Color(0xFFFFC77D), Modifier.weight(1f))
                    }
                    if (recordsWithoutShares > 0) {
                        Spacer(Modifier.height(12.dp))
                        Text(
                            "有 $recordsWithoutShares 笔旧投资记录缺少有效净值或份额。这些记录已计入累计投入成本，但暂不计入市值和盈亏；当前盈亏属于部分估算。",
                            color = Color(0xFFFFD18A),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        if (latestNav == null) "等待最新净值同步，暂时无法计算持仓市值。" else "按净值日期 ${latestNav.navDate} 估算。公布净值已反映日常管理费，不重复扣除管理费。",
                        color = Color(0xFF8FA2C1),
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }

            // 历史盈亏趋势
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = Color(0xFF111F38).copy(alpha = 0.92f),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF65E6BC).copy(alpha = 0.20f)),
            ) {
                Column(Modifier.padding(17.dp)) {
                    Text("PERFORMANCE HISTORY", color = Color(0xFF65CDB5), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    Text("历史持仓盈亏", color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("按历史净值回算已知份额部分，不代表实际每日结算收益。", color = Color(0xFF8FA2C1), style = MaterialTheme.typography.labelSmall)
                    if (profitHistory.size >= 2) {
                        val latestProfit = profitHistory.last().second
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "最新估算  ${if (latestProfit > 0) "+" else ""}¥${DateUtils.money(latestProfit)}",
                            color = if (latestProfit >= 0.0) Color(0xFF65E6BC) else Color(0xFFFF879D),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        Canvas(Modifier.fillMaxWidth().height(140.dp)) {
                            val values = profitHistory.takeLast(90).map { it.second }
                            val minValue = minOf(values.minOrNull() ?: 0.0, 0.0)
                            val maxValue = maxOf(values.maxOrNull() ?: 0.0, 0.0)
                            val range = (maxValue - minValue).takeIf { it > 0.0 } ?: 1.0
                            val top = 8.dp.toPx()
                            val bottom = size.height - 8.dp.toPx()
                            val zeroY = bottom - ((0.0 - minValue) / range).toFloat() * (bottom - top)
                            drawLine(Color(0xFF7C8EAD).copy(alpha = 0.5f), androidx.compose.ui.geometry.Offset(0f, zeroY), androidx.compose.ui.geometry.Offset(size.width, zeroY), 1.dp.toPx())
                            val path = Path()
                            values.forEachIndexed { index, value ->
                                val x = size.width * index / (values.size - 1)
                                val y = bottom - ((value - minValue) / range).toFloat() * (bottom - top)
                                if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
                            }
                            val lineColor = if ((values.lastOrNull() ?: 0.0) >= 0.0) Color(0xFF65E6BC) else Color(0xFFFF879D)
                            drawPath(path, lineColor.copy(alpha = 0.16f), style = Stroke(width = 11.dp.toPx(), cap = StrokeCap.Round))
                            drawPath(path, lineColor, style = Stroke(width = 2.8.dp.toPx(), cap = StrokeCap.Round))
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(profitHistory.takeLast(90).first().first, color = Color(0xFF8195B5), style = MaterialTheme.typography.labelSmall)
                            Text(profitHistory.last().first, color = Color(0xFF8195B5), style = MaterialTheme.typography.labelSmall)
                        }
                    } else {
                        Text("积累至少两个有效净值日和对应的份额记录后，将显示历史盈亏曲线。", modifier = Modifier.padding(vertical = 18.dp), color = Color(0xFF9EACC5), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            // 应投/实投与进度
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = Color(0xFF111F38).copy(alpha = 0.94f),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF6B9CD5).copy(alpha = 0.22f)),
            ) {
                Column(Modifier.padding(18.dp)) {
                    Text("INVESTMENT PLAN", color = Color(0xFF7EA9D7), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    Text("投资计划", color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FundDetailMetric("计划应投", "¥${DateUtils.money(expected)}", Color(0xFF8BDFFF), Modifier.weight(1f))
                        FundDetailMetric("累计实投", "¥${DateUtils.money(actual)}", Color(0xFFB9A2FF), Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(16.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("完成进度", color = Color(0xFFB8C8E2), style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                        Text("${(progress * 100).toInt()}%", color = Color(0xFF8BE7FF), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth().height(10.dp),
                        trackColor = Color(0xFF263958),
                        color = Color(0xFF62D7FF),
                    )
                    Spacer(Modifier.height(8.dp))
                    Text("待投入 ¥${DateUtils.money(remaining)}", color = Color(0xFF9EACC5), style = MaterialTheme.typography.labelSmall)
                    Spacer(Modifier.height(14.dp))
                    Button(
                        onClick = { showInvest = true },
                        enabled = remaining > 0.000001,
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Text(if (remaining > 0.000001) "＋  记录本次投资" else "已完成投资计划")
                    }
                }
            }

            // 投资流水
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = Color(0xFF111F38).copy(alpha = 0.94f),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF6B9CD5).copy(alpha = 0.22f)),
            ) {
                Column(Modifier.padding(17.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("TRANSACTION LOG", color = Color(0xFF7EA9D7), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                            Text("投资记录", color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }
                        Text("${records.size} 笔", color = Color(0xFF9CB4D8), style = MaterialTheme.typography.labelMedium)
                    }
                    Spacer(Modifier.height(8.dp))
                    if (records.isEmpty()) {
                        Text("还没有投资记录，点击上方「记录本次投资」录入金额。", color = Color(0xFF9EACC5), style = MaterialTheme.typography.bodySmall)
                    } else {
                        records.forEachIndexed { index, item ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = Color(0xFF68D8FF).copy(alpha = 0.12f),
                                ) {
                                    Icon(
                                        Icons.Rounded.AccountBalanceWallet,
                                        contentDescription = null,
                                        tint = Color(0xFF83DEFF),
                                        modifier = Modifier.padding(9.dp).size(19.dp),
                                    )
                                }
                                Spacer(Modifier.width(11.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        item.tradeDate?.takeIf { it.isNotBlank() } ?: DateUtils.formatDateTime(item.createdAt),
                                        color = Color.White,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        (if (index == 0) "最近一笔" else "第 ${records.size - index} 笔") + if (item.isEstimated) " · 历史估算" else " · 正常投资",
                                        color = Color(0xFF8FA2C1),
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                }
                                Text("+¥${DateUtils.money(item.amount)}", color = Color(0xFF65E6BC), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                IconButton(onClick = { editingRecord = item }) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "编辑投资记录", tint = Color(0xFF9CCEFF), modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = { deletingRecord = item }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "删除投资记录", tint = Color(0xFFFF91A5), modifier = Modifier.size(18.dp))
                                }
                            }
                            if (index < records.lastIndex) HorizontalDivider(color = Color(0xFF536B91).copy(alpha = 0.30f))
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }

    if (showInvest) {
        FundInvestmentDialog(
            title = fund.code,
            remaining = remaining,
            onDismiss = { showInvest = false },
            onConfirm = { value ->
                vm.addFundInvestment(fund.code, value)
                showInvest = false
            },
        )
    }

    editingRecord?.let { item ->
        val others = roundCents(
            records.filter { it.id != item.id }.sumOf { it.amount }
        )
        val maxAmount = roundCents(
            (expected - others).coerceAtLeast(0.0)
        )

        FundInvestmentDialog(
            title = fund.code,
            remaining = maxAmount,
            initialAmount = DateUtils.money(item.amount),
            isEdit = true,
            onDismiss = { editingRecord = null },
            onConfirm = { value ->
                vm.updateFundInvestment(item, value)
                editingRecord = null
            },
        )
    }

    deletingRecord?.let { item ->
        ConfirmDialog(
            title = "删除投资记录",
            message = "确定删除这笔 ¥${DateUtils.money(item.amount)} 的投资记录吗？删除后实际投资金额会自动重算。",
            confirmText = "删除",
            destructive = true,
            onConfirm = { vm.deleteFundInvestment(item) },
            onDismiss = { deletingRecord = null },
        )
    }
}


@Composable
private fun rememberGlassLight(accent: Color): Modifier {
    val transition = rememberInfiniteTransition(label = "glass-light")
    val phase by transition.animateFloat(
        initialValue = -0.45f,
        targetValue = 1.45f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "glass-light-phase",
    )
    val pulse by transition.animateFloat(
        initialValue = 0.72f,
        targetValue = 1.18f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1700, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "glass-light-pulse",
    )
    return Modifier.drawBehind {
        val glowCenter = Offset(size.width * phase, size.height * 0.18f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    accent.copy(alpha = 0.34f * pulse),
                    accent.copy(alpha = 0.12f * pulse),
                    Color.Transparent,
                ),
                center = glowCenter,
                radius = size.maxDimension * 0.92f,
            ),
            radius = size.maxDimension * 0.92f,
            center = glowCenter,
        )

        val x = size.width * phase
        drawLine(
            brush = Brush.linearGradient(
                colors = listOf(
                    Color.Transparent,
                    accent.copy(alpha = 0.24f * pulse),
                    Color.White.copy(alpha = 0.30f * pulse),
                    accent.copy(alpha = 0.18f * pulse),
                    Color.Transparent,
                ),
                start = Offset(x - size.width * 0.34f, 0f),
                end = Offset(x + size.width * 0.34f, size.height),
            ),
            start = Offset(x - size.width * 0.30f, 0f),
            end = Offset(x + size.width * 0.30f, size.height),
            strokeWidth = size.width * 0.34f,
        )
        drawLine(
            color = Color.White.copy(alpha = 0.18f * pulse),
            start = Offset(x - size.width * 0.10f, 0f),
            end = Offset(x + size.width * 0.10f, size.height),
            strokeWidth = 1.4.dp.toPx(),
        )
        drawLine(
            brush = Brush.horizontalGradient(
                listOf(Color.Transparent, accent.copy(alpha = 0.38f * pulse), Color.Transparent)
            ),
            start = Offset(0f, 1.5.dp.toPx()),
            end = Offset(size.width, 1.5.dp.toPx()),
            strokeWidth = 2.dp.toPx(),
        )
    }
}

@Composable
private fun FundDetailMetric(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFF1B2C4A).copy(alpha = 0.82f),
        border = androidx.compose.foundation.BorderStroke(1.dp, accent.copy(alpha = 0.22f)),
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 12.dp)) {
            Text(label, color = Color(0xFF9EAFCA), style = MaterialTheme.typography.labelSmall)
            Spacer(Modifier.height(5.dp))
            Text(value, color = accent, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

@Composable
private fun FundInvestmentDialog(
    title: String,
    remaining: Double,
    initialAmount: String = "",
    isEdit: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: (Double) -> Unit,
) {
    var input by remember(initialAmount) {
        mutableStateOf(initialAmount)
    }
    var error by remember {
        mutableStateOf<String?>(null)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (isEdit) "编辑投资 · $title" else "投资 · $title")
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val value = input.trim().toDoubleOrNull()
                    val rounded = value?.let {
                        roundCents(it)
                    }

                    when {
                        value == null || value <= 0 ->
                            error = "请输入大于 0 的金额"

                        value > 100_000_000.0 ->
                            error = "单笔金额不能超过 1 亿"

                        rounded == null || rounded <= 0.0 ->
                            error = "金额至少为 ¥0.01"

                        remaining <= 0.0 ->
                            error = "已达到应投资金额，不能超投"

                        rounded > remaining + 0.000001 ->
                            error = "不能超投，最多可填 ¥${DateUtils.money(remaining)}"

                        else -> {
                            onConfirm(rounded)
                            onDismiss()
                        }
                    }
                },
            ) {
                Text(if (isEdit) "保存修改" else "确认投资")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        },
        text = {
            Column {
                Text(
                    text = if (isEdit) {
                        "修改这笔投入金额，保存后会自动重算实际投资额，不能超过应投资金额。"
                    } else {
                        "输入本次投入金额，确认后会累加到该基金的实际投资额，并保留这次记录，不能超过应投资金额。"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = if (remaining <= 0.0) {
                        "当前没有可投额度"
                    } else if (isEdit) {
                        "这笔投资最多可填 ¥${DateUtils.money(remaining)}"
                    } else {
                        "本次最多可投 ¥${DateUtils.money(remaining)}，不能超投。"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = input,
                    onValueChange = {
                        input = it
                        error = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = {
                        Text(
                            if (isEdit) "修改后的投资金额"
                            else "本次投资金额"
                        )
                    },
                    prefix = { Text("¥") },
                    placeholder = { Text("0.00") },
                    singleLine = true,
                    isError = error != null,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal
                    ),
                )
                error?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = it,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
    )
}
