package com.discount.coupon.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.discount.coupon.MainActivity
import com.discount.coupon.DiscountApp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.TimeUnit

/**
 * 每天检查未使用优惠券，在到期前 3、2、1 天各提醒一次。
 * 发送记录包含到期时间，修改有效期后会自动开启新一轮提醒。
 */
class ExpiryReminderWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? DiscountApp ?: return Result.failure()
        return runCatching {
            createNotificationChannel(applicationContext)

            val today = LocalDate.now()
            val preferences = applicationContext.getSharedPreferences(
                PREFS_NAME,
                Context.MODE_PRIVATE,
            )
            val coupons = app.container.database.couponDao().getAll()

            coupons.asSequence()
                .filter { it.status == CouponStatus.UNUSED.name && it.expireAt != null }
                .forEach { coupon ->
                    val expiryDate = Instant.ofEpochMilli(coupon.expireAt!!)
                        .atZone(ZoneId.systemDefault())
                        .toLocalDate()
                    val daysLeft = java.time.temporal.ChronoUnit.DAYS
                        .between(today, expiryDate)
                        .toInt()

                    if (daysLeft in REMINDER_DAYS) {
                        val marker = "coupon_${coupon.id}_${coupon.expireAt}_$daysLeft"
                        if (!preferences.getBoolean(marker, false)) {
                            if (postReminder(coupon.id, coupon.title, coupon.platform, daysLeft)) {
                                preferences.edit().putBoolean(marker, true).apply()
                            }
                        }
                    }
                }
            Result.success()
        }.getOrElse {
            Result.retry()
        }
    }

    private fun postReminder(
        couponId: Long,
        title: String,
        platform: String,
        daysLeft: Int,
    ): Boolean {
        if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS,
            ) != PackageManager.PERMISSION_GRANTED
        ) return false

        val contentTitle = title.ifBlank { platform.ifBlank { "优惠券" } }
        val text = when (daysLeft) {
            1 -> "明天到期，记得及时使用"
            else -> "还有 $daysLeft 天到期，记得及时使用"
        }

        val openIntent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_COUPON_ID, couponId)
        }
        val pendingIntent = PendingIntent.getActivity(
            applicationContext,
            (couponId.hashCode() * 31) + daysLeft,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(
            applicationContext,
            CHANNEL_ID,
        )
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(contentTitle)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText("$contentTitle：$text"))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        NotificationManagerCompat.from(applicationContext).notify(
            (couponId.hashCode() * 31) + daysLeft,
            notification,
        )
        return true
    }

    private fun createNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                CHANNEL_ID,
                "优惠券到期提醒",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "在优惠券到期前 3 天、2 天和 1 天提醒"
            }
            manager.createNotificationChannel(channel)
        }
    }

    companion object {
        const val UNIQUE_WORK = "coupon-expiry-reminders"
        private const val CHANNEL_ID = "coupon_expiry_reminders"
        private const val PREFS_NAME = "coupon_expiry_reminder_history"
        private val REMINDER_DAYS = setOf(3, 2, 1)

        fun schedule(context: Context) {
            val now = java.time.ZonedDateTime.now()
            var nextRun = now.toLocalDate().atTime(9, 0).atZone(now.zone)
            if (!nextRun.isAfter(now)) nextRun = nextRun.plusDays(1)

            val request = PeriodicWorkRequestBuilder<ExpiryReminderWorker>(
                24,
                TimeUnit.HOURS,
            )
                .setInitialDelay(
                    java.time.Duration.between(now, nextRun).toMillis(),
                    TimeUnit.MILLISECONDS,
                )
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE_WORK,
                ExistingPeriodicWorkPolicy.KEEP,
                request,
            )
        }
    }
}
