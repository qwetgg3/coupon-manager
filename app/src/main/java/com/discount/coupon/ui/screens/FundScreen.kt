
package com.discount.coupon.ui.screens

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Savings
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.discount.coupon.data.expectedFundAmount
import com.discount.coupon.data.roundCents
import com.discount.coupon.ui.AppViewModel
import com.discount.coupon.ui.BuiltInFund
import com.discount.coupon.ui.builtInFunds
import com.discount.coupon.ui.components.ScreenTopBar
import com.discount.coupon.util.DateUtils

@Composable
fun FundScreen(
    vm: AppViewModel,
    onBack: () -> Unit,
    onOpenFund: (String) -> Unit
) {
    val total by vm.reinvestTotal.collectAsStateWithLifecycle()
    val actuals by vm.fundActuals.collectAsStateWithLifecycle()
    val navRows by vm.fundNavRows.collectAsStateWithLifecycle()

    // 基金专区只保留这两只基金
    val supportedFunds = builtInFunds.filter {
        it.code == "020602" || it.code == "008163"
    }

    var investingFund by remember { mutableStateOf<BuiltInFund?>(null) }
    var showHistoricalFundPicker by remember { mutableStateOf(false) }
    var historicalFund by remember { mutableStateOf<BuiltInFund?>(null) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            ScreenTopBar(title = "基金专区", onBack = onBack)
        },
    ) { innerPadding ->

        val actualTotal = actuals.sumOf { it.amount }
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color(0xFF071326),
                            Color(0xFF0A1730),
                            Color(0xFF080E1D)
                        )
                    )
                )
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
                    savedAmount = total,
                    expectedAmount = expectedFundAmount(total),
                    investedAmount = actualTotal
                )
            }

            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    color = Color(0xFF111F38).copy(alpha = 0.90f),
                    border = BorderStroke(1.dp, Color(0xFF9B8AFF).copy(alpha = 0.24f)),
                ) {
                    Row(
                        modifier = Modifier
                            .then(rememberGlassLight(Color(0xFFB7A0FF)))
                            .padding(horizontal = 15.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("REINVESTMENT ENGINE", color = Color(0xFFB5A5FF), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, letterSpacing = 1.1.sp)
                            Text("优惠收益自动转化为基金投入计划", color = Color.White, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFF9B8AFF).copy(alpha = 0.13f),
                            border = BorderStroke(1.dp, Color(0xFFB5A5FF).copy(alpha = 0.22f)),
                        ) {
                            Icon(Icons.Rounded.Savings, contentDescription = null, tint = Color(0xFFC4B8FF), modifier = Modifier.padding(10.dp).size(21.dp))
                        }
                    }
                }
            }

            item {
                ReinvestmentCard(total = total)
            }

            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(17.dp),
                    color = Color(0xFF142541).copy(alpha = 0.92f),
                    border = BorderStroke(1.dp, Color(0xFF69DFFF).copy(alpha = 0.26f)),
                ) {
                    Row(
                        modifier = Modifier
                            .clickable { showHistoricalFundPicker = true }
                            .then(rememberGlassLight(Color(0xFF68DFFF)))
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("＋", color = Color(0xFF7DE3FF), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text("补录历史投入", color = Color.White, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text("按历史日期与净值估算份额", color = Color(0xFF91A9CA), style = MaterialTheme.typography.labelSmall)
                        }
                        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = Color(0xFF7DE3FF))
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
                    text = "我的基金",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(top = 10.dp, start = 2.dp),
                )
            }

            items(supportedFunds) { fund ->
                FundCard(
                    fund = fund,
                    expectedAmount = expectedFundAmount(total),
                    actualAmount = actuals
                        .firstOrNull { it.code == fund.code }
                        ?.amount ?: 0.0,
                    onClick = { onOpenFund(fund.code) },
                    onInvest = { investingFund = fund },
                )
            }

            item {
                Text(
                    text = "金额自动同步，无需手动填写；基金信息仅作个人记录，不构成任何投资建议。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp, start = 2.dp),
                )
            }
        }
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
private fun FundOverviewHero(
    savedAmount: Double,
    expectedAmount: Double,
    investedAmount: Double,
) {
    val remaining = (expectedAmount - investedAmount).coerceAtLeast(0.0)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = Color(0xFF101F3B).copy(alpha = 0.96f),
        border = BorderStroke(1.dp, Color(0xFF62CFFF).copy(alpha = 0.30f)),
        shadowElevation = 18.dp,
    ) {
        Column(
            modifier = Modifier
                .background(
                    Brush.linearGradient(
                        listOf(
                            Color(0xFF183B70).copy(alpha = 0.72f),
                            Color(0xFF171F49).copy(alpha = 0.48f),
                            Color(0xFF101F3B)
                        )
                    )
                )
                .then(rememberGlassLight(Color(0xFF68DFFF)))
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "INVESTMENT CENTER",
                        color = Color(0xFF73D9FF),
                        style = MaterialTheme.typography.labelSmall,
                        letterSpacing = 1.8.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(5.dp))
                    Text(
                        "基金资产总览",
                        color = Color.White,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color(0xFF55D6FF).copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, Color(0xFF55D6FF).copy(alpha = 0.35f))
                ) {
                    Text(
                        "PORTFOLIO  ·  02",
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                        color = Color(0xFF8BE3FF),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Column {
                Text(
                    "累计优惠再投资",
                    color = Color(0xFF9EB4D5),
                    style = MaterialTheme.typography.labelMedium
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "¥${DateUtils.money(savedAmount)}",
                    color = Color.White,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.ExtraBold
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FundMetricTile(
                    title = "计划应投",
                    amount = expectedAmount,
                    accent = Color(0xFF73D9FF),
                    modifier = Modifier.weight(1f)
                )
                FundMetricTile(
                    title = "累计实投",
                    amount = investedAmount,
                    accent = Color(0xFFB7A0FF),
                    modifier = Modifier.weight(1f)
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("待投入额度", color = Color(0xFF9EB4D5), style = MaterialTheme.typography.labelSmall)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "¥${DateUtils.money(remaining)}",
                        color = Color(0xFF7DE6C1),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    "LIVE  TRACKING",
                    color = Color(0xFF75D9FF),
                    style = MaterialTheme.typography.labelSmall,
                    letterSpacing = 1.2.sp,
                    fontWeight = FontWeight.Bold
                )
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
        color = Color.White.copy(alpha = 0.055f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f))
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 12.dp)) {
            Text(title, color = Color(0xFF9EB4D5), style = MaterialTheme.typography.labelSmall)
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

@Composable
private fun HistoricalFundInvestmentDialog(
    fund: BuiltInFund,
    onDismiss: () -> Unit,
    onConfirm: (Double, String) -> Unit
) {
    var amountInput by remember { mutableStateOf("") }
    var dateTimeInput by remember { mutableStateOf("") }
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
                    "输入过去实际投入的金额和时间，系统会查询历史净值并估算份额。",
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

                OutlinedTextField(
                    value = dateTimeInput,
                    onValueChange = {
                        dateTimeInput = it
                        error = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("投入日期和时间") },
                    placeholder = { Text("2025-06-18 14:30") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Text
                    )
                )

                Text(
                    "时间格式：yyyy-MM-dd HH:mm，精确到分钟。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Text(
                    "历史净值可能与实际成交净值不同，系统会将该笔记录标记为「历史估算」。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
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
                    val dateTime = dateTimeInput.trim()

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

                        !dateTime.matches(
                            Regex("""\d{4}-\d{2}-\d{2} \d{2}:\d{2}""")
                        ) -> {
                            error = "时间格式错误，请使用 yyyy-MM-dd HH:mm"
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
        color = Color(0xFF111F38).copy(alpha = 0.94f),
        border = BorderStroke(
            1.dp,
            Color(0xFF6BCFFF).copy(alpha = .25f)
        ),
    ) {
        Column(
            Modifier
                .background(
                    Brush.linearGradient(
                        listOf(Color(0xFF172C50), Color(0xFF111F38), Color(0xFF171D3A))
                    ),
                    RoundedCornerShape(22.dp)
                )
                .then(rememberGlassLight(Color(0xFF6BCFFF)))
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

                    Text(
                        change?.let {
                            String.format("%+.2f%%", it)
                        } ?: "等待同步",
                        color = if ((change ?: 0.0) >= 0) {
                            Color(0xFF159B79)
                        } else {
                            Color(0xFFE06B67)
                        },
                        style = MaterialTheme.typography.labelMedium
                    )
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

                    drawPath(
                        path,
                        color = Color(0xFF55D6FF).copy(alpha = 0.18f),
                        style = Stroke(width = 11.dp.toPx(), cap = StrokeCap.Round)
                    )
                    drawPath(
                        path,
                        color = Color(0xFF69DFFF),
                        style = Stroke(
                            width = 2.8.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    )
                }
            } else {
                Text(
                    "首次同步后将显示净值走势",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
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
private fun ReinvestmentCard(total: Double) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                brush = Brush.linearGradient(
                    listOf(
                        Color(0xFF243F82),
                        Color(0xFF182B58),
                        Color(0xFF101A35)
                    )
                ),
                shape = RoundedCornerShape(26.dp),
            )
            .shadow(16.dp, RoundedCornerShape(26.dp))
            .then(rememberGlassLight(Color(0xFF9B8AFF)))
            .padding(horizontal = 20.dp, vertical = 20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "优惠再投资金额",
                color = Color.White.copy(alpha = 0.85f),
                style = MaterialTheme.typography.labelMedium,
                letterSpacing = 1.sp,
            )

            Spacer(Modifier.weight(1f))

            Surface(
                color = Color.White.copy(alpha = 0.12f),
                contentColor = Color.White,
                shape = RoundedCornerShape(50),
            ) {
                Text(
                    text = "自动同步",
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(
                        horizontal = 9.dp,
                        vertical = 4.dp
                    ),
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = "¥",
                color = Color.White.copy(alpha = 0.9f),
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(bottom = 6.dp),
            )

            Spacer(Modifier.width(3.dp))

            Text(
                text = DateUtils.money(total),
                color = Color.White,
                fontSize = 40.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
            )
        }

        Spacer(Modifier.height(10.dp))

        Text(
            text = if (total == 0.0) {
                "目前还没有新增的累计已省，两只基金均为 0；以后新增会自动同步"
            } else {
                "= 累计已省的新增部分（此前的金额不追溯），两只基金各占一半"
            },
            color = Color.White.copy(alpha = 0.7f),
            style = MaterialTheme.typography.labelSmall,
        )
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
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(22.dp),
        color = Color(0xFF111F38).copy(alpha = 0.96f),
        border = BorderStroke(
            1.dp,
            Color(0xFF6BCFFF).copy(alpha = 0.28f)
        ),
    ) {
        Column(
            modifier = Modifier
                .background(
                    Brush.linearGradient(
                        listOf(Color(0xFF1A3158), Color(0xFF111F38), Color(0xFF171D3A))
                    ),
                    RoundedCornerShape(22.dp)
                )
                .then(rememberGlassLight(Color(0xFF68DFFF)))
                .padding(horizontal = 16.dp, vertical = 15.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF4C83FF).copy(alpha = 0.16f),
                    contentColor = Color(0xFF78B7FF),
                ) {
                    Icon(
                        Icons.Rounded.Savings,
                        contentDescription = null,
                        modifier = Modifier
                            .padding(10.dp)
                            .size(20.dp),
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

            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp),
                trackColor = Color(0xFF263958),
                color = if (remaining > 0) Color(0xFF68DFFF) else Color(0xFF65E6BC),
            )
        }
    }
}

@Composable
private fun FundInvestmentDialog(
    title: String,
    remaining: Double,
    onDismiss: () -> Unit,
    onConfirm: (Double) -> Unit,
) {
    var input by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("投资 · $title") },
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
                Text("确认投资")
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
                    text = "输入本次投入金额，确认后会累加到该基金的实际投资额，并保留这次记录。",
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
                    label = { Text("本次投资金额") },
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
