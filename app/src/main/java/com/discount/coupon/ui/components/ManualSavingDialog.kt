package com.discount.coupon.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.discount.coupon.data.ManualSaving

/**
 * Records one hand-entered saving. The selected source is stored in the
 * existing note field, so no database migration is needed.
 */
@Composable
fun ManualSavingDialog(
    onDismiss: () -> Unit,
    onConfirm: (amount: Double, note: String) -> Unit,
    initialSaving: ManualSaving? = null,
) {
    val categories = listOf("银行立减金", "支付宝立减金", "微信立减金", "京东立减金", "活动收入", "自定义")
    val banks = listOf(
        "工商银行", "农业银行", "中国银行", "建设银行", "交通银行",
        "邮储银行", "招商银行", "浦发银行", "兴业银行",
    )

    val initialNote = initialSaving?.note.orEmpty()
    val initialCategory = when {
        initialNote.startsWith("银行立减金") -> "银行立减金"
        initialNote == "支付宝立减金" -> "支付宝立减金"
        initialNote == "微信立减金" -> "微信立减金"
        initialNote == "京东立减金" -> "京东立减金"
        initialNote == "活动收入" -> "活动收入"
        initialNote.startsWith("自定义 · ") -> "自定义"
        else -> categories.first()
    }
    var amountText by remember(initialSaving?.id) { mutableStateOf(initialSaving?.amount?.let { String.format(java.util.Locale.US, "%.2f", it) } ?: "") }
    var category by remember(initialSaving?.id) { mutableStateOf(initialCategory) }
    var bank by remember(initialSaving?.id) { mutableStateOf(banks.firstOrNull { initialNote.contains(it) } ?: banks.first()) }
    var icbcRewardType by remember(initialSaving?.id) { mutableStateOf(if (initialNote.contains("i豆")) "i豆" else "立减金") }
    var bankMenuExpanded by remember { mutableStateOf(false) }
    var customNote by remember(initialSaving?.id) { mutableStateOf(initialNote.removePrefix("自定义 · ").takeIf { initialCategory == "自定义" }.orEmpty()) }
    var error by remember { mutableStateOf<String?>(null) }

    val resolvedNote = when (category) {
        "银行立减金" -> if (bank == "工商银行") "$category · $bank · $icbcRewardType" else "$category · $bank"
        "自定义" -> "自定义 · ${customNote.trim()}"
        else -> category
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initialSaving == null) "手动补录" else "修改补录记录") },
        text = {
            Column {
                Text(
                    text = "没有对应优惠券、但确实省下的钱，可以在这里单笔加进累计已省。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(14.dp))
                OutlinedTextField(
                    value = amountText,
                    onValueChange = {
                        amountText = it
                        error = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("金额") },
                    prefix = { Text("¥") },
                    placeholder = { Text("0.00") },
                    singleLine = true,
                    isError = error != null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                Spacer(Modifier.height(14.dp))
                Text("备注类型", style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    categories.take(2).forEach { option ->
                        FilterChip(
                            selected = category == option,
                            onClick = { category = option; error = null },
                            label = { Text(option) },
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    categories.drop(2).take(2).forEach { option ->
                        FilterChip(
                            selected = category == option,
                            onClick = { category = option; error = null },
                            label = { Text(option) },
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    categories.drop(4).forEach { option ->
                        FilterChip(
                            selected = category == option,
                            onClick = { category = option; error = null },
                            label = { Text(if (option == "自定义") "自定义备注" else option) },
                        )
                    }
                }

                if (category == "银行立减金") {
                    Spacer(Modifier.height(8.dp))
                    Text("选择银行", style = MaterialTheme.typography.labelMedium)
                    androidx.compose.foundation.layout.Box {
                        TextButton(onClick = { bankMenuExpanded = true }) {
                            Text("$bank  ▾")
                        }
                        DropdownMenu(
                            expanded = bankMenuExpanded,
                            onDismissRequest = { bankMenuExpanded = false },
                        ) {
                            banks.forEach { option ->
                                DropdownMenuItem(
                                    text = { Text(option) },
                                    onClick = {
                                        bank = option
                                        bankMenuExpanded = false
                                    },
                                )
                            }
                        }
                    }
                    if (bank == "工商银行") {
                        Spacer(Modifier.height(6.dp))
                        Text("工商银行类型", style = MaterialTheme.typography.labelMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("i豆", "立减金").forEach { option ->
                                FilterChip(selected = icbcRewardType == option, onClick = { icbcRewardType = option }, label = { Text(option) })
                            }
                        }
                    }
                }

                if (category == "自定义") {
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = customNote,
                        onValueChange = { customNote = it.take(60); error = null },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("自定义备注") },
                        placeholder = { Text("例如：商场活动返现") },
                        singleLine = true,
                        isError = error != null,
                    )
                } else {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "记录备注：$resolvedNote",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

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
        confirmButton = {
            TextButton(
                onClick = {
                    val value = amountText.trim().toDoubleOrNull()
                    when {
                        value == null || value <= 0 -> error = "请输入大于 0 的金额"
                        value > 1_000_000 -> error = "单笔金额不能超过 100 万"
                        category == "自定义" && customNote.isBlank() -> error = "请输入自定义备注"
                        else -> {
                            onConfirm(Math.round(value * 100.0) / 100.0, resolvedNote)
                            onDismiss()
                        }
                    }
                }
            ) {
                Text(if (initialSaving == null) "加入累计已省" else "保存修改")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}
