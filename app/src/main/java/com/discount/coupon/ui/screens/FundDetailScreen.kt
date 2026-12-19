package com.discount.coupon.ui.screens

import androidx.compose.foundation.Canvas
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

    Column(Modifier.fillMaxSize()) {
        ScreenTopBar(title = "基金详情", onBack = onBack)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
                shadowElevation = 1.dp,
            ) {
                Column(Modifier.padding(18.dp)) {
                    Text(
                        text = fund.code,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = fund.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = fund.tag,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // 最新净值及历史走势
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
            ) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                "最新单位净值",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                latestNav?.let {
                                    String.format("%.4f", it.unitNav)
                                } ?: "等待首次同步",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                "日涨跌幅",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                latestNav?.dailyGrowthRate?.let {
                                    String.format("%+.2f%%", it)
                                } ?: "--",
                                color = if (
                                    (latestNav?.dailyGrowthRate ?: 0.0) >= 0
                                ) {
                                    Color(0xFF159B79)
                                } else {
                                    Color(0xFFE06B67)
                                },
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "净值日期 ${latestNav?.navDate ?: "--"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (navHistory.size >= 2) {
                        Spacer(Modifier.height(12.dp))
                        Canvas(
                            Modifier
                                .fillMaxWidth()
                                .height(130.dp)
                        ) {
                            val values = navHistory
                                .takeLast(60)
                                .map { it.unitNav }

                            val min = values.minOrNull() ?: 0.0
                            val max = values.maxOrNull() ?: 1.0
                            val range = (max - min)
                                .takeIf { it > 0 } ?: 1.0

                            val path = Path()

                            values.forEachIndexed { index, value ->
                                val x = size.width * index /
                                    (values.size - 1)

                                val y = size.height -
                                    ((value - min) / range).toFloat() *
                                    (size.height - 10f) - 5f

                                if (index == 0) {
                                    path.moveTo(x, y)
                                } else {
                                    path.lineTo(x, y)
                                }
                            }

                            drawPath(
                                path,
                                Color(0xFF13A783),
                                style = Stroke(
                                    width = 3.dp.toPx(),
                                    cap = StrokeCap.Round
                                )
                            )
                        }
                    } else {
                        Text(
                            "同步到历史净值后，将在这里显示走势。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 16.dp)
                        )
                    }

                    Text(
                        "数据来源：天天基金历史净值 · ${navHistory.size} 条记录",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    navHistory.takeLast(5).asReversed().forEach { row ->
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .5f)
                        )
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                row.navDate,
                                Modifier.weight(1f),
                                style = MaterialTheme.typography.labelMedium
                            )
                            Text(
                                String.format("%.4f", row.unitNav),
                                Modifier.weight(1f),
                                style = MaterialTheme.typography.labelMedium
                            )
                            Text(
                                row.dailyGrowthRate?.let {
                                    String.format("%+.2f%%", it)
                                } ?: "--",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (
                                    (row.dailyGrowthRate ?: 0.0) >= 0
                                ) {
                                    Color(0xFF159B79)
                                } else {
                                    Color(0xFFE06B67)
                                }
                            )
                        }
                    }
                }
            }

            // 累计投入、持仓市值、浮动盈亏和收益率
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
                shadowElevation = 1.dp,
            ) {
                Column(Modifier.padding(18.dp)) {
                    Text(
                        "持仓盈亏",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )

                    Spacer(Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                "累计投入成本",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                "¥${DateUtils.money(totalInvestedCost)}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                        }

                        Column(Modifier.weight(1f)) {
                            Text(
                                "可估算持仓市值",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                estimatedMarketValue?.let {
                                    "¥${DateUtils.money(it)}"
                                } ?: "--",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                    )
                    Spacer(Modifier.height(12.dp))

                    Text(
                        "浮动盈亏（已知份额部分）",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    Text(
                        estimatedProfitLoss?.let {
                            "${if (it > 0) "+" else ""}¥${DateUtils.money(it)}"
                        } ?: "--",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = when {
                            estimatedProfitLoss == null ->
                                MaterialTheme.colorScheme.onSurfaceVariant
                            estimatedProfitLoss >= 0.0 ->
                                Color(0xFF159B79)
                            else ->
                                Color(0xFFE06B67)
                        },
                    )

                    Text(
                        estimatedReturnRate?.let {
                            "收益率 ${if (it > 0) "+" else ""}${String.format("%.2f", it)}%"
                        } ?: "收益率 --",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    if (recordsWithoutShares > 0) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "有 $recordsWithoutShares 笔旧投资记录缺少有效净值或份额。这些记录已计入累计投入成本，但暂不计入市值和盈亏；当前盈亏属于部分估算。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.tertiary,
                        )
                    }

                    if (latestNav == null) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "等待最新净值同步，暂时无法计算持仓市值。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "按净值日期 ${latestNav.navDate} 估算。公布净值已反映日常管理费，不重复扣除管理费。",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // 新增：历史持仓盈亏曲线
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        "历史持仓盈亏",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )

                    Spacer(Modifier.height(4.dp))

                    Text(
                        "按历史净值回算已知份额部分，不代表实际每日结算收益。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    if (profitHistory.size >= 2) {
                        val latestProfit = profitHistory.last().second

                        Spacer(Modifier.height(10.dp))

                        Text(
                            "最新历史估算 ${if (latestProfit > 0) "+" else ""}¥${DateUtils.money(latestProfit)}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (latestProfit >= 0.0) {
                                Color(0xFF159B79)
                            } else {
                                Color(0xFFE06B67)
                            },
                        )

                        Spacer(Modifier.height(8.dp))

                        Canvas(
                            Modifier
                                .fillMaxWidth()
                                .height(150.dp)
                        ) {
                            val values = profitHistory
                                .takeLast(90)
                                .map { it.second }

                            val minValue = minOf(
                                values.minOrNull() ?: 0.0,
                                0.0
                            )

                            val maxValue = maxOf(
                                values.maxOrNull() ?: 0.0,
                                0.0
                            )

                            val range = (maxValue - minValue)
                                .takeIf { it > 0.0 } ?: 1.0

                            val top = 8.dp.toPx()
                            val bottom = size.height - 8.dp.toPx()

                            val zeroY = bottom -
                                ((0.0 - minValue) / range).toFloat() *
                                (bottom - top)

                            // 盈亏零线
                            drawLine(
                                color = Color.Gray.copy(alpha = 0.45f),
                                start = androidx.compose.ui.geometry.Offset(
                                    0f,
                                    zeroY
                                ),
                                end = androidx.compose.ui.geometry.Offset(
                                    size.width,
                                    zeroY
                                ),
                                strokeWidth = 1.dp.toPx(),
                            )

                            val path = Path()

                            values.forEachIndexed { index, value ->
                                val x = if (values.size <= 1) {
                                    0f
                                } else {
                                    size.width * index / (values.size - 1)
                                }

                                val y = bottom -
                                    ((value - minValue) / range).toFloat() *
                                    (bottom - top)

                                if (index == 0) {
                                    path.moveTo(x, y)
                                } else {
                                    path.lineTo(x, y)
                                }
                            }

                            drawPath(
                                path,
                                color = if (
                                    (values.lastOrNull() ?: 0.0) >= 0.0
                                ) {
                                    Color(0xFF159B79)
                                } else {
                                    Color(0xFFE06B67)
                                },
                                style = Stroke(
                                    width = 3.dp.toPx(),
                                    cap = StrokeCap.Round,
                                ),
                            )
                        }

                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                profitHistory.takeLast(90).first().first,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )

                            Text(
                                profitHistory.last().first,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    } else {
                        Text(
                            "积累至少两个有效净值日和对应的份额记录后，将显示历史盈亏曲线。",
                            modifier = Modifier.padding(vertical = 18.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Card(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                    ),
                ) {
                    Column(Modifier.padding(14.dp)) {
                        Text(
                            text = "应投资金额",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f),
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "¥${DateUtils.money(expected)}",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "随累计已省自动变化",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f),
                        )
                    }
                }

                Card(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                ) {
                    Column(Modifier.padding(14.dp)) {
                        Text(
                            text = "实际投资金额",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "¥${DateUtils.money(actual)}",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = if (actual > 0) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1,
                        )
                        Spacer(Modifier.height(8.dp))
                        Button(
                            onClick = { showInvest = true },
                            enabled = remaining > 0.000001,
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        ) {
                            Text("投资")
                        }
                    }
                }
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
                shadowElevation = 1.dp,
            ) {
                Column(Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "投资进度",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = "差额 ¥${DateUtils.money(remaining)}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (remaining > 0) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp),
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        color = if (remaining > 0) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.tertiary
                        },
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = when {
                            expected <= 0.0 -> "还没有应投资金额"
                            remaining <= 0.0 -> "已投满应投资金额，不能继续超投"
                            else -> "已投 ¥${DateUtils.money(actual)} / 应投 ¥${DateUtils.money(expected)}"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
                shadowElevation = 1.dp,
            ) {
                Column(Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.AccountBalanceWallet,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "投资记录",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = "共 ${records.size} 笔",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.height(8.dp))

                    if (records.isEmpty()) {
                        Text(
                            text = "还没有投资记录，点击上方「投资」录入本次金额。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        records.forEachIndexed { index, item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.tradeDate?.takeIf { it.isNotBlank() }
                                            ?: DateUtils.formatDateTime(item.createdAt),
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                    Text(
                                        text = if (index == 0) "最近一笔" else "第 ${records.size - index} 笔",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    if (item.isEstimated) {
                                        Text(
                                            "历史估算",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.tertiary,
                                        )
                                    }
                                }

                                Text(
                                    text = "+¥${DateUtils.money(item.amount)}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Spacer(Modifier.width(2.dp))
                                IconButton(onClick = { editingRecord = item }) {
                                    Icon(
                                        Icons.Rounded.Edit,
                                        contentDescription = "编辑投资记录",
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                IconButton(onClick = { deletingRecord = item }) {
                                    Icon(
                                        Icons.Rounded.Delete,
                                        contentDescription = "删除投资记录",
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }

                            if (index < records.lastIndex) {
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                                )
                            }
                        }
                    }
                }
            }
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
