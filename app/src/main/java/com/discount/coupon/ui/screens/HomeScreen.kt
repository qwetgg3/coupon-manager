package com.discount.coupon.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.LocalOffer
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.discount.coupon.data.Coupon
import com.discount.coupon.data.CouponStatus
import com.discount.coupon.data.ManualSaving
import com.discount.coupon.ui.AppViewModel
import com.discount.coupon.ui.CouponSort
import com.discount.coupon.ui.components.ConfirmDialog
import com.discount.coupon.ui.components.EmptyState
import com.discount.coupon.ui.components.GradientText
import com.discount.coupon.ui.components.ManualSavingDialog
import com.discount.coupon.ui.components.PlatformBadge
import com.discount.coupon.ui.components.StatusPill
import com.discount.coupon.ui.theme.CouponRed
import com.discount.coupon.ui.theme.StatusPalette
import com.discount.coupon.util.SavingPoint
import com.discount.coupon.util.DateUtils

@Composable
fun HomeScreen(
    vm: AppViewModel,
    onAdd: () -> Unit,
    onOpen: (Coupon) -> Unit,
    onEdit: (Coupon) -> Unit,
    onSettings: () -> Unit,
    onOpenSavings: () -> Unit,
    onOpenFunds: () -> Unit,
    onOpenCharts: () -> Unit,
) {
    val coupons by vm.coupons.collectAsStateWithLifecycle()
    val usedTotal by vm.usedTotal.collectAsStateWithLifecycle()
    val couponUsedTotal by vm.couponUsedTotal.collectAsStateWithLifecycle()
    val manualTotal by vm.manualTotal.collectAsStateWithLifecycle()
    val manualSavings by vm.manualSavings.collectAsStateWithLifecycle()
    val selectedTab = vm.selectedTab
    val platformFilter = vm.platformFilter
    val sort = vm.sort

    val visible = remember(coupons, selectedTab, platformFilter, sort) { vm.filter(coupons) }
    val platforms = remember(coupons) { vm.platforms(coupons) }
    val counts = remember(coupons) {
        CouponStatus.entries.associateWith { status -> coupons.count { it.statusEnum == status } }
    }
    val mergedUsedCount = (counts[CouponStatus.USED] ?: 0) + (counts[CouponStatus.EXPIRED] ?: 0)
    val expiringSoon = remember(coupons) {
        coupons.filter { coupon ->
            coupon.statusEnum == CouponStatus.UNUSED && coupon.expireAt?.let { DateUtils.daysLeft(it) in 0L..3L } == true
        }.sortedBy { it.expireAt }.take(3)
    }

    val snackbarHostState = remember { SnackbarHostState() }
    var pendingDelete by remember { mutableStateOf<Coupon?>(null) }
    var pendingDeleteSaving by remember { mutableStateOf<ManualSaving?>(null) }
    var editingSaving by remember { mutableStateOf<ManualSaving?>(null) }
    var showSavingDialog by remember { mutableStateOf(false) }
    var showSavingDetails by remember { mutableStateOf(false) }

    LaunchedEffect(vm.message) {
        val message = vm.message
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            vm.consumeMessage()
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                modifier = Modifier.glassPressFeedback(onAdd),
                onClick = onAdd,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                text = { Text("添加优惠券", fontWeight = FontWeight.SemiBold) },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .liquidGlassBackdrop()
                .padding(innerPadding),
        ) {
            HomeHeader(unusedCount = counts[CouponStatus.UNUSED] ?: 0, onSettings = onSettings)

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .weight(1f),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 110.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    SummaryCard(
                        totalSaved = usedTotal,
                        couponTotal = couponUsedTotal,
                        manualTotal = manualTotal,
                        unusedCount = counts[CouponStatus.UNUSED] ?: 0,
                        usedCount = mergedUsedCount,
                        onAddSaving = { showSavingDialog = true },
                        savingDetailsExpanded = showSavingDetails,
                        onToggleSavingDetails = { showSavingDetails = !showSavingDetails },
                    )
                }

                if (expiringSoon.isNotEmpty()) {
                    item {
                        ExpiringSoonCard(
                            coupons = expiringSoon,
                            onOpen = onOpen,
                        )
                    }
                }

                if (showSavingDetails) {
                    item {
                        ManualSavingDetails(
                            entries = manualSavings.sortedByDescending { it.createdAt },
                            onDelete = { pendingDeleteSaving = it },
                            onEdit = { editingSaving = it },
                        )
                    }
                }

                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 2.dp, bottom = 1.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (selectedTab == CouponStatus.UNUSED) "未使用优惠券" else "已使用优惠券",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = if (selectedTab == CouponStatus.UNUSED) {
                                    "还有 ${counts[CouponStatus.UNUSED] ?: 0} 张优惠券可以使用"
                                } else {
                                    "已收纳 ${mergedUsedCount} 张已使用或过期优惠券"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                        ) {
                            Text(
                                text = "${visible.size} 张",
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                        }
                    }
                }

                item {
                    LibraryTabs(
                        selected = selectedTab,
                        counts = counts,
                        onSelect = vm::selectTab,
                    )
                }

                item {
                    FilterRow(
                        platforms = platforms,
                        selectedPlatform = platformFilter,
                        sort = sort,
                        onSelectPlatform = vm::selectPlatform,
                        onSelectSort = vm::updateSort,
                    )
                }

                if (visible.isEmpty()) {
                    item {
                        EmptyState(
                            icon = Icons.Rounded.LocalOffer,
                            title = when (selectedTab) {
                                CouponStatus.UNUSED -> "还没有未使用的优惠券"
                                else -> "还没有已使用的优惠券"
                            },
                            subtitle = when {
                                platformFilter != null -> "没有找到符合条件的优惠券，换个平台试试"
                                selectedTab == CouponStatus.UNUSED -> "拍照识别或手动添加，把每一张优惠都记下来"
                                else -> "用掉优惠券后点「标记已用」，过期券也会自动收纳到这里（不计入金额）"
                            },
                            actionLabel = "添加优惠券",
                            onAction = onAdd,
                        )
                    }
                } else {
                    items(visible, key = { it.id }) { coupon ->
                        CouponCard(
                            coupon = coupon,
                            onClick = { onOpen(coupon) },
                            onMarkUsed = { vm.markUsed(coupon) },
                            onMarkExpired = { vm.markExpired(coupon) },
                            onRestore = { vm.restore(coupon) },
                            onEdit = { onEdit(coupon) },
                            onDelete = { pendingDelete = coupon },
                        )
                    }
                }
            }
        }
    }

    pendingDeleteSaving?.let { saving ->
        ConfirmDialog(
            title = "删除补录记录",
            message = "确定删除「${saving.note.ifBlank { "补充收入" }} · ¥${DateUtils.money(saving.amount)}」吗？删除后不可恢复。",
            confirmText = "删除",
            destructive = true,
            onConfirm = { vm.deleteManualSaving(saving); pendingDeleteSaving = null },
            onDismiss = { pendingDeleteSaving = null },
        )
    }
    pendingDelete?.let { coupon ->
        ConfirmDialog(
            title = "删除优惠券",
            message = "确定删除「${coupon.platform.ifBlank { "优惠券" }} · ${coupon.title.ifBlank { "¥${DateUtils.money(coupon.amount)}" }}」吗？删除后不可恢复。",
            confirmText = "删除",
            destructive = true,
            onConfirm = { vm.delete(coupon) },
            onDismiss = { pendingDelete = null },
        )
    }

    if (showSavingDialog) {
        ManualSavingDialog(
            onDismiss = { showSavingDialog = false },
            onConfirm = { amount, note -> vm.addManualSaving(amount, note) },
        )
    }
    editingSaving?.let { saving ->
        ManualSavingDialog(
            initialSaving = saving,
            onDismiss = { editingSaving = null },
            onConfirm = { amount, note -> vm.updateManualSaving(saving, amount, note); editingSaving = null },
        )
    }
}

