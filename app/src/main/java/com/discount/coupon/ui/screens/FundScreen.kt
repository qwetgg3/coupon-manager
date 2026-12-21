
package com.discount.coupon.ui.screens

import com.discount.coupon.R

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import android.widget.LinearLayout
import android.widget.NumberPicker
import android.view.ViewGroup
import java.util.Calendar
import java.util.Locale
import androidx.compose.ui.res.painterResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.discount.coupon.data.expectedFundAmount
import com.discount.coupon.data.roundCents
import com.discount.coupon.ui.AppViewModel
import com.discount.coupon.ui.BuiltInFund
import com.discount.coupon.ui.builtInFunds
import com.discount.coupon.ui.components.GradientText
import com.discount.coupon.util.DateUtils

@Composable
fun FundScreen(
    vm: AppViewModel,
    onBack: () -> Unit,
    onOpenFund: (String) -> Unit
) {
    val total by vm.reinvestTotal.collectAsStateWithLifecycle()
    val actuals by vm.fundActuals.collectAsStateWithLifecycle()
    val investments by vm.fundInvestments.collectAsStateWithLifecycle()
    val navRows by vm.fundNavRows.collectAsStateWithLifecycle()
    val ledgerRows by vm.fundLedgerTransactions.collectAsStateWithLifecycle()
    val dividendRows by vm.fundDividends.collectAsStateWithLifecycle()

    // 基金专区只保留这两只基金
    val supportedFunds = builtInFunds.filter {
        it.code == "020602" || it.code == "008163"
    }

    var investingFund by remember { mutableStateOf<BuiltInFund?>(null) }
    var dividendFund by remember { mutableStateOf<BuiltInFund?>(null) }
    var showHistoricalFundPicker by remember { mutableStateOf(false) }
    var historicalFund by remember { mutableStateOf<BuiltInFund?>(null) }
    var showBacktrace by remember { mutableStateOf(false) }
    var editingBacktraceRecord by remember { mutableStateOf<com.discount.coupon.data.FundInvestment?>(null) }
    var deletingBacktraceRecord by remember { mutableStateOf<com.discount.coupon.data.FundInvestment?>(null) }

    Scaffold(
        containerColor = Color.Transparent,
        
    ) { innerPadding ->

        val actualTotal = actuals.sumOf { it.amount }
        val portfolioSnapshots = remember(ledgerRows, navRows, supportedFunds) {
            supportedFunds.mapNotNull { fund ->
                val latestNav = navRows.filter { it.code == fund.code }.maxByOrNull { it.navDate }
                    ?: return@mapNotNull null
                runCatching {
                    com.discount.coupon.data.FundLedgerV2Engine.snapshot(
                        code = fund.code,
                        asOfDate = latestNav.navDate,
                        transactions = ledgerRows.filter { it.code == fund.code },
                        unitNav = latestNav.unitNav
                    )
                }.getOrNull()
            }
        }
        // 未完成计价的申购已由统一账本排除；没有已计价投入时不显示虚假的 0%。
        val investedSnapshots = portfolioSnapshots.filter { it.grossSubscriptions > 0.0 }
        val portfolioProfitLoss = if (investedSnapshots.isNotEmpty()) {
            roundCents(investedSnapshots.sumOf { it.profitLoss ?: 0.0 })
        } else null
        val portfolioGrossSubscriptions = investedSnapshots.sumOf { it.grossSubscriptions }
        val portfolioReturnRate = if (
            portfolioProfitLoss != null && portfolioGrossSubscriptions > 0.0
        ) portfolioProfitLoss / portfolioGrossSubscriptions * 100.0 else null

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .liquidGlassBackdrop()
                .padding(innerPadding),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 10.dp,
                bottom = 44.dp
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {

            item {
                FundOverviewHero(
                    plannedAmount = total,
                    investedAmount = actualTotal,
                    profitLoss = portfolioProfitLoss,
                    returnRate = portfolioReturnRate,
                    recordCount = investments.size,
                    onBacktrace = { showBacktrace = true },
                )
            }

            item {
                Column(
                    modifier = Modifier.padding(top = 10.dp, start = 2.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = "我的基金",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = "基金净值 · 自动同步",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            items(supportedFunds) { fund ->
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    FundCard(
                        fund = fund,
                        expectedAmount = expectedFundAmount(total),
                        actualAmount = actuals
                            .firstOrNull { it.code == fund.code }
                            ?.amount ?: 0.0,
                        onClick = { onOpenFund(fund.code) },
                        onInvest = { investingFund = fund },
                    )
                    val eventCount = dividendRows.count { it.code == fund.code }
                    Surface(
                        modifier = Modifier.fillMaxWidth().clickable { dividendFund = fund },
                        shape = RoundedCornerShape(14.dp),
                        color = Color.White.copy(alpha = 0.66f),
                        border = BorderStroke(1.dp, Color(0xFF8BCDB5).copy(alpha = 0.55f)),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 15.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("分红事件", color = Color(0xFF176B55), fontWeight = FontWeight.Bold)
                            Spacer(Modifier.width(8.dp))
                            Text(eventCount.toString() + " 笔", color = Color(0xFF648477), style = MaterialTheme.typography.labelSmall)
                            Spacer(Modifier.weight(1f))
                            Text("查看独立分红记录  ›", color = Color(0xFF287D65), style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }

            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "净值行情",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            "天天基金历史净值 · 自动同步",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    TextButton(
                        onClick = { vm.refreshFundNav() }
                    ) {
                        Text("手动刷新")
                    }
                }
            }

            items(supportedFunds) { fund ->
                val rows = navRows
                    .filter { it.code == fund.code }
                    .sortedBy { it.navDate }

                FundNavCard(fund = fund, rows = rows)
            }

            item {
                Text(
                    text = "金额自动同步，无需手动填写；基金信息仅作个人记录，不构成任何投资建议。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp, start = 2.dp),
                )
            }


            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(17.dp),
                    color = Color.White.copy(alpha = 0.78f),
                    shadowElevation = 10.dp,
                    border = BorderStroke(1.dp, Color(0xFF3985C8).copy(alpha = 0.26f)),
                ) {
                    Row(
                        modifier = Modifier
                            .clickable { showHistoricalFundPicker = true }
                            .then(rememberGlassLight(Color(0xFF3985C8)))
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("＋", color = Color(0xFF236BC2), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text("补录历史投入", color = Color(0xFF183653), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text("按历史日期匹配已公布净值并自动计价", color = Color(0xFF5D718B), style = MaterialTheme.typography.labelSmall)
                        }
                        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = Color(0xFF236BC2))
                    }
                }
            }
        }
    }

    dividendFund?.let { fund ->
        val events = dividendRows.filter { it.code == fund.code }.sortedByDescending { it.recordDate }
        val transactions = ledgerRows.filter { it.code == fund.code }
        DividendEventsDialog(
            fund = fund,
            events = events,
            transactions = transactions,
            onDismiss = { dividendFund = null },
        )
    }

    investingFund?.let { fund ->
        val expected = expectedFundAmount(total)
        val actual = actuals.firstOrNull { it.code == fund.code }?.amount ?: 0.0
        val remaining = roundCents((expected - actual).coerceAtLeast(0.0))

        FundInvestmentDialog(
            title = fund.code,
            remaining = remaining,
            onDismiss = { investingFund = null },
            onConfirm = { value ->
                vm.addFundInvestment(fund.code, value)
                investingFund = null
            },
        )
    }

    if (showHistoricalFundPicker) {
        HistoricalFundPickerDialog(
            onDismiss = { showHistoricalFundPicker = false },
            onSelect = { fund ->
                historicalFund = fund
                showHistoricalFundPicker = false
            }
        )
    }

    historicalFund?.let { fund ->
        HistoricalFundInvestmentDialog(
            fund = fund,
            onDismiss = { historicalFund = null },
            onConfirm = { amount, dateTime ->
                vm.addHistoricalFundInvestment(
                    code = fund.code,
                    amount = amount,
                    tradeDateTime = dateTime
                )
                historicalFund = null
            }
        )
    }

    if (showBacktrace) {
        FundBacktraceDialog(
            records = investments.sortedWith(
                compareByDescending<com.discount.coupon.data.FundInvestment> { it.tradeDate ?: "" }
                    .thenByDescending { it.createdAt }
            ),
            onDismiss = { showBacktrace = false },
            onEdit = {
                showBacktrace = false
                editingBacktraceRecord = it
            },
            onDelete = {
                showBacktrace = false
                deletingBacktraceRecord = it
            },
        )
    }

    editingBacktraceRecord?.let { item ->
        val expected = expectedFundAmount(total)
        val otherAmount = investments.filter { it.code == item.code && it.id != item.id }.sumOf { it.amount }
        val allowance = roundCents((expected - otherAmount).coerceAtLeast(0.0))
        FundInvestmentDialog(
            title = item.code,
            remaining = allowance,
            initialAmount = DateUtils.money(item.amount),
            isEdit = true,
            onDismiss = { editingBacktraceRecord = null },
            onConfirm = { amount ->
                vm.updateFundInvestment(item, amount)
                editingBacktraceRecord = null
            },
        )
    }

    deletingBacktraceRecord?.let { item ->
        AlertDialog(
            onDismissRequest = { deletingBacktraceRecord = null },
            title = { Text("删除投资记录") },
            text = { Text("确定删除这笔 ¥${DateUtils.money(item.amount)} 的投资记录吗？删除后基金实际投入金额和份额估算会自动重算。") },
            confirmButton = {
                TextButton(onClick = {
                    vm.deleteFundInvestment(item)
                    deletingBacktraceRecord = null
                }) { Text("删除", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { deletingBacktraceRecord = null }) { Text("取消") }
            },
        )
    }
}



@Composable
private fun DividendEventsDialog(
    fund: BuiltInFund,
    events: List<com.discount.coupon.data.FundDividend>,
    transactions: List<com.discount.coupon.data.FundLedgerTransaction>,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("分红事件", fontWeight = FontWeight.Bold)
                Text(fund.name + " · " + fund.code + " · " + events.size + " 笔独立事件",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        text = {
            if (events.isEmpty()) {
                Text("暂未登记分红事件。分红公告登记后，会在这里独立展示，不混入申购记录。")
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 540.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(events, key = { it.id }) { event ->
                        val eligibleCost = transactions.asSequence()
                            .filter { row ->
                                row.type == "SUBSCRIPTION" &&
                                    row.status in setOf("PRICED", "CONFIRMED") &&
                                    !row.isEstimated &&
                                    (row.confirmationDate ?: "9999-12-31") <= event.recordDate &&
                                    com.discount.coupon.data.FundLedgerV2Engine.validate(row) == null
                            }
                            .sumOf { -it.cashFlow }
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(15.dp),
                            color = Color(0xFFF1F8F5),
                            border = BorderStroke(1.dp, Color(0xFFB8DCCE)),
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("分红 · " + event.recordDate, fontWeight = FontWeight.Bold,
                                        color = Color(0xFF185B49), modifier = Modifier.weight(1f))
                                    Text(
                                        when (event.status) {
                                            "CONFIRMED" -> "已确认"
                                            "REVIEW_REQUIRED" -> "待核验"
                                            else -> "待再投资确认"
                                        },
                                        color = if (event.status == "REVIEW_REQUIRED") Color(0xFFB26A16) else Color(0xFF287D65),
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                }
                                Text("权益登记日：" + event.recordDate, style = MaterialTheme.typography.bodySmall)
                                Text("除息日：" + event.exDate, style = MaterialTheme.typography.bodySmall)
                                Text("红利再投资份额确认日：" + (event.reinvestDate ?: "待确认"), style = MaterialTheme.typography.bodySmall)
                                Text("登记日已确认投资成本：¥" + DateUtils.money(eligibleCost),
                                    color = Color(0xFF315D50), fontWeight = FontWeight.SemiBold)
                                Text("登记日享有份额：" + (event.eligibleShares?.let { String.format(Locale.CHINA, "%.2f", it) } ?: "--") + " 份",
                                    style = MaterialTheme.typography.bodySmall)
                                Text("每份分红：¥" + String.format(Locale.CHINA, "%.4f", event.amountPerShare),
                                    style = MaterialTheme.typography.bodySmall)
                                Text("本次分红金额：" + (event.dividendAmount?.let { "¥" + DateUtils.money(it) } ?: "待核算"),
                                    color = Color(0xFF176B55), fontWeight = FontWeight.Bold)
                                if (event.reinvestNav != null || event.reinvestShares != null) {
                                    Text("再投资确认净值：" + (event.reinvestNav?.let { String.format(Locale.CHINA, "%.4f", it) } ?: "--") +
                                        " · 新增份额：" + (event.reinvestShares?.let { String.format(Locale.CHINA, "%.2f", it) } ?: "--"),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFF647D73))
                                }
                                Text("来源：" + event.source, style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF82958D))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("完成") } },
    )
}

@Composable
private fun FundBacktraceDialog(
    records: List<com.discount.coupon.data.FundInvestment>,
    onDismiss: () -> Unit,
    onEdit: (com.discount.coupon.data.FundInvestment) -> Unit,
    onDelete: (com.discount.coupon.data.FundInvestment) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("投资记录回溯", fontWeight = FontWeight.Bold)
                Text("共 ${records.size} 笔 · 可修改金额或删除记录", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        text = {
            if (records.isEmpty()) {
                Text("暂时没有投资记录。")
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 520.dp),
                    verticalArrangement = Arrangement.spacedBy(9.dp),
                ) {
                    items(records, key = { it.id }) { item ->
                        val fundName = builtInFunds.firstOrNull { it.code == item.code }?.name ?: item.code
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFFF1F6FF),
                            border = BorderStroke(1.dp, Color(0xFFBBD9F2).copy(alpha = 0.7f)),
                        ) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(fundName, color = Color(0xFF183653), fontWeight = FontWeight.SemiBold)
                                        Text(item.tradeDate?.takeIf { it.isNotBlank() } ?: DateUtils.formatDateTime(item.createdAt), color = Color(0xFF60738D), style = MaterialTheme.typography.labelSmall)
                                    }
                                    Text(if (item.isEstimated) "历史估算" else "投资记录", color = Color(0xFF236BC2), style = MaterialTheme.typography.labelSmall)
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("¥${DateUtils.money(item.amount)}", color = Color(0xFF236BC2), fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                    Text(item.shares?.takeIf { it.isFinite() && it > 0.0 }?.let { "买入份额 ${String.format(Locale.CHINA, "%.2f", it)} 份" } ?: "买入份额 --", color = Color(0xFF526A86), style = MaterialTheme.typography.labelMedium)
                                }
                                if (item.unitNav != null && item.unitNav > 0.0) {
                                    Text("估算买入净值 ${String.format(Locale.CHINA, "%.4f", item.unitNav)}", color = Color(0xFF71829A), style = MaterialTheme.typography.labelSmall)
                                }
                                Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                                    TextButton(onClick = { onEdit(item) }) { Text("修改") }
                                    TextButton(onClick = { onDelete(item) }) { Text("删除", color = MaterialTheme.colorScheme.error) }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("完成") } },
    )
}


