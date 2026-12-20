package com.discount.coupon.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.discount.coupon.data.CouponStatus
import com.discount.coupon.ui.AddViewModel
import com.discount.coupon.ui.RecognitionPhase
import com.discount.coupon.ui.components.ScreenTopBar
import com.discount.coupon.ui.components.SectionCard
import com.discount.coupon.ui.components.dashedBorder
import com.discount.coupon.util.DateUtils
import com.discount.coupon.util.ImageStore
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddScreen(
    couponId: Long?,
    onBack: () -> Unit,
    onSaved: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val vm: AddViewModel = viewModel()
    val context = LocalContext.current

    LaunchedEffect(couponId) {
        if (couponId != null) vm.loadById(couponId)
    }

    var pendingCameraPath by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showOcr by remember { mutableStateOf(false) }

    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        val path = pendingCameraPath
        pendingCameraPath = null
        if (success && path != null) {
            vm.onCameraCaptured(path)
        } else if (path != null) {
            File(path).delete()
        }
    }

    val pickMedia = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.onGalleryPicked(uri)
    }

    fun openCamera() {
        try {
            val file = ImageStore.newCameraFile(context)
            pendingCameraPath = file.absolutePath
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file,
            )
            takePicture.launch(uri)
        } catch (t: Throwable) {
            pendingCameraPath?.let { File(it).delete() }
            pendingCameraPath = null
            notice = "无法打开相机：${t.message ?: "请改用相册"} "
        }
    }

    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            openCamera()
        } else {
            notice = "未获得相机权限，可以从相册选择图片"
        }
    }

    fun requestCamera() {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) openCamera() else cameraPermission.launch(Manifest.permission.CAMERA)
    }

    fun pickFromGallery() {
        pickMedia.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            ScreenTopBar(
                title = if (couponId == null) "添加优惠券" else "编辑优惠券",
                onBack = onBack,
                actions = {
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Rounded.Settings, contentDescription = "设置")
                    }
                },
            )
        },
        bottomBar = {
            SaveBar(
                saving = vm.saving,
                error = vm.error,
                onSave = { vm.save(onSaved) },
            )
        },
    ) { innerPadding ->
        if (vm.loading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .liquidGlassBackdrop()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .liquidGlassBackdrop()
                    .padding(innerPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp)
                    .padding(top = 4.dp, bottom = 24.dp),
            ) {
                ImageSection(
                    imagePath = vm.imagePath,
                    importing = vm.importing,
                    onCamera = { requestCamera() },
                    onGallery = { pickFromGallery() },
                )

                notice?.let { message ->
                    Spacer(Modifier.height(10.dp))
                    Banner(
                        text = message,
                        container = MaterialTheme.colorScheme.secondaryContainer,
                        content = MaterialTheme.colorScheme.onSecondaryContainer,
                        icon = Icons.Rounded.Info,
                        onClose = { notice = null },
                    )
                }

                RecognitionStatus(
                    importing = vm.importing,
                    phase = vm.phase,
                    sourceLabel = vm.sourceLabel,
                    error = vm.error,
                    onRetry = { vm.retryAi() },
                )

                if (vm.phase == RecognitionPhase.IDLE || vm.phase == RecognitionPhase.DONE) {
                    Spacer(Modifier.height(14.dp))
                    SectionCard {
                        Text(
                            text = "优惠券信息",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "识别结果仅供核对，保存前可以随意修改",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(14.dp))

                        OutlinedTextField(
                            value = vm.platform,
                            onValueChange = { vm.platform = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("平台 / 商家") },
                            placeholder = { Text("如：美团、京东、肯德基") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                        )

                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            listOf("美团", "饿了么", "京东", "淘宝", "拼多多", "肯德基", "瑞幸", "滴滴").forEach { name ->
                                AssistChip(
                                    onClick = { vm.platform = name },
                                    label = { Text(name, style = MaterialTheme.typography.labelSmall) },
                                )
                            }
                        }

                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = vm.amountText,
                                onValueChange = { vm.amountText = it },
                                modifier = Modifier.weight(1f),
                                label = { Text("优惠金额") },
                                placeholder = { Text("0") },
                                suffix = { Text("元") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                shape = RoundedCornerShape(14.dp),
                            )
                            OutlinedTextField(
                                value = vm.thresholdText,
                                onValueChange = { vm.thresholdText = it },
                                modifier = Modifier.weight(1f),
                                label = { Text("使用门槛") },
                                placeholder = { Text("0") },
                                suffix = { Text("元") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                shape = RoundedCornerShape(14.dp),
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "使用门槛填 0 表示无门槛；满 100 减 30 时门槛填 100、优惠金额填 30",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )

                        Spacer(Modifier.height(12.dp))
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color.Transparent,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showDatePicker = true },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    Icons.Rounded.CalendarToday,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "有效期至",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        text = vm.expireAt?.let { DateUtils.formatDate(it) } ?: "长期有效",
                                        style = MaterialTheme.typography.bodyLarge,
                                    )
                                }
                                if (vm.expireAt != null) {
                                    IconButton(
                                        onClick = { vm.expireAt = null },
                                        modifier = Modifier.size(28.dp),
                                    ) {
                                        Icon(
                                            Icons.Rounded.Close,
                                            contentDescription = "清除有效期",
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = "状态",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CouponStatus.entries.forEach { status ->
                                FilterChip(
                                    selected = vm.status == status,
                                    onClick = { vm.status = status },
                                    label = { Text(status.label, style = MaterialTheme.typography.labelMedium) },
                                )
                            }
                        }

                        Spacer(Modifier.height(12.dp))
                        OutlinedTextField(
                            value = vm.title,
                            onValueChange = { vm.title = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("标题（可选）") },
                            placeholder = { Text("如：外卖满 30 减 10") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                        )

                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = vm.note,
                            onValueChange = { vm.note = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("备注（可选）") },
                            placeholder = { Text("使用限制、适用门店等") },
                            minLines = 2,
                            shape = RoundedCornerShape(14.dp),
                        )
                    }

                    if (vm.ocrText.isNotBlank()) {
                        Spacer(Modifier.height(14.dp))
                        OcrSection(
                            text = vm.ocrText,
                            expanded = showOcr,
                            onToggle = { showOcr = !showOcr },
                        )
                    }
                }
            }
        }
    }

    if (showDatePicker) {
        val initialDate = vm.expireAt?.let { DateUtils.toLocalDate(it) } ?: LocalDate.now()
        val state = rememberDatePickerState(
            initialSelectedDateMillis = initialDate.toEpochDay() * 86_400_000L,
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    val millis = state.selectedDateMillis
                    if (millis != null) {
                        val date = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                        vm.expireAt = DateUtils.endOfDay(date)
                    }
                    showDatePicker = false
                }) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("取消") }
            },
        ) {
            DatePicker(state = state)
        }
    }
}

