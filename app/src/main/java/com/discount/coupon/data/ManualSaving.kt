package com.discount.coupon.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * A manually recorded addition to the "累计已省" total.
 *
 * Used when a saving happens without a coupon in the library (e.g. a cash
 * discount at checkout). Every record stays visible and can be deleted, so the
 * hand-entered amount never gets silently lost inside the total.
 */
@Entity(tableName = "manual_savings")
data class ManualSaving(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val amount: Double = 0.0,
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis(),
)
