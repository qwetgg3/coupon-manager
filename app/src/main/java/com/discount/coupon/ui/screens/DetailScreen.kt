package com.discount.coupon.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.discount.coupon.data.Coupon
import com.discount.coupon.data.CouponStatus
import com.discount.coupon.ui.AppViewModel
import com.discount.coupon.ui.components.ConfirmDialog
import com.discount.coupon.ui.components.FullScreenImageDialog
import com.discount.coupon.ui.components.ImageMissingPlaceholder
import com.discount.coupon.ui.components.InfoRow
import com.discount.coupon.ui.components.PlatformBadge
import com.discount.coupon.ui.components.ScreenTopBar
import com.discount.coupon.ui.components.SectionCard
import com.discount.coupon.ui.components.StatusPill
import com.discount.coupon.util.DateUtils
import java.io.File

@Composable
fun DetailScreen(
    vm: AppViewModel,
    couponId: Long,
    onBack: () -> Unit,
    onEdit: (Coupon) -> Unit,
) {
    val coupons by vm.coupons.collectAsStateWithLifecycle()
    val coupon = remember(coupons, couponId) { coupons.firstOrNull { it.id == couponId } }

    val snackbarHostState = remember { SnackbarHostState() }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showImage by remember { mutableStateOf(false) }

    LaunchedEffect(vm.message) {
        val message = vm.message
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            vm.consumeMessage()
        }
    }

    if (coupon == null) {
        Scaffold(
            topBar = { ScreenTopBar(title = "优惠券详情", onBack = onBack) },
            containerColor = MaterialTheme.colorScheme.background,
        ) { padding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .liquidGlassBackdrop()
                    .padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.Rounded.Warning,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(36.dp),
                    )
                    Spacer(Modifier.height(10.dp))
                    Text("优惠券不存在或已被删除", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(14.dp))
                    Button(onClick = onBack) { Text("返回") }
                }
            }
        }
        return
    }

    val imageFile = coupon.imagePath?.let { File(it) }?.takeIf { it.exists() }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            ScreenTopBar(
                title = "优惠券详情",
                onBack = onBack,
                actions = {
                    IconButton(onClick = { onEdit(coupon) }) {
                        Icon(Icons.Rounded.Edit, contentDescription = "编辑")
                    }
                    IconButton(onClick = { showDeleteConfirm = true }) {
                        Icon(
                            Icons.Rounded.Delete,
                            contentDescription = "删除",
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .liquidGlassBackdrop()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(top = 4.dp, bottom = 28.dp),
        ) {
            if (imageFile != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(250.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(Color(0xFF14100E))
                        .clickable { showImage = true },
                ) {
                    AsyncImage(
                        model = imageFile,
                        contentDescription = "优惠券原图",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                    Surface(
                        color = Color.Black.copy(alpha = 0.55f),
                        contentColor = Color.White,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.Image, null, Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("查看原图", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            } else {
                ImageMissingPlaceholder(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(150.dp)
                        .clip(RoundedCornerShape(22.dp)),
                )
            }

            Spacer(Modifier.height(14.dp))

            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PlatformBadge(coupon.platform)
                        Spacer(Modifier.width(6.dp))
                        StatusPill(coupon.statusEnum)
                        Spacer(Modifier.weight(1f))
                        if (coupon.statusEnum == CouponStatus.UNUSED && coupon.expireAt != null) {
                            val days = DateUtils.daysLeft(coupon.expireAt)
                            if (days <= 3) {
                                Text(
                                    text = if (days < 0) "已过期" else if (days == 0L) "今天到期" else "剩 $days 天",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = coupon.title.ifBlank { "优惠券" },
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = "¥",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(bottom = 4.dp),
                        )
                        Spacer(Modifier.width(2.dp))
                        Text(
                            text = DateUtils.money(coupon.amount),
                            fontSize = 40.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (coupon.threshold > 0) "满 ${DateUtils.money(coupon.threshold)} 元可用" else "无门槛使用",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 8.dp),
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            SectionCard {
                Text("使用信息", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                Spacer(Modifier.height(6.dp))
                InfoRow("使用门槛", if (coupon.threshold > 0) "满 ¥${DateUtils.money(coupon.threshold)} 可用" else "无门槛")
                InfoRow(
                    "有效期",
                    coupon.expireAt?.let {
                        "${DateUtils.formatDate(it)}（${DateUtils.expiryLabel(it)}）"
                    } ?: "长期有效",
                )
                InfoRow("创建时间", DateUtils.formatDateTime(coupon.createdAt))
                coupon.usedAt?.let { InfoRow("使用时间", DateUtils.formatDateTime(it)) }
                if (coupon.note.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "备注",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(coupon.note, style = MaterialTheme.typography.bodyMedium)
                }
            }

            if (coupon.ocrText.isNotBlank()) {
                Spacer(Modifier.height(14.dp))
                SectionCard {
                    Text("识别文字", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = coupon.ocrText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 6,
                    )
                }
            }

            Spacer(Modifier.height(18.dp))

            when (coupon.statusEnum) {
                CouponStatus.UNUSED -> {
                    Button(
                        onClick = { vm.markUsed(coupon) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Text("标记为已使用", style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = { vm.markExpired(coupon) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Text("标记为已过期")
                    }
                }
                CouponStatus.USED -> {
                    Button(
                        onClick = { vm.restore(coupon) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Text("恢复为未使用")
                    }
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = { vm.markExpired(coupon) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Text("标记为已过期")
                    }
                }
                CouponStatus.EXPIRED -> {
                    Button(
                        onClick = { vm.restore(coupon) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Text("恢复为未使用")
                    }
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = { vm.markUsed(coupon) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Text("标记为已使用")
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            TextButton(
                onClick = { showDeleteConfirm = true },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("删除这张优惠券", color = MaterialTheme.colorScheme.error)
            }

            Spacer(Modifier.height(6.dp))
            Text(
                text = "所有数据仅保存在本机",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    if (showImage && imageFile != null) {
        FullScreenImageDialog(path = imageFile.absolutePath, onDismiss = { showImage = false })
    }

    if (showDeleteConfirm) {
        ConfirmDialog(
            title = "删除优惠券",
            message = "删除后无法恢复，确定要删除这张优惠券吗？",
            confirmText = "删除",
            destructive = true,
            onConfirm = {
                vm.delete(coupon)
                onBack()
            },
            onDismiss = { showDeleteConfirm = false },
        )
    }
}