@Composable
private fun ImageSection(
    imagePath: String?,
    importing: Boolean,
    onCamera: () -> Unit,
    onGallery: () -> Unit,
) {
    if (imagePath != null) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color.Black),
            ) {
                AsyncImage(
                    model = File(imagePath),
                    contentDescription = "优惠券图片",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
                if (importing) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.45f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(color = Color.White)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = onCamera, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Rounded.CameraAlt, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("重新拍照")
                }
                OutlinedButton(onClick = onGallery, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Rounded.PhotoLibrary, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("更换图片")
                }
            }
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .dashedBorder(MaterialTheme.colorScheme.outline, 22.dp)
                .padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
            ) {
                Icon(
                    Icons.Rounded.PhotoLibrary,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .padding(14.dp)
                        .size(28.dp),
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = "拍照识别优惠券",
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "自动识别金额、门槛、平台与有效期",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = onCamera,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(Icons.Rounded.CameraAlt, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("拍照")
                }
                OutlinedButton(
                    onClick = onGallery,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(Icons.Rounded.PhotoLibrary, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("相册")
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = "也可以跳过识别，直接填写下方信息",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun RecognitionStatus(
    importing: Boolean,
    phase: RecognitionPhase,
    sourceLabel: String,
    error: String?,
    onRetry: () -> Unit,
) {
    if (importing) {
        Banner(
            text = "正在处理图片…",
            container = MaterialTheme.colorScheme.surfaceVariant,
            content = MaterialTheme.colorScheme.onSurfaceVariant,
            loading = true,
        )
        return
    }
    when (phase) {
        RecognitionPhase.OCR -> {
            Banner(
                text = "正在本地识别图片文字…",
                container = MaterialTheme.colorScheme.surfaceVariant,
                content = MaterialTheme.colorScheme.onSurfaceVariant,
                loading = true,
            )
        }
        RecognitionPhase.AI -> {
            Banner(
                text = "DeepSeek 正在提取优惠信息…\n仅发送识别文字，图片不会上传",
                container = MaterialTheme.colorScheme.surfaceVariant,
                content = MaterialTheme.colorScheme.onSurfaceVariant,
                loading = true,
            )
        }
        else -> {
            if (sourceLabel.isNotBlank()) {
                Banner(
                    text = "识别来源：$sourceLabel",
                    container = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                    content = MaterialTheme.colorScheme.primary,
                    icon = Icons.Rounded.Info,
                )
            }
            if (error != null) {
                Spacer(Modifier.height(8.dp))
                Banner(
                    text = error,
                    container = MaterialTheme.colorScheme.secondaryContainer,
                    content = MaterialTheme.colorScheme.onSecondaryContainer,
                    icon = Icons.Rounded.Warning,
                )
            }
            if (sourceLabel == "本地规则提取") {
                TextButton(onClick = onRetry) {
                    Icon(Icons.Rounded.Refresh, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("重试 DeepSeek 识别", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
private fun Banner(
    text: String,
    container: Color,
    content: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    loading: Boolean = false,
    onClose: (() -> Unit)? = null,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = container,
        contentColor = content,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            when {
                loading -> CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = content,
                )
                icon != null -> Icon(icon, null, Modifier.size(18.dp))
            }
            if (loading || icon != null) Spacer(Modifier.width(10.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f),
            )
            if (onClose != null) {
                IconButton(onClick = onClose, modifier = Modifier.size(24.dp)) {
                    Icon(Icons.Rounded.Close, "关闭", Modifier.size(16.dp))
                }
            }
        }
    }
}

@Composable
private fun OcrSection(text: String, expanded: Boolean, onToggle: () -> Unit) {
    SectionCard {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggle),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "识别到的原始文字",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            Icon(
                imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = if (expanded) "收起" else "展开",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = if (expanded) "" else "点击展开查看 OCR 结果，共 ${text.length} 字",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (expanded) {
            Spacer(Modifier.height(8.dp))
            HorizontalDivider()
            Spacer(Modifier.height(8.dp))
            SelectionContainer {
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

@Composable
private fun SaveBar(saving: Boolean, error: String?, onSave: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 12.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp, vertical = 10.dp),
        ) {
            if (error != null) {
                Text(
                    text = error,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(bottom = 6.dp),
                )
            }
            Button(
                onClick = onSave,
                enabled = !saving,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(16.dp),
            ) {
                if (saving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                } else {
                    Text("保存优惠券", style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}
