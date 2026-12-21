
package com.discount.coupon.data

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.Data
import com.discount.coupon.DiscountApp
import com.discount.coupon.ui.builtInFunds
import java.util.concurrent.TimeUnit

class FundNavSyncWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as DiscountApp
        val dao = app.container.database.fundNavDao()
        val client = TiantianFundClient()

        // 同步内置基金，以及用户实际有投资流水的全部基金。
        // 历史补录基金不能因为不在内置展示列表中而漏掉净值回溯。
        val codes = (builtInFunds.map { it.code } + dao.investedCodes())
            .filter { it.matches(Regex("\\d{6}")) }
            .distinct()

        var updatedCount = 0
        var dividendCount = 0
        var waitingForNav = 0
        val failedCodes = mutableListOf<String>()
        val errorMessages = mutableListOf<String>()

        if (codes.isEmpty()) {
            return Result.failure(
                Data.Builder()
                    .putString("error_message", "没有找到需要同步的基金代码")
                    .build()
            )
        }

        for (code in codes) {
            try {
                val rows = client.history(code, Int.MAX_VALUE)

                if (rows.isEmpty()) {
                    throw IllegalStateException("接口没有返回净值数据")
                }

                dao.upsertAll(rows)
                updatedCount += rows.size

                // Full-history backfill: importing an old position also discovers all past dividend events.
                val dividendEvents = client.dividendHistory(code)
                for (event in dividendEvents) {
                    app.container.repository.registerFundDividend(
                        code = code,
                        recordDate = event.recordDate,
                        exDate = event.exDate,
                        amountPerShare = event.amountPerShare,
                        source = "Eastmoney/F10-auto"
                    )
                    dividendCount++
                }

                // 每次刷新都重新识别已公布净值；净值出现后立即完成申购计价并生成份额。
                // 对于当天尚未公布的净值保持等待，不使用未来净值或静态节假日表。
                val todayChina = java.time.LocalDate.now(
                    java.time.ZoneId.of("Asia/Shanghai")
                ).toString()
                waitingForNav += app.container.repository.pricePendingFundInvestments(code, rows, todayChina)

                Log.i(
                    "FundNavSync",
                    "$code 同步成功，获取 ${rows.size} 条净值"
                )
            } catch (e: Exception) {
                failedCodes.add(code)
                errorMessages.add("$code：${e.message ?: "未知错误"}")

                Log.e(
                    "FundNavSync",
                    "$code 同步失败",
                    e
                )
            }
        }

        val output = Data.Builder()
            .putInt("updated_count", updatedCount)
            .putInt("dividend_events_synced", dividendCount)
            .putString("failed_codes", failedCodes.joinToString(","))
            .putString(
                "error_message",
                errorMessages.joinToString("\n").take(3000)
            )
            .putInt("total_codes", codes.size)
            .putInt("waiting_for_nav", waitingForNav)
            .build()

        return when {
            failedCodes.isNotEmpty() && runAttemptCount < 2 -> {
                Log.w(
                    "FundNavSync",
                    "部分基金同步失败，准备重试：${failedCodes.joinToString(",")}"
                )
                Result.retry()
            }

            failedCodes.isNotEmpty() -> {
                Log.e(
                    "FundNavSync",
                    "同步最终失败：${errorMessages.joinToString("; ")}"
                )
                Result.failure(output)
            }

            waitingForNav > 0 -> {
                Log.i("FundNavSync", "仍有 $waitingForNav 笔申购等待目标净值公布，稍后自动重试")
                Result.retry()
            }

            else -> {
                Log.i("FundNavSync", "全部同步成功，共 $updatedCount 条")
                Result.success(output)
            }
        }
    }

    companion object {
        const val UNIQUE_WORK = "fund-nav-daily-sync"
        const val UNIQUE_REFRESH_WORK = "fund-nav-manual-refresh"

        fun schedule(context: Context) {
            val constraints = androidx.work.Constraints.Builder()
                .setRequiredNetworkType(androidx.work.NetworkType.CONNECTED)
                .build()

            val zone = java.time.ZoneId.of("Asia/Shanghai")
            val now = java.time.ZonedDateTime.now(zone)
            var nextCheck = now.toLocalDate().atTime(21, 10).atZone(zone)
            if (!nextCheck.isAfter(now)) nextCheck = nextCheck.plusDays(1)
            val initialDelayMillis = java.time.Duration.between(now, nextCheck).toMillis()

            val request =
                androidx.work.PeriodicWorkRequestBuilder<FundNavSyncWorker>(
                    24,
                    TimeUnit.HOURS
                )
                    .setConstraints(constraints)
                    .setInitialDelay(initialDelayMillis, TimeUnit.MILLISECONDS)
                    .setBackoffCriteria(
                        androidx.work.BackoffPolicy.EXPONENTIAL,
                        30,
                        TimeUnit.MINUTES
                    )
                    .build()

            androidx.work.WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork(
                    UNIQUE_WORK,
                    androidx.work.ExistingPeriodicWorkPolicy.UPDATE,
                    request
                )
        }

        fun refreshNow(context: Context) {
            val request =
                androidx.work.OneTimeWorkRequestBuilder<FundNavSyncWorker>()
                    .build()

            androidx.work.WorkManager.getInstance(context)
                .enqueueUniqueWork(
                    UNIQUE_REFRESH_WORK,
                    androidx.work.ExistingWorkPolicy.KEEP,
                    request
                )
        }
    }
}