@Composable
private fun ExpiringSoonCard(
    coupons: List<Coupon>,
    onOpen: (Coupon) -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = Color(0xFFFFF8EE).copy(alpha = 0.96f),
        border = BorderStroke(1.dp, Color(0xFFF2D8B5)),
        shadowElevation = 3.dp,
    ) {
        Column(modifier = Modifier.padding(horizontal = 15.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Rounded.CalendarToday,
                    contentDescription = null,
                    tint = Color(0xFFB86A20),
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(7.dp))
                Text(
                    "即将到期",
                    style = MaterialTheme.typography.titleSmall,
                    color = Color(0xFF75451D),
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    "未来 3 天 · ${coupons.size} 张",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF9A6737),
                )
            }
            Spacer(Modifier.height(7.dp))
            coupons.forEachIndexed { index, coupon ->
                if (index > 0) {
                    HorizontalDivider(color = Color(0xFFEEDFCB))
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpen(coupon) }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            coupon.title.ifBlank { coupon.platform.ifBlank { "优惠券" } },
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color(0xFF51391F),
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            coupon.platform.ifBlank { "优惠券" },
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF9A7957),
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            "¥${DateUtils.money(coupon.amount)}",
                            style = MaterialTheme.typography.titleSmall,
                            color = Color(0xFFB65E2A),
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            DateUtils.expiryLabel(coupon.expireAt),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFB86A20),
                        )
                    }
                    Icon(
                        Icons.Rounded.ChevronRight,
                        contentDescription = "查看优惠券详情",
                        tint = Color(0xFFB58A61),
                        modifier = Modifier.padding(start = 4.dp).size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeHeader(unusedCount: Int, onSettings: () -> Unit) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        shape = RoundedCornerShape(20.dp),
        color = Color.White,
        border = BorderStroke(1.dp, Color(0xFFE3EEE9)),
        shadowElevation = 2.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 18.dp, end = 8.dp, top = 9.dp, bottom = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "优惠券收纳",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF183B32),
                )
                Text(
                    text = "还有 $unusedCount 张券待使用",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF668078),
                )
            }
            IconButton(onClick = onSettings) {
                Icon(Icons.Rounded.Settings, contentDescription = "设置", tint = Color(0xFF477568))
            }
        }
    }
}
@Composable
private fun SummaryCard(
    totalSaved: Double,
    couponTotal: Double,
    manualTotal: Double,
    unusedCount: Int,
    usedCount: Int,
    onAddSaving: () -> Unit,
    savingDetailsExpanded: Boolean,
    onToggleSavingDetails: () -> Unit,
) {
    val cardShape = RoundedCornerShape(26.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(8.dp, cardShape, ambientColor = Color(0xFF1D6B52).copy(alpha = 0.12f))
            .background(
                Brush.linearGradient(listOf(Color(0xFF174F40), Color(0xFF26745A), Color(0xFF32866A))),
                cardShape,
            )
            .border(1.dp, Color.White.copy(alpha = 0.18f), cardShape),
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            drawCircle(
                color = Color.White.copy(alpha = 0.055f),
                radius = size.width * 0.48f,
                center = Offset(size.width * 1.02f, -size.height * 0.08f),
            )
        }
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 19.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("累计已省", color = Color.White.copy(alpha = 0.82f), style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.weight(1f))
                Surface(
                    modifier = Modifier.clickable(onClick = onAddSaving),
                    color = Color.White.copy(alpha = 0.16f),
                    contentColor = Color.White,
                    shape = RoundedCornerShape(50),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("补录", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
            Spacer(Modifier.height(5.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text("¥", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 5.dp))
                Spacer(Modifier.width(4.dp))
                Text(
                    DateUtils.money(totalSaved),
                    color = Color.White,
                    fontSize = 38.sp,
                    lineHeight = 44.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
            }
            Spacer(Modifier.height(17.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                listOf("待使用" to unusedCount, "已使用/过期" to usedCount).forEach { (label, count) ->
                    Surface(color = Color.White.copy(alpha = 0.14f), shape = RoundedCornerShape(12.dp)) {
                        Row(
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(label, color = Color.White.copy(alpha = 0.78f), style = MaterialTheme.typography.labelSmall)
                            Spacer(Modifier.width(6.dp))
                            Text(count.toString(), color = Color.White, style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
            }
            Spacer(Modifier.height(15.dp))
            HorizontalDivider(color = Color.White.copy(alpha = 0.18f))
            Spacer(Modifier.height(11.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "优惠券 ¥${DateUtils.money(couponTotal)}" +
                        if (manualTotal > 0) "  ·  手动补录 ¥${DateUtils.money(manualTotal)}" else "",
                    color = Color.White.copy(alpha = 0.82f),
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.weight(1f),
                )
                Row(modifier = Modifier.clickable(onClick = onToggleSavingDetails), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = if (savingDetailsExpanded) "收起明细" else "补录明细",
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall,
                    )
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, modifier = Modifier.size(15.dp), tint = Color.White)
                }
            }
        }
    }
}
@Composable
private fun ManualSavingDetails(entries: List<ManualSaving>, onDelete: (ManualSaving) -> Unit, onEdit: (ManualSaving) -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = Color.White.copy(alpha = 0.82f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.92f)),
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("补录明细", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.weight(1f))
                Text("${entries.size} 笔", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (entries.isEmpty()) {
                Text("暂无补录记录", modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                entries.forEachIndexed { index, entry ->
                    if (index > 0) HorizontalDivider(color = Color(0xFFE5EBF2))
                    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(entry.note.ifBlank { "补充收入" }, style = MaterialTheme.typography.bodyMedium, color = Color(0xFF263B52), fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(DateUtils.formatDateTime(entry.createdAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text("+¥${DateUtils.money(entry.amount)}", style = MaterialTheme.typography.titleSmall, color = Color(0xFF16845F), fontWeight = FontWeight.Bold)
                        IconButton(onClick = { onEdit(entry) }, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Rounded.Edit, contentDescription = "编辑补录记录", tint = Color(0xFF3979B9), modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = { onDelete(entry) }, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Rounded.Delete, contentDescription = "删除补录记录", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}
@Composable
private fun SavingsMiniChartCard(
    series: List<SavingPoint>,
    onClick: () -> Unit,
) {
    val total = series.sumOf { it.amount }
    val maxValue = (series.maxOfOrNull { it.amount } ?: 0.0).coerceAtLeast(1.0)
    Surface(
        modifier = Modifier.fillMaxWidth().glassPressFeedback(onClick),
        shape = RoundedCornerShape(22.dp),
        color = Color.White.copy(alpha = 0.58f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.92f)),
        shadowElevation = 10.dp,
    ) {
        Column(modifier = Modifier.then(rememberGlassLight(Color(0xFF7655C9))).padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("近7天省钱趋势", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "近一周累计 ¥${DateUtils.money(total)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    "查看完整统计  ›",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Spacer(Modifier.height(12.dp))
            Canvas(
                modifier = Modifier.fillMaxWidth().height(82.dp),
            ) {
                if (series.isEmpty()) return@Canvas
                val values = series.map { it.amount }
                val max = maxValue.toFloat()
                val stepX = if (values.size <= 1) size.width else size.width / (values.size - 1)
                val points = values.mapIndexed { index, value ->
                    Offset(
                        x = index * stepX,
                        y = size.height - (value.toFloat() / max) * (size.height * 0.78f) - size.height * 0.08f,
                    )
                }
                // Subtle baseline and area fill keep the chart readable without visual clutter.
                drawLine(
                    color = Color(0xFFE7EFED),
                    start = Offset(0f, size.height - 1f),
                    end = Offset(size.width, size.height - 1f),
                    strokeWidth = 1.dp.toPx(),
                )
                if (points.size > 1) {
                    val area = Path().apply {
                        moveTo(points.first().x, size.height)
                        points.forEach { lineTo(it.x, it.y) }
                        lineTo(points.last().x, size.height)
                        close()
                    }
                    drawPath(area, Brush.verticalGradient(listOf(Color(0xFF168C78).copy(alpha = 0.22f), Color(0xFF168C78).copy(alpha = 0.01f))))
                    val line = Path().apply {
                        moveTo(points.first().x, points.first().y)
                        points.drop(1).forEach { lineTo(it.x, it.y) }
                    }
                    drawPath(
                        line,
                        color = Color(0xFF168C78),
                        style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round),
                    )
                }
                points.forEach { point ->
                    drawCircle(Color.White, radius = 4.dp.toPx(), center = point)
                    drawCircle(Color(0xFF168C78), radius = 3.dp.toPx(), center = point)
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("7天前", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("今天", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun FundEntryCard(total: Double, onClick: () -> Unit) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .glassPressFeedback(onClick),
        shape = RoundedCornerShape(22.dp),
        color = Color.White.copy(alpha = 0.58f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.92f)),
    ) {
        Row(
            modifier = Modifier
                .then(rememberGlassLight(Color(0xFF7655C9)))
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = CouponRed.copy(alpha = 0.10f),
                contentColor = CouponRed,
            ) {
                Icon(
                    Icons.Rounded.Savings,
                    contentDescription = null,
                    modifier = Modifier
                        .padding(10.dp)
                        .size(22.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text("基金专区", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "优惠再投资金额 ¥${DateUtils.money(total)} · 两只基金各半",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ChartEntryCard(onClick: () -> Unit) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .glassPressFeedback(onClick),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.85f)),
        shadowElevation = 8.dp,
    ) {
        Row(
            modifier = Modifier
                .then(rememberGlassLight(Color(0xFF3985C8)))
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.10f),
                contentColor = MaterialTheme.colorScheme.primary,
            ) {
                Icon(
                    Icons.Rounded.ShowChart,
                    contentDescription = null,
                    modifier = Modifier
                        .padding(10.dp)
                        .size(22.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text("省钱曲线", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "每天 · 每月 · 每年，点击数据点查看明细",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SavedChip(text: String) {
    Surface(
        color = Color.White.copy(alpha = 0.16f),
        contentColor = Color.White,
        shape = RoundedCornerShape(50),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun LibraryTabs(
    selected: CouponStatus,
    counts: Map<CouponStatus, Int>,
    onSelect: (CouponStatus) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.White.copy(alpha = 0.38f), RoundedCornerShape(18.dp))
            .padding(4.dp),
    ) {
        listOf(CouponStatus.UNUSED, CouponStatus.USED).forEach { status ->
            val isSelected = status == selected || (selected == CouponStatus.EXPIRED && status == CouponStatus.USED)
            val count = if (status == CouponStatus.USED) {
                (counts[CouponStatus.USED] ?: 0) + (counts[CouponStatus.EXPIRED] ?: 0)
            } else {
                counts[status] ?: 0
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .background(
                        color = if (isSelected) Color.White.copy(alpha = 0.78f) else Color.Transparent,
                        shape = RoundedCornerShape(14.dp),
                    )
                    .clickable { onSelect(status) },
            ) {
                Row(
                    modifier = Modifier.padding(vertical = 10.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = status.label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (isSelected) MaterialTheme.colorScheme.onSurface
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "$count",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isSelected) StatusPalette.of(status) else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

@Composable
private fun FilterRow(
    platforms: List<String>,
    selectedPlatform: String?,
    sort: CouponSort,
    onSelectPlatform: (String?) -> Unit,
    onSelectSort: (CouponSort) -> Unit,
) {
    var sortMenuOpen by remember { mutableStateOf(false) }

    Row(verticalAlignment = Alignment.CenterVertically) {
        Row(
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(
                modifier = Modifier.glassPressFeedback { onSelectPlatform(null) },
                selected = selectedPlatform == null,
                onClick = { onSelectPlatform(null) },
                label = { Text("全部", style = MaterialTheme.typography.labelMedium) },
            )
            platforms.forEach { platform ->
                FilterChip(
                    modifier = Modifier.glassPressFeedback { onSelectPlatform(platform) },
                    selected = selectedPlatform == platform,
                    onClick = { onSelectPlatform(platform) },
                    label = {
                        Text(
                            text = platform,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                        )
                    },
                )
            }
        }

        Spacer(Modifier.width(8.dp))

        Box {
            Surface(
                shape = RoundedCornerShape(50),
                color = Color.White.copy(alpha = 0.62f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.9f)),
                modifier = Modifier.glassPressFeedback { sortMenuOpen = true },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Rounded.SwapVert,
                        contentDescription = "排序",
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = sort.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
            DropdownMenu(expanded = sortMenuOpen, onDismissRequest = { sortMenuOpen = false }) {
                CouponSort.entries.forEach { option ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = option.label,
                                color = if (option == sort) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurface,
                            )
                        },
                        onClick = {
                            onSelectSort(option)
                            sortMenuOpen = false
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun CouponCard(
    coupon: Coupon,
    onClick: () -> Unit,
    onMarkUsed: () -> Unit,
    onMarkExpired: () -> Unit,
    onRestore: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val status = coupon.statusEnum
    var menuOpen by remember { mutableStateOf(false) }
    val statusColor = StatusPalette.of(status)
    val panelColor = when (status) {
        CouponStatus.UNUSED -> Color(0xFFDDF1E7)
        else -> Color(0xFFEAF0EC)
    }
    val amountColor = when (status) {
        CouponStatus.UNUSED -> CouponRed
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val expiryColor = when {
        status == CouponStatus.EXPIRED -> MaterialTheme.colorScheme.error
        coupon.expireAt != null && DateUtils.daysLeft(coupon.expireAt) <= 2 -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .glassPressFeedback(onClick),
        shape = RoundedCornerShape(22.dp),
        color = Color.White.copy(alpha = 0.76f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.94f)),
    ) {
        Row(
            modifier = Modifier
                .height(IntrinsicSize.Min)
                .then(rememberGlassLight(statusColor))
        ) {
            Box(
                modifier = Modifier
                    .width(94.dp)
                    .fillMaxHeight()
                    .background(panelColor),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = "¥",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = amountColor.copy(alpha = 0.85f),
                            modifier = Modifier.padding(bottom = 3.dp),
                        )
                        Text(
                            text = DateUtils.money(coupon.amount),
                            fontSize = 27.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = amountColor,
                            maxLines = 1,
                        )
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = if (coupon.threshold > 0) "满${DateUtils.money(coupon.threshold)}可用" else "无门槛",
                        style = MaterialTheme.typography.labelSmall,
                        color = amountColor.copy(alpha = 0.7f),
                        maxLines = 1,
                    )
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 10.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PlatformBadge(coupon.platform)
                    Spacer(Modifier.width(6.dp))
                    StatusPill(status)
                    Spacer(Modifier.weight(1f))
                    Box {
                        IconButton(
                            onClick = { menuOpen = true },
                            modifier = Modifier.size(30.dp),
                        ) {
                            Icon(
                                Icons.Rounded.MoreVert,
                                contentDescription = "更多操作",
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            when (status) {
                                CouponStatus.UNUSED -> {
                                    DropdownMenuItem(text = { Text("标记为已使用") }, onClick = {
                                        menuOpen = false
                                        onMarkUsed()
                                    })
                                    DropdownMenuItem(text = { Text("标记为已过期") }, onClick = {
                                        menuOpen = false
                                        onMarkExpired()
                                    })
                                }
                                CouponStatus.USED -> {
                                    DropdownMenuItem(text = { Text("恢复为未使用") }, onClick = {
                                        menuOpen = false
                                        onRestore()
                                    })
                                    DropdownMenuItem(text = { Text("标记为已过期") }, onClick = {
                                        menuOpen = false
                                        onMarkExpired()
                                    })
                                }
                                CouponStatus.EXPIRED -> {
                                    DropdownMenuItem(text = { Text("恢复为未使用") }, onClick = {
                                        menuOpen = false
                                        onRestore()
                                    })
                                    DropdownMenuItem(text = { Text("标记为已使用") }, onClick = {
                                        menuOpen = false
                                        onMarkUsed()
                                    })
                                }
                            }
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text("编辑") },
                                leadingIcon = { Icon(Icons.Rounded.Edit, null, Modifier.size(18.dp)) },
                                onClick = {
                                    menuOpen = false
                                    onEdit()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("删除", color = MaterialTheme.colorScheme.error) },
                                leadingIcon = {
                                    Icon(
                                        Icons.Rounded.Delete,
                                        null,
                                        Modifier.size(18.dp),
                                        tint = MaterialTheme.colorScheme.error,
                                    )
                                },
                                onClick = {
                                    menuOpen = false
                                    onDelete()
                                },
                            )
                        }
                    }
                }

                Spacer(Modifier.height(2.dp))
                Text(
                    text = coupon.title.ifBlank { "优惠券" },
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(end = 4.dp),
                )
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Rounded.CalendarToday,
                        contentDescription = null,
                        modifier = Modifier.size(13.dp),
                        tint = expiryColor,
                    )
                    Spacer(Modifier.width(3.dp))
                    Text(
                        text = DateUtils.expiryLabel(coupon.expireAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = expiryColor,
                        maxLines = 1,
                    )
                    Spacer(Modifier.weight(1f))
                    when (status) {
                        CouponStatus.UNUSED -> TextButton(
                            onClick = onMarkUsed,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier.height(28.dp),
                        ) {
                            Icon(Icons.Rounded.Check, null, Modifier.size(14.dp))
                            Spacer(Modifier.width(2.dp))
                            Text("标记已用", style = MaterialTheme.typography.labelSmall)
                        }
                        CouponStatus.USED -> Text(
                            text = coupon.usedAt?.let { "${DateUtils.formatDate(it)} 已用" } ?: "已使用",
                            style = MaterialTheme.typography.labelSmall,
                            color = statusColor,
                        )
                        CouponStatus.EXPIRED -> Text(
                            text = "已过期",
                            style = MaterialTheme.typography.labelSmall,
                            color = statusColor,
                        )
                    }
                }
            }
        }
    }
}
