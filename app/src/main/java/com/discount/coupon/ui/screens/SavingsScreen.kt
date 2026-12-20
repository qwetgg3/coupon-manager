package com.discount.coupon.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.draw.shadow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.discount.coupon.data.ManualSaving
import com.discount.coupon.ui.AppViewModel
import com.discount.coupon.ui.components.ConfirmDialog
import com.discount.coupon.ui.components.EmptyState
import com.discount.coupon.ui.components.GradientText
import com.discount.coupon.ui.components.ManualSavingDialog
import com.discount.coupon.ui.components.ScreenTopBar
import com.discount.coupon.ui.theme.StatusPalette
import com.discount.coupon.util.DateUtils

private data class SavingsTimelineEntry(
    val id: String,
    val timestamp: Long,
    val title: String,
    val subtitle: String,
    val amount: Double,
    val isCoupon: Boolean,
    val manualSaving: ManualSaving? = null,
)

/**
 * Ledger of hand-entered savings. Every record can be reviewed and removed,
 * which keeps the 累计已省 total explainable.
 */
private fun isCouponLikeManualNote(note: String): Boolean {
    val value = note.trim()
    return value.startsWith("银行立减金") || value == "支付宝立减金" || value == "微信立减金"
}

@Composable
fun SavingsScreen(vm: AppViewModel, onBack: () -> Unit) {
    val savings by vm.manualSavings.collectAsStateWithLifecycle()
    val coupons by vm.coupons.collectAsStateWithLifecycle()
    val usedCoupons = remember(coupons) { coupons.filter { it.statusEnum == com.discount.coupon.data.CouponStatus.USED }.sortedByDescending { it.usedAt ?: it.updatedAt } }
    val timeline = remember(savings, usedCoupons) {
        val couponEntries = usedCoupons.map { coupon ->
            val time = coupon.usedAt ?: coupon.updatedAt
            SavingsTimelineEntry(
                id = "coupon-${coupon.id}",
                timestamp = time,
                title = coupon.title.ifBlank { "优惠券" },
                subtitle = "${coupon.platform.ifBlank { "优惠券" }} · ${DateUtils.formatShortDate(time)}",
                amount = coupon.amount,
                isCoupon = true,
            )
        }
        val manualEntries = savings.map { saving ->
            SavingsTimelineEntry(
                id = "manual-${saving.id}",
                timestamp = saving.createdAt,
                title = saving.note.ifBlank { "其他收入" },
                subtitle = DateUtils.formatShortDate(saving.createdAt),
                amount = saving.amount,
                isCoupon = isCouponLikeManualNote(saving.note),
                manualSaving = saving,
            )
        }
        (couponEntries + manualEntries).sortedByDescending { it.timestamp }
    }
    val rawManualTotal by vm.manualTotal.collectAsStateWithLifecycle()
    val rawCouponTotal by vm.couponUsedTotal.collectAsStateWithLifecycle()
    val usedTotal by vm.usedTotal.collectAsStateWithLifecycle()
    val couponLikeManualTotal = remember(savings) { savings.filter { isCouponLikeManualNote(it.note) }.sumOf { it.amount } }
    val manualTotal = rawManualTotal - couponLikeManualTotal
    val couponTotal = rawCouponTotal + couponLikeManualTotal
    val couponLikeManualTotal = remember(savings) { savings.filter { isCouponLikeManualNote(it.note) }.sumOf { it.amount } }
    val manualTotal = rawManualTotal - couponLikeManualTotal
    val couponTotal = rawCouponTotal + couponLikeManualTotal

    var showDialog by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<ManualSaving?>(null) }
    var selectedEntry by remember { mutableStateOf<SavingsTimelineEntry?>(null) }
    var sortByAmount by remember { mutableStateOf(false) }
    val displayedTimeline = remember(timeline, sortByAmount) {
        if (sortByAmount) timeline.sortedByDescending { it.amount } else timeline.sortedByDescending { it.timestamp }
    }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(vm.message) {
        val message = vm.message
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            vm.consumeMessage()
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = { ScreenTopBar(title = "省钱明细", onBack = onBack) },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showDialog = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                text = { Text("新增补录", fontWeight = FontWeight.SemiBold) },
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .savingsGlassBackdrop()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 116.dp),
            verticalArrangement = Arrangement.spacedBy(15.dp),
        ) {
            item {
                SavingsHeader(manualTotal = manualTotal, usedTotal = usedTotal, couponTotal = couponTotal)
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    SavingsSectionTitle(title = "省钱记录", subtitle = "优惠券与手动补录统一展示，可按金额快速筛选")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = !sortByAmount, onClick = { sortByAmount = false }, label = { Text("按时间") })
                        FilterChip(selected = sortByAmount, onClick = { sortByAmount = true }, label = { Text("金额从高到低") })
                    }
                }
            }
            if (timeline.isEmpty()) {
                item {
                    EmptyState(
                        icon = Icons.Rounded.Savings,
                        title = "还没有省钱记录",
                        subtitle = "已使用的优惠券和手动补录都会自动显示在这里",
                        actionLabel = "新增补录",
                        onAction = { showDialog = true },
                    )
                }
            } else {
                items(displayedTimeline, key = { it.id }) { entry ->
                    SavingsTimelineRow(
                        entry = entry,
                        onClick = { selectedEntry = entry },
                        onDelete = { entry.manualSaving?.let { pendingDelete = it } },
                    )
                }
            }
        }
    }

    if (showDialog) {
        ManualSavingDialog(
            onDismiss = { showDialog = false },
            onConfirm = { amount, note -> vm.addManualSaving(amount, note) },
        )
    }

    selectedEntry?.let { entry ->
        AlertDialog(
            onDismissRequest = { selectedEntry = null },
            title = { Text("记录详情") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(entry.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text("金额：¥${DateUtils.money(entry.amount)}")
                    Text("时间：${DateUtils.formatFullDateTime(entry.timestamp)}")
                    Text(if (entry.isCoupon) "类型：优惠券" else "类型：手动记录")
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedEntry = null }) { Text("关闭") }
            },
        )
    }

    pendingDelete?.let { item ->
        ConfirmDialog(
            title = "删除这笔补录",
            message = "删除后，「累计已省」会相应减少 ¥${DateUtils.money(item.amount)}。",
            confirmText = "删除",
            destructive = true,
            onConfirm = { vm.deleteManualSaving(item) },
            onDismiss = { pendingDelete = null },
        )
    }
}