@Composable
private fun FundOverviewHero(
    plannedAmount: Double,
    investedAmount: Double,
    profitLoss: Double?,
    returnRate: Double?,
    recordCount: Int,
    onBacktrace: () -> Unit,
) {
    val profitColor = when {
        profitLoss == null -> Color(0xFF526A86)
        profitLoss >= 0.0 -> Color(0xFFE53935)
        else -> Color(0xFF16A765)
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = Color.White.copy(alpha = 0.78f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.96f)),
        shadowElevation = 18.dp,
    ) {
        Column(
            modifier = Modifier
                .background(
                    Brush.linearGradient(
                        listOf(
                            Color(0xFFD9ECFF),
                            Color(0xFFF0E9FF),
                            Color(0xFFEAF4FF)
                        )
                    )
                )
                .then(rememberGlassLight(Color(0xFF3985C8)))
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "INVESTMENT CENTER",
                        color = Color(0xFF236BC2),
                        style = MaterialTheme.typography.labelSmall,
                        letterSpacing = 1.8.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(5.dp))
                    GradientText(
                        text = "基金资产总览",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                        maxLines = 1,
                    )
                }
                TextButton(
                    onClick = onBacktrace,
                    contentPadding = PaddingValues(horizontal = 11.dp, vertical = 5.dp),
                ) {
                    Column(horizontalAlignment = Alignment.End) {
                        Text("回溯", color = Color(0xFF236BC2), fontWeight = FontWeight.Bold)
                        Text("$recordCount 笔记录", color = Color(0xFF60738D), style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FundMetricTile(
                    title = "计划投资 · 总额",
                    amount = plannedAmount,
                    accent = Color(0xFF236BC2),
                    modifier = Modifier.weight(1f)
                )
                FundMetricTile(
                    title = "已投入金额",
                    amount = investedAmount,
                    accent = Color(0xFF7655C9),
                    modifier = Modifier.weight(1f)
                )
            }
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(17.dp),
                color = Color.White.copy(alpha = 0.72f),
                border = BorderStroke(1.dp, Color(0xFFBBD9F2).copy(alpha = 0.72f)),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("浮动盈亏", color = Color(0xFF526A86), style = MaterialTheme.typography.labelSmall)
                        Text(
                            profitLoss?.let {
                                "${if (it > 0.0) "+" else ""}¥${DateUtils.money(it)}"
                            } ?: "--",
                            color = profitColor,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("收益率", color = Color(0xFF526A86), style = MaterialTheme.typography.labelSmall)
                        Text(
                            returnRate?.let {
                                "${if (it > 0.0) "+" else ""}${String.format(java.util.Locale.CHINA, "%.2f", it)}%"
                            } ?: "--",
                            color = profitColor,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FundMetricTile(
    title: String,
    amount: Double,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(17.dp),
        color = Color.White.copy(alpha = 0.78f),
        border = BorderStroke(1.dp, Color(0xFFBBD9F2).copy(alpha = 0.72f)),
        shadowElevation = 8.dp
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 12.dp)) {
            Text(title, color = Color(0xFF526A86), style = MaterialTheme.typography.labelSmall)
            Spacer(Modifier.height(5.dp))
            Text(
                "¥${DateUtils.money(amount)}",
                color = accent,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun HistoricalFundPickerDialog(
    onDismiss: () -> Unit,
    onSelect: (BuiltInFund) -> Unit
) {
    val supportedFunds = builtInFunds.filter {
        it.code == "020602" || it.code == "008163"
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("选择要补录的基金")
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                supportedFunds.forEach { fund ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(fund) },
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp)
                        ) {
                            Text(
                                fund.code,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                fund.name,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        }
    )
}


/**
 * Three native NumberPicker wheels, matching the vertical wheel interaction
 * used by the Android clock app. Month/day bounds are recalculated as the
 * selected year and month change, and future dates are disabled.
 */
@Composable
private fun AlarmStyleDateWheel(
    year: Int,
    month: Int,
    day: Int,
    onDateChanged: (Int, Int, Int) -> Unit,
) {
    val today = remember { Calendar.getInstance() }
    AndroidView(
        modifier = Modifier
            .fillMaxWidth()
            .height(164.dp),
        factory = { context ->
            val container = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER
            }
            fun wheel(): NumberPicker = NumberPicker(context).apply {
                wrapSelectorWheel = false
                descendantFocusability = NumberPicker.FOCUS_BLOCK_DESCENDANTS
                setOnLongPressUpdateInterval(80L)
            }
            val yearWheel = wheel()
            val monthWheel = wheel()
            val dayWheel = wheel()

            yearWheel.minValue = 2000
            yearWheel.maxValue = today.get(Calendar.YEAR)
            yearWheel.value = year
            yearWheel.setFormatter { value -> "${value}年" }

            monthWheel.minValue = 1
            monthWheel.maxValue = if (year == today.get(Calendar.YEAR)) {
                today.get(Calendar.MONTH) + 1
            } else 12
            monthWheel.value = month.coerceIn(1, monthWheel.maxValue)
            monthWheel.setFormatter { value -> "${value.toString().padStart(2, '0')}月" }

            fun maxDay(y: Int, m: Int): Int {
                val calendar = Calendar.getInstance().apply {
                    set(Calendar.YEAR, y)
                    set(Calendar.MONTH, m - 1)
                    set(Calendar.DAY_OF_MONTH, 1)
                }
                val monthMax = calendar.getActualMaximum(Calendar.DAY_OF_MONTH)
                return if (y == today.get(Calendar.YEAR) && m == today.get(Calendar.MONTH) + 1) {
                    minOf(monthMax, today.get(Calendar.DAY_OF_MONTH))
                } else monthMax
            }
            dayWheel.minValue = 1
            dayWheel.maxValue = maxDay(year, month)
            dayWheel.value = day.coerceIn(1, dayWheel.maxValue)
            dayWheel.setFormatter { value -> "${value.toString().padStart(2, '0')}日" }

            yearWheel.setOnValueChangedListener { _, _, newYear ->
                val maxMonth = if (newYear == today.get(Calendar.YEAR)) today.get(Calendar.MONTH) + 1 else 12
                monthWheel.maxValue = maxMonth
                if (monthWheel.value > maxMonth) monthWheel.value = maxMonth
                dayWheel.maxValue = maxDay(newYear, monthWheel.value)
                if (dayWheel.value > dayWheel.maxValue) dayWheel.value = dayWheel.maxValue
                onDateChanged(newYear, monthWheel.value, dayWheel.value)
            }
            monthWheel.setOnValueChangedListener { _, _, newMonth ->
                dayWheel.maxValue = maxDay(yearWheel.value, newMonth)
                if (dayWheel.value > dayWheel.maxValue) dayWheel.value = dayWheel.maxValue
                onDateChanged(yearWheel.value, newMonth, dayWheel.value)
            }
            dayWheel.setOnValueChangedListener { _, _, newDay ->
                onDateChanged(yearWheel.value, monthWheel.value, newDay)
            }

            listOf(yearWheel, monthWheel, dayWheel).forEach { picker ->
                container.addView(
                    picker,
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
                )
            }
            container
        },
        update = { row ->
            val yearWheel = row.getChildAt(0) as NumberPicker
            val monthWheel = row.getChildAt(1) as NumberPicker
            val dayWheel = row.getChildAt(2) as NumberPicker
            val maxMonth = if (year == today.get(Calendar.YEAR)) today.get(Calendar.MONTH) + 1 else 12
            yearWheel.maxValue = today.get(Calendar.YEAR)
            if (yearWheel.value != year) yearWheel.value = year
            monthWheel.maxValue = maxMonth
            if (monthWheel.value != month.coerceIn(1, maxMonth)) monthWheel.value = month.coerceIn(1, maxMonth)
            val calendar = Calendar.getInstance().apply {
                set(Calendar.YEAR, year)
                set(Calendar.MONTH, month - 1)
                set(Calendar.DAY_OF_MONTH, 1)
            }
            val monthMax = calendar.getActualMaximum(Calendar.DAY_OF_MONTH)
            val maxDay = if (year == today.get(Calendar.YEAR) && month == today.get(Calendar.MONTH) + 1) {
                minOf(monthMax, today.get(Calendar.DAY_OF_MONTH))
            } else monthMax
            dayWheel.maxValue = maxDay
            if (dayWheel.value != day.coerceIn(1, maxDay)) dayWheel.value = day.coerceIn(1, maxDay)
        }
    )
}

@Composable
private fun HistoricalFundInvestmentDialog(
    fund: BuiltInFund,
    onDismiss: () -> Unit,
    onConfirm: (Double, String) -> Unit
) {
    var amountInput by remember { mutableStateOf("") }
    var selectedYear by remember { mutableStateOf(Calendar.getInstance().get(Calendar.YEAR)) }
    var selectedMonth by remember { mutableStateOf(Calendar.getInstance().get(Calendar.MONTH) + 1) }
    var selectedDay by remember { mutableStateOf(Calendar.getInstance().get(Calendar.DAY_OF_MONTH)) }
    var beforeCutoff by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("补录历史投入")
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "${fund.code} · ${fund.name}",
                    fontWeight = FontWeight.SemiBold
                )

                Text(
                    "输入过去实际投入的金额，并滚动选择投入日期及 15:00 时间节点；系统匹配对应已公布净值后自动计算份额。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = amountInput,
                    onValueChange = {
                        amountInput = it
                        error = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("历史投入金额") },
                    prefix = { Text("¥") },
                    placeholder = { Text("例如：1000.00") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal
                    )
                )

                Text(
                    "投入日期 · 上下滚动选择",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )

                AlarmStyleDateWheel(
                    year = selectedYear,
                    month = selectedMonth,
                    day = selectedDay,
                    onDateChanged = { year, month, day ->
                        selectedYear = year
                        selectedMonth = month
                        selectedDay = day
                        error = null
                    },
                )

                Text(
                    "时间节点",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { beforeCutoff = true },
                        shape = RoundedCornerShape(12.dp),
                        color = if (beforeCutoff) Color(0xFFE3F0FF) else MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(
                            1.dp,
                            if (beforeCutoff) Color(0xFF3985C8) else Color.Transparent
                        )
                    ) {
                        Text(
                            "T 日 15:00 前",
                            modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp),
                            color = if (beforeCutoff) Color(0xFF236BC2) else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = if (beforeCutoff) FontWeight.Bold else FontWeight.Medium,
                            style = MaterialTheme.typography.labelLarge,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }

                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { beforeCutoff = false },
                        shape = RoundedCornerShape(12.dp),
                        color = if (!beforeCutoff) Color(0xFFE3F0FF) else MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(
                            1.dp,
                            if (!beforeCutoff) Color(0xFF3985C8) else Color.Transparent
                        )
                    ) {
                        Text(
                            "T 日 15:00 后",
                            modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp),
                            color = if (!beforeCutoff) Color(0xFF236BC2) else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = if (!beforeCutoff) FontWeight.Bold else FontWeight.Medium,
                            style = MaterialTheme.typography.labelLarge,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                }

                Text(
                    if (beforeCutoff) "按 T 日 15:00 前提交处理。" else "按 T 日 15:00 后提交处理，净值日期顺延至下一交易日。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )

                Text(
                    "历史补录按所选交易时间匹配已公布净值；若对应净值尚未公布，系统会继续等待，不会虚构份额。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                error?.let {
                    Text(
                        text = it,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val amount = amountInput.trim().toDoubleOrNull()
                    val dateTime = String.format(
                        Locale.US,
                        "%04d-%02d-%02d %s",
                        selectedYear,
                        selectedMonth,
                        selectedDay,
                        if (beforeCutoff) "14:59" else "15:00"
                    )

                    when {
                        amount == null ||
                            amount <= 0 ||
                            amount.isNaN() ||
                            amount.isInfinite() -> {
                            error = "请输入有效的投入金额"
                        }

                        amount > 100_000_000.0 -> {
                            error = "单笔金额不能超过 1 亿"
                        }

                        roundCents(amount) <= 0.0 -> {
                            error = "金额至少为 ¥0.01"
                        }

                        else -> {
                            onConfirm(roundCents(amount), dateTime)
                        }
                    }
                }
            ) {
                Text("确认补录")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        }
    )
}

@Composable
private fun FundNavCard(
    fund: BuiltInFund,
    rows: List<com.discount.coupon.data.FundNav>
) {
    val latest = rows.lastOrNull()
    val change = latest?.dailyGrowthRate

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(10.dp, RoundedCornerShape(22.dp)),
        shape = RoundedCornerShape(22.dp),
        color = Color.White.copy(alpha = 0.80f),
        border = BorderStroke(
            1.dp,
            Color.White.copy(alpha = 0.96f)
        ),
    ) {
        Column(
            Modifier
                .background(
                    Brush.linearGradient(
                        listOf(Color(0xFFDDF0FF), Color(0xFFEAF4FF), Color(0xFFE9E8FF))
                    ),
                    RoundedCornerShape(22.dp)
                )
                .then(rememberGlassLight(Color(0xFF3985C8)))
                .padding(15.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        fund.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        "${fund.code} · ${fund.tag}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        latest?.unitNav?.let {
                            String.format("%.4f", it)
                        } ?: "暂无数据",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )

                    val changeColor = if ((change ?: 0.0) >= 0) {
                        Color(0xFF128565)
                    } else {
                        Color(0xFFD44F5C)
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = changeColor.copy(alpha = 0.10f),
                        border = BorderStroke(1.dp, changeColor.copy(alpha = 0.16f)),
                    ) {
                        Text(
                            change?.let { String.format("%+.2f%%", it) } ?: "等待同步",
                            color = changeColor,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                        )
                    }
                }
            }

            if (rows.size >= 2) {
                Spacer(Modifier.height(8.dp))

                Canvas(
                    Modifier
                        .fillMaxWidth()
                        .height(62.dp)
                ) {
                    val values = rows.takeLast(30).map { it.unitNav }
                    val min = values.minOrNull() ?: 0.0
                    val max = values.maxOrNull() ?: 1.0
                    val range = (max - min).takeIf { it > 0 } ?: 1.0
                    val path = Path()

                    values.forEachIndexed { index, value ->
                        val x = if (values.size <= 1) {
                            0f
                        } else {
                            size.width * index / (values.size - 1)
                        }

                        val y = size.height -
                            ((value - min) / range).toFloat() *
                            (size.height - 8f) - 4f

                        if (index == 0) {
                            path.moveTo(x, y)
                        } else {
                            path.lineTo(x, y)
                        }
                    }

                    val areaPath = Path().apply {
                        addPath(path)
                        lineTo(size.width, size.height)
                        lineTo(0f, size.height)
                        close()
                    }
                    drawPath(
                        path = areaPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color(0xFF3985C8).copy(alpha = 0.24f),
                                Color(0xFF3985C8).copy(alpha = 0.015f),
                            ),
                        ),
                    )
                    drawLine(
                        color = Color(0xFF6E91B8).copy(alpha = 0.12f),
                        start = Offset(0f, size.height - 1.dp.toPx()),
                        end = Offset(size.width, size.height - 1.dp.toPx()),
                        strokeWidth = 1.dp.toPx(),
                    )
                    drawPath(
                        path,
                        color = Color(0xFF3985C8).copy(alpha = 0.18f),
                        style = Stroke(width = 11.dp.toPx(), cap = StrokeCap.Round)
                    )
                    drawPath(
                        path,
                        color = Color(0xFF3985C8),
                        style = Stroke(
                            width = 2.8.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    )
                }
            } else {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp, bottom = 8.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = Color.White.copy(alpha = 0.56f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.82f)),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 11.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(
                            if (rows.isEmpty()) "等待净值数据同步" else "净值数据持续积累中",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color(0xFF365F91),
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            if (rows.isEmpty()) "点击上方「手动刷新」获取最新净值" else "已有 ${rows.size} 条记录，再积累一条即可显示走势",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF71849B),
                        )
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "净值日期：${latest?.navDate ?: "尚未获取"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )

                Text(
                    "${rows.size} 条历史记录",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}


