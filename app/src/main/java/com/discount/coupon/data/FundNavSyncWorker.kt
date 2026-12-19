package com.discount.coupon.data

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.discount.coupon.DiscountApp
import com.discount.coupon.ui.builtInFunds
import java.util.concurrent.TimeUnit

class FundNavSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as DiscountApp
        val dao = app.container.database.fundNavDao()
        val client = TiantianFundClient()
        val codes = (builtInFunds.map { it.code } + dao.investedCodes()).distinct()
        var failures = 0
        codes.forEach { code ->
            try { dao.upsertAll(client.history(code, 120)) } catch (_: Exception) { failures++ }
        }
        return if (failures == 0) Result.success() else if (runAttemptCount < 3) Result.retry() else Result.success()
    }

    companion object {
        const val UNIQUE_WORK = "fund-nav-daily-sync"
        fun schedule(context: Context) {
            val constraints = androidx.work.Constraints.Builder()
                .setRequiredNetworkType(androidx.work.NetworkType.CONNECTED)
                .build()
            val request = androidx.work.PeriodicWorkRequestBuilder<FundNavSyncWorker>(24, TimeUnit.HOURS)
                .setConstraints(constraints)
                .setInitialDelay(2, TimeUnit.HOURS)
                .setBackoffCriteria(androidx.work.BackoffPolicy.EXPONENTIAL, 30, TimeUnit.MINUTES)
                .build()
            androidx.work.WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE_WORK, androidx.work.ExistingPeriodicWorkPolicy.UPDATE, request
            )
        }
        fun refreshNow(context: Context) {
            val request = androidx.work.OneTimeWorkRequestBuilder<FundNavSyncWorker>().build()
            androidx.work.WorkManager.getInstance(context).enqueue(request)
        }
    }
}