@Composable
private fun SavingsHeader(manualTotal: Double, usedTotal: Double, couponTotal: Double) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(
                elevation = 22.dp,
                shape = RoundedCornerShape(28.dp),
                ambientColor = Color(0xFF688FE0).copy(alpha = 0.22f),
                spotColor = Color(0xFF8D6DE0).copy(alpha = 0.24f),
            )
            .background(
                brush = Brush.linearGradient(listOf(Color(0xEFFFFFFF), Color(0xCFE3F3FF), Color(0xD7E9DFFF), Color(0xD9EEE8FF))),
                shape = RoundedCornerShape(28.dp),
            )
            .border(1.dp, Brush.linearGradient(listOf(Color.White, Color(0xFF9BCBFF).copy(alpha = 0.70f), Color.White)), RoundedCornerShape(28.dp))
            .then(rememberGlassLight(Color(0xFF7655C9)))
            .padding(horizontal = 21.dp, vertical = 21.dp),
    ) {
        GradientText(
            text = "累计已省",
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.2.sp,
            ),
        )
        Spacer(Modifier.height(3.dp))
        GradientText(
            text = "¥${DateUtils.money(usedTotal)}",
            style = MaterialTheme.typography.headlineLarge.copy(
                fontSize = 36.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.8).sp,
            ),
            maxLines = 1,
        )
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(11.dp),
        ) {
            SavingsMiniStat(
                modifier = Modifier.weight(1f),
                label = "优惠券省下",
                amount = couponTotal,
                accent = Color(0xFF347FC2),
            )
            SavingsMiniStat(
                modifier = Modifier.weight(1f),
                label = "补充收入",
                amount = manualTotal,
                accent = Color(0xFF218B68),
            )
        }
    }
}

