package com.discount.coupon.ui.screens

import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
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
import com.discount.coupon.data.expectedFundAmount
import com.discount.coupon.data.roundCents
import com.discount.coupon.ui.AppViewModel
import com.discount.coupon.ui.BuiltInFund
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
    val allDividends by vm.fundDividends.collectAsStateWithLifecycle()
    val ledgerRows by vm.fundLedgerTransactions.collectAsStateWithLifecycle()

    val navHistory = remember(allNav, fund.code) {
        allNav.filter { it.code == fund.code }.sortedBy { it.navDate }
    }

    val chartRanges = listOf("自成立以来", "近 5 年", "近 3 年", "近 1 年", "近 6 个月", "近 1 个月")
    var selectedRange by remember { mutableStateOf("自成立以来") }
    val rangeStartDate = remember(selectedRange) {
        if (selectedRange == "自成立以来") null else {
            val calendar = java.util.Calendar.getInstance()
            when (selectedRange) {
                "近 5 年" -> calendar.add(java.util.Calendar.YEAR, -5)
                "近 3 年" -> calendar.add(java.util.Calendar.YEAR, -3)
                "近 1 年" -> calendar.add(java.util.Calendar.YEAR, -1)
                "近 6 个月" -> calendar.add(java.util.Calendar.MONTH, -6)
                "近 1 个月" -> calendar.add(java.util.Calendar.MONTH, -1)
            }
            SimpleDateFormat("yyyy-MM-dd", Locale.US).format(calendar.time)
        }
    }
    val visibleNavHistory = remember(navHistory, rangeStartDate) {
        if (rangeStartDate == null) navHistory else navHistory.filter { it.navDate >= rangeStartDate }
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

    val ledgerForFund = remember(ledgerRows, fund.code) {
        ledgerRows.filter { it.code == fund.code }
    }
    val confirmedDividends = remember(ledgerForFund) {
        ledgerForFund.filter { it.type == "DIVIDEND_REINVESTMENT" && it.status == "CONFIRMED" }
    }
    val cumulativeDividend = confirmedDividends.sumOf { it.dividendAmount }
    val totalInvestedCost = roundCents(
        ledgerForFund.filter { it.type == "SUBSCRIPTION" && it.status in setOf("PRICED", "CONFIRMED") && !it.isEstimated }
            .sumOf { it.amount }
    )
    val pricedRecords = remember(records) {
        records.filter {
            val shares = it.shares
            val nav = it.unitNav
            shares != null && shares.isFinite() && shares > 0.0 &&
                nav != null && nav.isFinite() && nav > 0.0
        }
    }
    val pricedCost = roundCents(pricedRecords.sumOf { it.amount })
    val recordsWithoutShares = records.size - pricedRecords.size

    val currentLedgerSnapshot = latestNav?.let { nav ->
        runCatching {
            com.discount.coupon.data.FundLedgerV2Engine.snapshot(
                code = fund.code,
                asOfDate = nav.navDate,
                transactions = ledgerForFund,
                unitNav = nav.unitNav,
            )
        }.getOrNull()
    }
    val totalShares = currentLedgerSnapshot?.confirmedShares ?: 0.0
    val reinvestedShares = confirmedDividends
        .filter { !it.effectiveDate.isNullOrBlank() && latestNav != null && it.effectiveDate <= latestNav.navDate }
        .sumOf { it.sharesDelta }

    val estimatedMarketValue = currentLedgerSnapshot?.marketValue
    val estimatedProfitLoss = currentLedgerSnapshot?.profitLoss?.let { roundCents(it) }
    val estimatedReturnRate = currentLedgerSnapshot?.returnRatePercent

    // 历史曲线只按实际确认的生效日期回算；历史估算记录不会冒充真实持仓。
    val profitHistory = remember(navHistory, ledgerForFund, fund.code) {
        navHistory.mapNotNull { nav ->
            if (!nav.unitNav.isFinite() || nav.unitNav <= 0.0) return@mapNotNull null
            val snapshot = runCatching {
                com.discount.coupon.data.FundLedgerV2Engine.snapshot(
                    code = fund.code,
                    asOfDate = nav.navDate,
                    transactions = ledgerForFund,
                    unitNav = nav.unitNav,
                )
            }.getOrNull() ?: return@mapNotNull null
            val profit = snapshot.profitLoss ?: return@mapNotNull null
            val capital = snapshot.grossSubscriptions
            if (snapshot.confirmedShares <= 0.0 || capital <= 0.0) return@mapNotNull null
            Triple(nav.navDate, roundCents(profit), profit / capital * 100.0)
        }
    }

    val visibleProfitHistory = remember(profitHistory, rangeStartDate) {
        if (rangeStartDate == null) profitHistory else profitHistory.filter { it.first >= rangeStartDate }
    }

    var showInvest by remember { mutableStateOf(false) }
    var confirmingSubscription by remember { mutableStateOf<com.discount.coupon.data.FundLedgerTransaction?>(null) }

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
                            "累计投入 ¥${DateUtils.money(totalInvestedCost)}",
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
                                        estimatedProfitLoss >= 0 -> Color(0xFFE53935)
                                        else -> Color(0xFF16A765)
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
                                "${visibleNavHistory.size} 个交易日",
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                color = Color(0xFF236BC2),
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        chartRanges.forEach { range ->
                            val selected = selectedRange == range
                            Surface(
                                modifier = Modifier.clickable { selectedRange = range },
                                shape = RoundedCornerShape(50),
                                color = if (selected) Color(0xFF3985C8).copy(alpha = 0.14f) else Color(0xFFF1F5FB),
                                border = androidx.compose.foundation.BorderStroke(1.dp, if (selected) Color(0xFF3985C8).copy(alpha = 0.55f) else Color.Transparent),
                            ) {
                                Text(
                                    range,
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
                                    color = if (selected) Color(0xFF236BC2) else Color(0xFF60738D),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                )
                            }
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
                            color = if ((latestNav?.dailyGrowthRate ?: 0.0) >= 0) Color(0xFFE53935) else Color(0xFF16A765),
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
                    if (visibleNavHistory.size >= 2) {
                        Canvas(
                            Modifier.fillMaxWidth().height(158.dp)
                        ) {
                            val values = visibleNavHistory.map { it.unitNav }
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
                            Text(visibleNavHistory.first().navDate, color = Color(0xFF60738D), style = MaterialTheme.typography.labelSmall)
                            Text(latestNav?.navDate ?: "--", color = Color(0xFF60738D), style = MaterialTheme.typography.labelSmall)
                        }
                    } else {
                        Text("同步到历史净值后，将在这里显示走势。", color = Color(0xFF5D718B), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 24.dp))
                    }
                    Spacer(Modifier.height(12.dp))
                    HorizontalDivider(color = Color(0xFFC8D4E8).copy(alpha = 0.35f))
                    visibleNavHistory.takeLast(5).asReversed().forEach { row ->
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(row.navDate, Modifier.weight(1f), color = Color(0xFF526A86), style = MaterialTheme.typography.labelMedium)
                            Text(String.format("%.4f", row.unitNav), Modifier.weight(1f), color = Color(0xFF183653), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                            Text(
                                row.dailyGrowthRate?.let { String.format("%+.2f%%", it) } ?: "--",
                                color = if ((row.dailyGrowthRate ?: 0.0) >= 0) Color(0xFFE53935) else Color(0xFF16A765),
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                }
            }

            val pendingSubscriptions = ledgerForFund.filter {
                it.type == "SUBSCRIPTION" && (
                    (it.status == "PENDING" && !it.isEstimated) ||
                        (it.status == "REVIEW_REQUIRED" && it.isEstimated &&
                            it.source in setOf("historical-backtrace", "historical-reset", "legacy-migration", "legacy-projection", "legacy-backup"))
                    )
            }
            if (pendingSubscriptions.isNotEmpty()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    color = Color.White.copy(alpha = 0.86f),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFB7791F).copy(alpha = 0.28f)),
                ) {
                    Column(Modifier.then(rememberGlassLight(Color(0xFFB7791F))).padding(16.dp)) {
                        Text("申购净值计价", color = Color(0xFF183653), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("申购日净值公布后自动计算份额并纳入持仓；净值尚未公布的记录暂不计入收益。可选录入基金公司实际确认数据进行校正。", color = Color(0xFF71829A), style = MaterialTheme.typography.labelSmall)
                        pendingSubscriptions.forEach { row ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text("¥${DateUtils.money(row.amount)}", color = Color(0xFF236BC2), fontWeight = FontWeight.Bold)
                                    Text(
                                        (row.requestDate ?: "申请日期待核验") +
                                            if (row.source == "historical-backtrace") " · 历史投入等待净值" else " · 等待申购净值公布",
                                        color = Color(0xFF71829A),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                                TextButton(onClick = { confirmingSubscription = row }) { Text("手动校正份额") }
                            }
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
                        FundDetailMetric("累计投入成本", "¥${DateUtils.money(totalInvestedCost)}", Color(0xFF3985C8), Modifier.weight(1f))
                        FundDetailMetric("可估算市值", estimatedMarketValue?.let { "¥${DateUtils.money(it)}" } ?: "--", Color(0xFF7655C9), Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FundDetailMetric("有效份额", String.format("%.2f", totalShares), Color(0xFF16845F), Modifier.weight(1f))
                        FundDetailMetric("估算记录", "${currentLedgerSnapshot?.estimatedCount ?: ledgerForFund.count { it.isEstimated }} 笔", Color(0xFFB7791F), Modifier.weight(1f))
                    }
                    if (recordsWithoutShares > 0) {
                        Spacer(Modifier.height(12.dp))
                        Text(
                            "待净值公布的申购暂不计入持仓；净值公布后按对应净值自动计价。历史旧记录需先核对原始交易时间与金额。",
                            color = Color(0xFF9A6516),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FundDetailMetric("累计分红", "¥${DateUtils.money(cumulativeDividend)}", Color(0xFF16845F), Modifier.weight(1f))
                        FundDetailMetric("再投资新增份额", String.format(Locale.US, "%.2f", reinvestedShares), Color(0xFF7655C9), Modifier.weight(1f))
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
                    if (visibleProfitHistory.isNotEmpty()) {
                        val latestProfit = visibleProfitHistory.last().second
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "最新估算  ${if (latestProfit > 0) "+" else ""}¥${DateUtils.money(latestProfit)}",
                            color = if (latestProfit >= 0.0) Color(0xFFE53935) else Color(0xFF16A765),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        if (visibleProfitHistory.size >= 2) {
                            Canvas(Modifier.fillMaxWidth().height(140.dp)) {
                                val values = visibleProfitHistory.map { it.second }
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
                                val lineColor = if ((values.lastOrNull() ?: 0.0) >= 0.0) Color(0xFFE53935) else Color(0xFF16A765)
                                drawPath(path, lineColor.copy(alpha = 0.16f), style = Stroke(width = 11.dp.toPx(), cap = StrokeCap.Round))
                                drawPath(path, lineColor, style = Stroke(width = 2.8.dp.toPx(), cap = StrokeCap.Round))
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(visibleProfitHistory.first().first, color = Color(0xFF60738D), style = MaterialTheme.typography.labelSmall)
                                Text(visibleProfitHistory.last().first, color = Color(0xFF60738D), style = MaterialTheme.typography.labelSmall)
                            }
                        } else {
                            Text("当前区间只有一个有效净值日，以下显示当日估算结果。", color = Color(0xFF60738D), style = MaterialTheme.typography.labelSmall)
                        }
                        Spacer(Modifier.height(14.dp))
                        HorizontalDivider(color = Color(0xFFC8D4E8).copy(alpha = 0.35f))
                        Text("每日浮动盈亏明细", color = Color(0xFF183653), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
                        Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("净值日期", Modifier.weight(1.1f), color = Color(0xFF71829A), style = MaterialTheme.typography.labelSmall)
                            Text("浮动盈亏", Modifier.weight(1f), color = Color(0xFF71829A), style = MaterialTheme.typography.labelSmall)
                            Text("持仓收益率", Modifier.weight(0.8f), color = Color(0xFF71829A), style = MaterialTheme.typography.labelSmall, textAlign = androidx.compose.ui.text.style.TextAlign.End)
                        }
                        LazyColumn(
                            modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
                            userScrollEnabled = true,
                        ) {
                            items(visibleProfitHistory.asReversed(), key = { it.first }) { row ->
                                val pnlColor = if (row.second >= 0.0) Color(0xFFE53935) else Color(0xFF16A765)
                                Row(
                                    Modifier.fillMaxWidth().padding(vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(row.first, Modifier.weight(1.1f), color = Color(0xFF526A86), style = MaterialTheme.typography.labelSmall)
                                    Text(
                                        "${if (row.second > 0.0) "+" else ""}¥${DateUtils.money(row.second)}",
                                        Modifier.weight(1f),
                                        color = pnlColor,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        "${if (row.third > 0.0) "+" else ""}${String.format(Locale.CHINA, "%.2f", row.third)}%",
                                        Modifier.weight(0.8f),
                                        color = pnlColor,
                                        style = MaterialTheme.typography.labelSmall,
                                        textAlign = androidx.compose.ui.text.style.TextAlign.End,
                                    )
                                }
                                HorizontalDivider(color = Color(0xFFC8D4E8).copy(alpha = 0.20f))
                            }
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
                            val ledgerItem = ledgerForFund.firstOrNull { it.sourceKey == "investment:${item.id}" || it.sourceKey == "legacy-investment:${item.id}" }
                            val isPriced = ledgerItem != null && ledgerItem.status in setOf("PRICED", "CONFIRMED") && !ledgerItem.isEstimated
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
                                        (if (index == 0) "最近一笔" else "第 ${records.size - index} 笔") +
                                            when {
                                                item.isEstimated -> " · 历史估算/待核验"
                                                ledgerItem?.status == "PENDING" -> " · 等待净值公布"
                                                isPriced -> if (ledgerItem?.status == "PRICED") " · 已按公布净值计价" else " · 已校正确认"
                                                else -> " · 待人工核验"
                                            },
                                        color = Color(0xFF5D718B),
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text("+¥${DateUtils.money(item.amount)}", color = Color(0xFF16845F), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Text(
                                        when {
                                            isPriced -> ledgerItem?.sharesDelta?.let { "${String.format(Locale.CHINA, "%.2f", it)} 份" } ?: "份额待核验"
                                            item.isEstimated -> item.shares?.takeIf { it.isFinite() && it > 0.0 }?.let { "估算 ${String.format(Locale.CHINA, "%.2f", it)} 份" } ?: "估算份额 --"
                                            else -> "等待净值公布"
                                        },
                                        color = Color(0xFF60738D),
                                        style = MaterialTheme.typography.labelSmall,
                                    )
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

    confirmingSubscription?.let { item ->
        FundSubscriptionConfirmationDialog(
            item = item,
            onDismiss = { confirmingSubscription = null },
            onConfirm = { effectiveDate, confirmationDate, nav, shares ->
                vm.confirmFundSubscription(item.sourceKey, effectiveDate, confirmationDate, nav, shares)
                confirmingSubscription = null
            }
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


@Composable
private fun FundSubscriptionConfirmationDialog(
    item: com.discount.coupon.data.FundLedgerTransaction,
    onDismiss: () -> Unit,
    onConfirm: (String, String, Double, Double) -> Unit
) {
    var effectiveDate by remember(item.id) { mutableStateOf("") }
    var confirmationDate by remember(item.id) { mutableStateOf("") }
    var navText by remember(item.id) { mutableStateOf("") }
    var sharesText by remember(item.id) { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("手动校正申购份额") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("申购金额 ¥${DateUtils.money(item.amount)}。通常由系统根据对应交易日已公布净值自动计价；如需校正，可在此录入基金公司实际确认数据。", style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(
                    value = effectiveDate, onValueChange = { effectiveDate = it },
                    label = { Text("份额生效日期 yyyy-MM-dd") },
                    singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = confirmationDate, onValueChange = { confirmationDate = it },
                    label = { Text("确认日期 yyyy-MM-dd") },
                    singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = navText, onValueChange = { navText = it },
                    label = { Text("实际确认单位净值") },
                    singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = sharesText, onValueChange = { sharesText = it },
                    label = { Text("基金公司实际确认份额（可选校正）") },
                    singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val nav = navText.toDoubleOrNull()
                val shares = sharesText.toDoubleOrNull()
                if (nav != null && shares != null) {
                    onConfirm(effectiveDate.trim(), confirmationDate.trim(), nav, shares)
                }
            }) { Text("确认入账") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}