@Composable
private fun FundCard(
    fund: BuiltInFund,
    expectedAmount: Double,
    actualAmount: Double,
    onClick: () -> Unit,
    onInvest: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .glassPressFeedback(onClick),
        shape = RoundedCornerShape(22.dp),
        color = Color.White.copy(alpha = 0.70f),
        border = BorderStroke(
            1.dp,
            Color.White.copy(alpha = 0.96f)
        ),
        shadowElevation = 12.dp,
    ) {
        Column(
            modifier = Modifier
                .background(
                    Brush.linearGradient(
                        listOf(Color(0xFFDCEFFF).copy(alpha = 0.82f), Color(0xFFE8E5FF).copy(alpha = 0.82f), Color(0xFFE9F8F2).copy(alpha = 0.82f))
                    ),
                    RoundedCornerShape(22.dp)
                )
                .then(rememberGlassLight(Color(0xFF3985C8)))
                .padding(horizontal = 16.dp, vertical = 15.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = RoundedCornerShape(13.dp),
                    color = Color.White.copy(alpha = 0.92f),
                    border = BorderStroke(1.dp, Color(0xFFD7E4F3)),
                    shadowElevation = 4.dp,
                ) {
                    Icon(
                        painter = painterResource(
                            id = if (fund.code == "020602") {
                                R.drawable.fund_company_efunds
                            } else {
                                R.drawable.fund_company_southern
                            }
                        ),
                        contentDescription = if (fund.code == "020602") "易方达基金" else "南方基金",
                        tint = Color.Unspecified,
                        modifier = Modifier
                            .padding(7.dp)
                            .size(30.dp),
                    )
                }

                Spacer(Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = fund.code,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                        )

                        Spacer(Modifier.width(8.dp))

                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            shape = RoundedCornerShape(6.dp),
                        ) {
                            Text(
                                text = fund.tag,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(
                                    horizontal = 6.dp,
                                    vertical = 2.dp
                                ),
                            )
                        }
                    }

                    Spacer(Modifier.height(4.dp))

                    Text(
                        text = fund.name,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Spacer(Modifier.width(4.dp))

                Icon(
                    Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(Modifier.height(12.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "应投",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    Spacer(Modifier.height(2.dp))

                    Text(
                        "¥${DateUtils.money(expectedAmount)}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (expectedAmount > 0) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "实投",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    Spacer(Modifier.height(2.dp))

                    Text(
                        "¥${DateUtils.money(actualAmount)}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (actualAmount > 0) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }

                Button(
                    onClick = onInvest,
                    enabled = expectedAmount - actualAmount > 0.000001,
                    contentPadding = PaddingValues(
                        horizontal = 14.dp,
                        vertical = 8.dp
                    ),
                ) {
                    Text("投资")
                }
            }

            val remaining = roundCents(
                (expectedAmount - actualAmount).coerceAtLeast(0.0)
            )

            val progress = if (expectedAmount <= 0.0) {
                0f
            } else {
                (actualAmount / expectedAmount)
                    .toFloat()
                    .coerceIn(0f, 1f)
            }

            Spacer(Modifier.height(12.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "差额",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Spacer(Modifier.weight(1f))

                Text(
                    "¥${DateUtils.money(remaining)}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (remaining > 0) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }

            Spacer(Modifier.height(4.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .background(Color(0xFFDCE7F4), RoundedCornerShape(50)),
            ) {
                if (progress > 0f) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progress)
                            .height(8.dp)
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                        Color(0xFF39B8AE),
                                        Color(0xFF557FE8),
                                        Color(0xFF8B69D9),
                                    )
                                ),
                                RoundedCornerShape(50),
                            ),
                    )
                }
            }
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
    var input by remember(initialAmount) { mutableStateOf(initialAmount) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isEdit) "编辑投资 · $title" else "投资 · $title") },
        confirmButton = {
            TextButton(
                onClick = {
                    val value = input.trim().toDoubleOrNull()
                    val rounded = value?.let { roundCents(it) }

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
                            error = "不能超投，最多可投 ¥${DateUtils.money(remaining)}"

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
                    text = if (isEdit) "修改金额后会清除旧计价结果，并按原交易时间重新匹配已公布净值计算份额。" else "输入本次投入金额，确认后会累加到该基金的实际投资额，并保留这次记录。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Spacer(Modifier.height(8.dp))

                Text(
                    text = if (remaining <= 0.0) {
                        "当前没有可投额度"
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
                    label = { Text(if (isEdit) "修改后的投资金额" else "本次投资金额") },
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
