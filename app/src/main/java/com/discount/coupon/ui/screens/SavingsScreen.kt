package com.discount.coupon.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExtendedFloatingActionButton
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
                isCoupon = false,
                manualSaving = saving,
            )
        }
        (couponEntries + manualEntries).sortedByDescending { it.timestamp }
    }
    val couponTotal by vm.couponUsedTotal.collectAsStateWithLifecycle()
    val manualTotal by vm.manualTotal.collectAsStateWithLifecycle()
    val usedTotal by vm.usedTotal.collectAsStateWithLifecycle()

    var showDialog by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<ManualSaving?>(null) }
    var selectedEntry by remember { mutableStateOf<SavingsTimelineEntry?>(null) }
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
                .liquidGlassBackdrop()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 110.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                SavingsHeader(manualTotal = manualTotal, usedTotal = usedTotal, couponTotal = couponTotal)
            }

            item {
                SavingsSectionTitle(title = "省钱记录", subtitle = "优惠券与手动补录按发生时间统一排列")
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
                items(timeline, key = { it.id }) { entry ->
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
            .background(
                brush = Brush.linearGradient(listOf(Color(0xDFFFFFFF), Color(0xBFE3F3FF), Color(0xCFEDE7FF))),
                shape = RoundedCornerShape(26.dp),
            )
            .then(rememberGlassLight(Color(0xFF7655C9)))
            .padding(horizontal = 20.dp, vertical = 18.dp),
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
            horizontalArrangement = Arrangement.spacedBy(9.dp),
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
        shape = RoundedCornerShape(15.dp),
        color = Color.White.copy(alpha = 0.52f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.82f)),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 9.dp),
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
    val accent = if (entry.isCoupon) Color(0xFF3985C8) else Color(0xFF269A78)
    val pale = if (entry.isCoupon) Color(0xFFEAF4FF) else Color(0xFFE8F7F1)
    val note = entry.title
    val manualCategory = when {
        note.startsWith("银行立减金") -> "银行优惠"
        note.startsWith("支付宝立减金") -> "支付宝"
        note.startsWith("微信立减金") -> "微信"
        note.startsWith("活动收入") -> "活动收入"
        else -> "其他收入"
    }
    val manualDetail = when {
        note.startsWith("银行立减金 · ") -> note.removePrefix("银行立减金 · ")
        note.startsWith("银行立减金") -> note
        note == "支付宝立减金" || note == "微信立减金" || note == "活动收入" -> "补充入账"
        else -> note
    }

    Surface(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(22.dp),
        color = Color.White.copy(alpha = 0.78f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.96f)),
        shadowElevation = 9.dp,
    ) {
        Column(
            modifier = Modifier
                .then(rememberGlassLight(accent))
                .padding(horizontal = 15.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(shape = RoundedCornerShape(11.dp), color = pale) {
                    Icon(
                        imageVector = if (entry.isCoupon) Icons.Rounded.Savings else Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.padding(9.dp).size(20.dp),
                        tint = accent,
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = if (entry.isCoupon) entry.title else manualCategory,
                        style = MaterialTheme.typography.titleSmall,
                        color = Color(0xFF172B45),
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                    Text(
                        text = if (entry.isCoupon) entry.subtitle.substringBefore(" · ") else manualDetail,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF526982),
                        maxLines = 1,
                    )
                }
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    GradientText(
                        text = "+¥${DateUtils.money(entry.amount)}",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.ExtraBold,
                        ),
                        maxLines = 1,
                    )
                    Text(
                        text = if (entry.isCoupon) "优惠抵扣" else "收入补充",
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                if (entry.manualSaving != null) {
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Rounded.Delete, contentDescription = "删除这笔补录", modifier = Modifier.size(18.dp), tint = Color(0xFF718198))
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(shape = RoundedCornerShape(50), color = pale) {
                    Text(
                        text = if (entry.isCoupon) "优惠券记录" else "补充记录",
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Spacer(Modifier.weight(1f))
                Text(
                    text = DateUtils.formatShortDate(entry.timestamp),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF718198),
                )
                Spacer(Modifier.width(5.dp))
                Text("›", color = Color(0xFF91A0B2), style = MaterialTheme.typography.titleMedium)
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