@Composable
private fun SavingsMiniStat(
    modifier: Modifier = Modifier,
    label: String,
    amount: Double,
    accent: Color,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(17.dp),
        color = Color.White.copy(alpha = 0.64f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.96f)),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = Color(0xFF526982))
            Text(
                text = "¥${DateUtils.money(amount)}",
                style = MaterialTheme.typography.titleSmall,
                color = accent,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun SavingsTimelineRow(entry: SavingsTimelineEntry, onClick: () -> Unit, onDelete: () -> Unit) {
    val amountColor = when {
        entry.amount >= 200 -> Color(0xFFE6007E)
        entry.amount >= 100 -> Color(0xFFB52BE8)
        entry.amount >= 50 -> Color(0xFF315FEA)
        entry.amount >= 20 -> Color(0xFF078CCB)
        entry.amount >= 10 -> Color(0xFF079B86)
        else -> Color(0xFF39945B)
    }
    val panelColor = when {
        entry.amount >= 200 -> Color(0xFFFFD9EC)
        entry.amount >= 100 -> Color(0xFFF0DFFF)
        entry.amount >= 50 -> Color(0xFFDCE5FF)
        entry.amount >= 20 -> Color(0xFFDDF3FF)
        entry.amount >= 10 -> Color(0xFFD9F7F0)
        else -> Color(0xFFE5F5E8)
    }
    Surface(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(22.dp),
        color = Color.White.copy(alpha = 0.78f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.98f)),
        shadowElevation = 10.dp,
    ) {
        Row(
            modifier = Modifier.height(104.dp).then(rememberGlassLight(amountColor)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.width(112.dp).fillMaxSize().background(panelColor),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text("¥", color = amountColor.copy(alpha = 0.88f), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Text(
                    DateUtils.money(entry.amount),
                    color = amountColor,
                    fontSize = 25.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                )
            }
            Column(
                modifier = Modifier.weight(1f).padding(start = 13.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = RoundedCornerShape(7.dp),
                        color = amountColor.copy(alpha = 0.12f),
                    ) {
                        Text(
                            if (entry.isCoupon) "优惠券" else "手动补录",
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                            color = amountColor,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    if (entry.manualSaving != null) {
                        IconButton(onClick = onDelete, modifier = Modifier.size(30.dp)) {
                            Icon(Icons.Rounded.Delete, contentDescription = "删除这笔补录", modifier = Modifier.size(18.dp), tint = Color(0xFF52627D))
                        }
                    }
                }
                Spacer(Modifier.height(5.dp))
                Text(
                    entry.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = Color(0xFF172B45),
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    entry.subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF526982),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun SavingRow(item: ManualSaving, onDelete: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = Color.White.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.96f)),
        shadowElevation = 8.dp,
    ) {
        Row(
            modifier = Modifier
                .then(rememberGlassLight(Color(0xFF34A985)))
                .padding(start = 16.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.note.ifBlank { "手动补录" },
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = DateUtils.formatDateTime(item.createdAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = "+¥${DateUtils.money(item.amount)}",
                style = MaterialTheme.typography.titleMedium,
                color = StatusPalette.unused,
                fontWeight = FontWeight.Bold,
            )
            IconButton(onClick = onDelete) {
                Icon(
                    Icons.Rounded.Delete,
                    contentDescription = "删除这笔补录",
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}


@Composable
private fun SavingsSectionTitle(title: String, subtitle: String) {
    Column(modifier = Modifier.padding(top = 8.dp, bottom = 2.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        GradientText(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
        )
        Text(subtitle, style = MaterialTheme.typography.labelSmall, color = Color(0xFF526982))
    }
}

@Composable
private fun GlassInfoCard(text: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = Color.White.copy(alpha = 0.68f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.96f)),
        shadowElevation = 8.dp,
    ) {
        Text(text, modifier = Modifier.padding(16.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun CouponSavingRow(title: String, platform: String, amount: Double, timestamp: Long) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = Color.White.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.96f)),
        shadowElevation = 8.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(shape = RoundedCornerShape(12.dp), color = Color(0xFF62B99A).copy(alpha = 0.16f)) {
                Icon(Icons.Rounded.Savings, contentDescription = null, modifier = Modifier.padding(9.dp).size(20.dp), tint = Color(0xFF238B69))
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
                Text("${platform.ifBlank { "优惠券" }} · ${DateUtils.formatDateTime(timestamp)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text("+¥${DateUtils.money(amount)}", style = MaterialTheme.typography.titleMedium, color = Color(0xFF16845F), fontWeight = FontWeight.Bold)
        }
    }
}
