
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
        val investmentDao = app.container.database.fundInvestmentDao()
        val dividendDao = app.container.database.fundDividendDao()

        // 同步当前支持基金的完整历史净值，供成立以来及多年区间回溯使用。
        // 不再从历史投资记录中自动添加已停用的基金
        val codes = builtInFunds.map { it.code }.distinct()

        var updatedCount = 0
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

                // Only confirm against the effective NAV date. Never substitute the next
                // trading day's NAV for a weekday whose T-day NAV has not been published.
                investmentDao.getPendingPricing()
                    .filter { it.code == code }
                    .forEach { item ->
                        val effectiveDate = runCatching {
                            FundTradeDate.effectiveNavDate(item.tradeDate ?: return@forEach)
                        }.getOrNull() ?: return@forEach
                        val matchedNav = rows.firstOrNull { it.navDate == effectiveDate }
                            ?: if (FundTradeDate.isWeekend(effectiveDate)) {
                                rows.firstOrNull { it.navDate > effectiveDate }
                            } else {
                                null
                            }
                        if (matchedNav != null) {
                            val shares = (item.amount - item.fee.coerceAtLeast(0.0)) / matchedNav.unitNav
                            if (shares > 0.0 && shares.isFinite()) {
                                investmentDao.updatePricing(
                                    item.id,
                                    matchedNav.unitNav,
                                    matchedNav.navDate,
                                    shares
                                )
                            }
                        }
                    }

                // 新净值确认后重新核算待核验分红，确保登记日持仓使用已确认份额。
                val holdings = investmentDao.getAllForCode(code)
                dividendDao.getAllForCode(code)
                    .filter { it.status == "PENDING" || it.status == "REVIEW_REQUIRED" }
                    .forEach { event ->
                        val unverifiable = holdings.any { holding ->
                            holding.navDate.isNullOrBlank() ||
                                holding.shares == null ||
                                !holding.shares.isFinite() ||
                                holding.shares <= 0.0
                        }
                        if (unverifiable) {
                            dividendDao.markReviewRequired(event.id)
                        } else {
                            val eligibleShares = holdings
                                .filter { it.navDate!! <= event.recordDate }
                                .sumOf { it.shares!! }
                            dividendDao.updateEntitlement(
                                event.id,
                                eligibleShares,
                                (eligibleShares * event.amountPerShare * 100.0).toLong() / 100.0
                            )
                        }
                    }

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
            .putString("failed_codes", failedCodes.joinToString(","))
            .putString(
                "error_message",
                errorMessages.joinToString("\n").take(3000)
            )
            .putInt("total_codes", codes.size)
            .build()

        return when {
            failedCodes.isEmpty() -> {
                Log.i("FundNavSync", "全部同步成功，共 $updatedCount 条")
                Result.success(output)
            }

            runAttemptCount < 2 -> {
                Log.w(
                    "FundNavSync",
                    "部分基金同步失败，准备重试：${failedCodes.joinToString(",")}"
                )
                Result.retry()
            }

            else -> {
                Log.e(
                    "FundNavSync",
                    "同步最终失败：${errorMessages.joinToString("; ")}"
                )
                Result.failure(output)
            }
        }
    }

    companion object {
        const val UNIQUE_WORK = "fund-nav-daily-sync"

        fun schedule(context: Context) {
            val constraints = androidx.work.Constraints.Builder()
                .setRequiredNetworkType(androidx.work.NetworkType.CONNECTED)
                .build()

            val request =
                androidx.work.PeriodicWorkRequestBuilder<FundNavSyncWorker>(
                    24,
                    TimeUnit.HOURS
                )
                    .setConstraints(constraints)
                    .setInitialDelay(2, TimeUnit.HOURS)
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
                .enqueue(request)
        }
    }
}
