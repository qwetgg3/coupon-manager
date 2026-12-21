package com.discount.coupon.ui.screens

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

    val pricedCost = roundCents(pricedRecords.filter { it.transactionType == "BUY" }.sumOf { it.amount })
    val cashDividendTotal = roundCents(records.filter { it.transactionType == "CASH_DIVIDEND" }.sumOf { it.dividendAmount })
    val reinvestDividendTotal = roundCents(records.filter { it.transactionType == "REINVEST_DIVIDEND" }.sumOf { it.dividendAmount })

    val totalShares = pricedRecords.sumOf {
        it.shares ?: 0.0
    }

    val estimatedMarketValue = latestNav
        ?.unitNav
        ?.takeIf { it.isFinite() && it > 0.0 }
        ?.let { totalShares * it }

    val estimatedProfitLoss = estimatedMarketValue?.let {
        roundCents(it + cashDividendTotal - pricedCost)
    }

    val estimatedReturnRate =
        if (pricedCost > 0.0 && estimatedProfitLoss != null) {
            estimatedProfitLoss / pricedCost * 100.0
        } else {
            null
        }

    val recordsWithoutShares = records.count { it.transactionType == "BUY" } - pricedRecords.count { it.transactionType == "BUY" }

    // 按历史净值日回算当时已投入的份额和估算盈亏。
    // 历史补录沿用 Repository 的 15:00 截止规则。
    val profitHistory = remember(navHistory, records) {
        val dayFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            .apply { isLenient = false }

        val tradeDateFormat = SimpleDateFormat(
            "yyyy-MM-dd HH:mm",
            Locale.US
        ).apply {
            isLenient = false
        }

        val datedRecords = records.mapNotNull { item ->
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

            val cost = eligible.filter { it.transactionType == "BUY" && it.shares?.let { shares -> shares.isFinite() && shares > 0.0 } == true }.sumOf { it.amount }
            val cashDividends = eligible.filter { it.transactionType == "CASH_DIVIDEND" }.sumOf { it.dividendAmount }

            if (shares <= 0.0 || !shares.isFinite()) {
                return@mapNotNull null
            }

            nav.navDate to roundCents(
                shares * nav.unitNav + cashDividends - cost
            )
        }
    }

    var showInvest by remember { mutableStateOf(false) }
    var showDividend by remember { mutableStateOf(false) }
    var editingRecord by remember {
        mutableStateOf<FundInvestment?>(null)
    }
    var deletingRecord by remember {
        mutableStateOf<FundInvestment?>(null)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .liquidGlassBackdrop()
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
                color = Color.White.copy(alpha = 0.74f),
                border = androidx.compose.foundation.BorderStroke(
                    1.dp, Color(0xFF3985C8).copy(alpha = 0.28f)
                ),
                shadowElevation = 14.dp,
            ) {
                Column(
                    modifier = Modifier
                        .background(
                            androidx.compose.ui.graphics.Brush.linearGradient(
                                listOf(
                                    Color(0xFFDCEEFF).copy(alpha = 0.86f),
                                    Color(0xFFECE7FF).copy(alpha = 0.86f),
                                    Color(0xFFE4F4F0).copy(alpha = 0.86f),
                                )
                            )
                        )
                        .then(rememberGlassLight(Color(0xFF68DFFF)))
                        .padding(20.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFF3985C8).copy(alpha = 0.10f),
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp, Color(0xFF3985C8).copy(alpha = 0.24f)
                            )
                        ) {
                            Icon(
                                Icons.Rounded.AccountBalanceWallet,
                                contentDescription = null,
                                tint = Color(0xFF236BC2),
                                modifier = Modifier.padding(11.dp).size(23.dp),
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                fund.name,
                                style = MaterialTheme.typography.titleMedium,
                                color = Color(0xFF183653),
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                "${fund.code}  ·  ${fund.tag}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF526A86),
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(30.dp),
                            color = Color(0xFF16845F).copy(alpha = 0.10f),
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp, Color(0xFF16845F).copy(alpha = 0.24f)
                            )
                        ) {
                            Text(
                                "LIVE PORTFOLIO",
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                color = Color(0xFF16845F),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }

                    Spacer(Modifier.height(24.dp))
                    Text(
                        "当前持仓估算市值",
                        color = Color(0xFF526A86),
                        style = MaterialTheme.typography.labelMedium,
                    )
                    Spacer(Modifier.height(5.dp))
                    Text(
                        estimatedMarketValue?.let { "¥${DateUtils.money(it)}" } ?: "--",
                        color = Color(0xFF183653),
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "实际买入支出 ¥${DateUtils.money(totalInvestedCost)}",
                            color = Color(0xFF405A78),
                            style = MaterialTheme.typography.labelMedium,
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            "·",
                            color = Color(0xFF7C91AA),
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            "最新净值 ${latestNav?.let { String.format("%.4f", it.unitNav) } ?: "--"}",
                            color = Color(0xFF405A78),
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                    Spacer(Modifier.height(18.dp))
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        color = Color(0xFF3985C8).copy(alpha = 0.055f),
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp, Color(0xFFBBD9F2).copy(alpha = 0.65f)
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 13.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("浮动盈亏", color = Color(0xFF526A86), style = MaterialTheme.typography.labelSmall)
                                Text(
                                    estimatedProfitLoss?.let {
                                        "${if (it > 0) "+" else ""}¥${DateUtils.money(it)}"
                                    } ?: "--",
                                    color = when {
                                        estimatedProfitLoss == null -> Color(0xFF526A86)
                                        estimatedProfitLoss >= 0 -> Color(0xFF16845F)
                                        else -> Color(0xFFD94367)
                                    },
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.ExtraBold,
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("持仓收益率", color = Color(0xFF526A86), style = MaterialTheme.typography.labelSmall)
                                Text(
                                    estimatedReturnRate?.let { "${if (it > 0) "+" else ""}${String.format("%.2f", it)}%" } ?: "--",
                                    color = Color(0xFF236BC2),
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
                color = Color.White.copy(alpha = 0.84f),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFBBD9F2).copy(alpha = 0.22f)),
                shadowElevation = 8.dp,
            ) {
                Column(Modifier.then(rememberGlassLight(Color(0xFF3985C8))).padding(17.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("NET ASSET VALUE", color = Color(0xFF5D78A0), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                            Text("净值走势", color = Color(0xFF183653), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFF3985C8).copy(alpha = 0.12f),
                        ) {
                            Text(
                                "${navHistory.size} 个交易日",
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                color = Color(0xFF236BC2),
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            latestNav?.let { String.format("%.4f", it.unitNav) } ?: "--",
                            color = Color(0xFF183653),
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.ExtraBold,
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            latestNav?.dailyGrowthRate?.let { String.format("%+.2f%%", it) } ?: "等待同步",
                            color = if ((latestNav?.dailyGrowthRate ?: 0.0) >= 0) Color(0xFF16845F) else Color(0xFFD94367),
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(bottom = 5.dp),
                        )
                    }
                    Text(
                        "净值日期  ${latestNav?.navDate ?: "--"}",
                        color = Color(0xFF5D718B),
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
                            drawPath(glowPath, Color(0xFF3985C8).copy(alpha = 0.16f), style = Stroke(width = 12.dp.toPx(), cap = StrokeCap.Round))
                            drawPath(path, Color(0xFF3985C8), style = Stroke(width = 2.8.dp.toPx(), cap = StrokeCap.Round))
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(navHistory.takeLast(90).first().navDate, color = Color(0xFF60738D), style = MaterialTheme.typography.labelSmall)
                            Text(latestNav?.navDate ?: "--", color = Color(0xFF60738D), style = MaterialTheme.typography.labelSmall)
                        }
                    } else {
                        Text("同步到历史净值后，将在这里显示走势。", color = Color(0xFF5D718B), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 24.dp))
                    }
                    Spacer(Modifier.height(12.dp))
                    HorizontalDivider(color = Color(0xFFC8D4E8).copy(alpha = 0.35f))
                    navHistory.takeLast(5).asReversed().forEach { row ->
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(row.navDate, Modifier.weight(1f), color = Color(0xFF526A86), style = MaterialTheme.typography.labelMedium)
                            Text(String.format("%.4f", row.unitNav), Modifier.weight(1f), color = Color(0xFF183653), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                            Text(
                                row.dailyGrowthRate?.let { String.format("%+.2f%%", it) } ?: "--",
                                color = if ((row.dailyGrowthRate ?: 0.0) >= 0) Color(0xFF16845F) else Color(0xFFD94367),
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
                color = Color.White.copy(alpha = 0.86f),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF7655C9).copy(alpha = 0.24f)),
            ) {
                Column(Modifier.then(rememberGlassLight(Color(0xFF7655C9))).padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("POSITION ANALYTICS", color = Color(0xFF7655C9), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.weight(1f))
                        Text("持仓分析", color = Color(0xFF183653), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FundDetailMetric("实际买入支出", "¥${DateUtils.money(totalInvestedCost)}", Color(0xFF3985C8), Modifier.weight(1f))
                        FundDetailMetric("可估算市值", estimatedMarketValue?.let { "¥${DateUtils.money(it)}" } ?: "--", Color(0xFF7655C9), Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FundDetailMetric("有效份额", String.format("%.2f", totalShares), Color(0xFF16845F), Modifier.weight(1f))
                        FundDetailMetric("已计入估算", "${pricedRecords.size} / ${records.size} 笔", Color(0xFFB7791F), Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FundDetailMetric("现金分红", "¥${DateUtils.money(cashDividendTotal)}", Color(0xFF16845F), Modifier.weight(1f))
                        FundDetailMetric("红利再投资", "¥${DateUtils.money(reinvestDividendTotal)}", Color(0xFF7655C9), Modifier.weight(1f))
                    }
                    if (recordsWithoutShares > 0) {
                        Spacer(Modifier.height(12.dp))
                        Text(
                            "有 $recordsWithoutShares 笔旧投资记录缺少有效净值或份额。这些记录已计入累计投入成本，但暂不计入市值和盈亏；当前盈亏属于部分估算。",
                            color = Color(0xFF9A6516),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        if (latestNav == null) "等待最新净值同步，暂时无法计算持仓市值。" else "按净值日期 ${latestNav.navDate} 估算。公布净值已反映日常管理费，不重复扣除管理费。",
                        color = Color(0xFF5D718B),
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }

            // 历史盈亏趋势
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = Color.White.copy(alpha = 0.84f),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF16845F).copy(alpha = 0.20f)),
            ) {
                Column(Modifier.then(rememberGlassLight(Color(0xFF238B69))).padding(17.dp)) {
                    Text("PERFORMANCE HISTORY", color = Color(0xFF238B69), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    Text("历史持仓盈亏", color = Color(0xFF183653), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("按历史净值回算已知份额部分，不代表实际每日结算收益。", color = Color(0xFF5D718B), style = MaterialTheme.typography.labelSmall)
                    if (profitHistory.size >= 2) {
                        val latestProfit = profitHistory.last().second
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "最新估算  ${if (latestProfit > 0) "+" else ""}¥${DateUtils.money(latestProfit)}",
                            color = if (latestProfit >= 0.0) Color(0xFF16845F) else Color(0xFFD94367),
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
                            drawLine(Color(0xFF90A1B6).copy(alpha = 0.5f), androidx.compose.ui.geometry.Offset(0f, zeroY), androidx.compose.ui.geometry.Offset(size.width, zeroY), 1.dp.toPx())
                            val path = Path()
                            values.forEachIndexed { index, value ->
                                val x = size.width * index / (values.size - 1)
                                val y = bottom - ((value - minValue) / range).toFloat() * (bottom - top)
                                if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
                            }
                            val lineColor = if ((values.lastOrNull() ?: 0.0) >= 0.0) Color(0xFF16845F) else Color(0xFFD94367)
                            drawPath(path, lineColor.copy(alpha = 0.16f), style = Stroke(width = 11.dp.toPx(), cap = StrokeCap.Round))
                            drawPath(path, lineColor, style = Stroke(width = 2.8.dp.toPx(), cap = StrokeCap.Round))
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(profitHistory.takeLast(90).first().first, color = Color(0xFF60738D), style = MaterialTheme.typography.labelSmall)
                            Text(profitHistory.last().first, color = Color(0xFF60738D), style = MaterialTheme.typography.labelSmall)
                        }
                    } else {
                        Text("积累至少两个有效净值日和对应的份额记录后，将显示历史盈亏曲线。", modifier = Modifier.padding(vertical = 18.dp), color = Color(0xFF5D718B), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            // 应投/实投与进度
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = Color.White.copy(alpha = 0.86f),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFBBD9F2).copy(alpha = 0.22f)),
            ) {
                Column(Modifier.then(rememberGlassLight(Color(0xFF3985C8))).padding(18.dp)) {
                    Text("INVESTMENT PLAN", color = Color(0xFF5D78A0), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    Text("投资计划", color = Color(0xFF183653), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FundDetailMetric("计划应投", "¥${DateUtils.money(expected)}", Color(0xFF3985C8), Modifier.weight(1f))
                        FundDetailMetric("累计实投", "¥${DateUtils.money(actual)}", Color(0xFF7655C9), Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(16.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("完成进度", color = Color(0xFF526A86), style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                        Text("${(progress * 100).toInt()}%", color = Color(0xFF236BC2), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth().height(10.dp),
                        trackColor = Color(0xFFDCE6F2),
                        color = Color(0xFF3985C8),
                    )
                    Spacer(Modifier.height(8.dp))
                    Text("待投入 ¥${DateUtils.money(remaining)}", color = Color(0xFF5D718B), style = MaterialTheme.typography.labelSmall)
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

            TextButton(onClick = { showDividend = true }, modifier = Modifier.fillMaxWidth()) { Text("＋  记录分红（现金 / 红利再投资）") }

            // 投资流水
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = Color.White.copy(alpha = 0.86f),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFBBD9F2).copy(alpha = 0.22f)),
            ) {
                Column(Modifier.then(rememberGlassLight(Color(0xFF3985C8))).padding(17.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("TRANSACTION LOG", color = Color(0xFF5D78A0), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                            Text("投资记录", color = Color(0xFF183653), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }
                        Text("${records.size} 笔", color = Color(0xFF526A86), style = MaterialTheme.typography.labelMedium)
                    }
                    Spacer(Modifier.height(8.dp))
                    if (records.isEmpty()) {
                        Text("还没有投资记录，点击上方「记录本次投资」录入金额。", color = Color(0xFF5D718B), style = MaterialTheme.typography.bodySmall)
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
                                        tint = Color(0xFF236BC2),
                                        modifier = Modifier.padding(9.dp).size(19.dp),
                                    )
                                }
                                Spacer(Modifier.width(11.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        item.tradeDate?.takeIf { it.isNotBlank() } ?: DateUtils.formatDateTime(item.createdAt),
                                        color = Color(0xFF183653),
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        when (item.transactionType) { "CASH_DIVIDEND" -> "现金分红"; "REINVEST_DIVIDEND" -> "红利再投资"; else -> (if (index == 0) "最近一笔" else "第 ${records.size - index} 笔") + if (item.isEstimated) " · 历史估算" else " · 正常投资" },
                                        color = Color(0xFF5D718B),
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                }
                                Text(if (item.transactionType == "BUY") "-¥${DateUtils.money(item.amount)}" else "+¥${DateUtils.money(item.dividendAmount)}", color = if (item.transactionType == "BUY") Color(0xFF236BC2) else Color(0xFF16845F), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                IconButton(onClick = { editingRecord = item }) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "编辑投资记录", tint = Color(0xFF236BC2), modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = { deletingRecord = item }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "删除投资记录", tint = Color(0xFFD94367), modifier = Modifier.size(18.dp))
                                }
                            }
                            if (index < records.lastIndex) HorizontalDivider(color = Color(0xFFC8D4E8).copy(alpha = 0.30f))
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }

    if (showDividend) { FundDividendDialog(onDismiss = { showDividend = false }, onConfirm = { amount, nav, reinvest -> vm.addFundDividend(fund.code, amount, nav, reinvest) }) }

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
        if (item.transactionType == "BUY") {
            val others = roundCents(records.filter { it.id != item.id && it.transactionType == "BUY" }.sumOf { it.amount })
            val maxAmount = roundCents((expected - others).coerceAtLeast(0.0))
            FundInvestmentDialog(title = fund.code, remaining = maxAmount, initialAmount = DateUtils.money(item.amount), isEdit = true, onDismiss = { editingRecord = null }, onConfirm = { value -> vm.updateFundInvestment(item, value); editingRecord = null })
        } else {
            FundDividendDialog(initialAmount = DateUtils.money(item.dividendAmount), initialNav = item.unitNav?.toString() ?: "", initialReinvest = item.transactionType == "REINVEST_DIVIDEND", onDismiss = { editingRecord = null }, onConfirm = { amount, nav, reinvest -> vm.updateFundDividend(item.copy(transactionType = if (reinvest) "REINVEST_DIVIDEND" else "CASH_DIVIDEND"), amount, nav); editingRecord = null })
        }
    }
    deletingRecord?.let { item ->
        ConfirmDialog(
            title = "删除投资记录",
            message = if (item.transactionType == "BUY") "确定删除这笔 ¥${DateUtils.money(item.amount)} 的买入记录吗？删除后实际投入金额会自动重算。" else "确定删除这笔 ¥${DateUtils.money(item.dividendAmount)} 的分红记录吗？删除后分红与持有份额会自动重算。",
            confirmText = "删除",
            destructive = true,
            onConfirm = { vm.deleteFundInvestment(item) },
            onDismiss = { deletingRecord = null },
        )
    }
}


@Composable
private fun FundDividendDialog(
    initialAmount: String = "",
    initialNav: String = "",
    initialReinvest: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: (Double, Double, Boolean) -> Unit,
) {
    var amount by remember(initialAmount) { mutableStateOf(initialAmount) }
    var nav by remember(initialNav) { mutableStateOf(initialNav) }
    var reinvest by remember(initialReinvest) { mutableStateOf(initialReinvest) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("记录基金分红") },
        text = {
            Column {
                Text("现金分红会保留为现金收益；红利再投资会按确认净值增加持有份额，不计入新增买入支出。", style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(value = amount, onValueChange = { amount = it; error = null }, label = { Text("分红金额（元）") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = nav, onValueChange = { nav = it; error = null }, label = { Text("分红确认净值") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { reinvest = false }) { Text(if (!reinvest) "✓ 现金分红" else "现金分红") }
                    TextButton(onClick = { reinvest = true }) { Text(if (reinvest) "✓ 红利再投资" else "红利再投资") }
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val a = amount.toDoubleOrNull()
                val n = nav.toDoubleOrNull()
                if (a == null || !a.isFinite() || a <= 0.0) error = "请输入有效分红金额"
                else if (n == null || !n.isFinite() || n <= 0.0) error = "请输入有效确认净值"
                else { onConfirm(a, n, reinvest); onDismiss() }
            }) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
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
        color = Color(0xFFF4F8FF),
        border = androidx.compose.foundation.BorderStroke(1.dp, accent.copy(alpha = 0.22f)),
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 12.dp)) {
            Text(label, color = Color(0xFF526A86), style = MaterialTheme.typography.labelSmall)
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
