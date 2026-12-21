package com.discount.coupon

import android.app.Application
import android.content.Context
import com.discount.coupon.ai.DeepSeekClient
import com.discount.coupon.data.AppDatabase
import com.discount.coupon.data.CouponRepository
import com.discount.coupon.data.ExpiryReminderWorker
import com.discount.coupon.data.SettingsStore
import com.discount.coupon.ocr.OcrEngine

class DiscountApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)

        // Robolectric may not execute AndroidX Startup initializers.
        // Initialize WorkManager before scheduling background work when needed.
        try {
            androidx.work.WorkManager.getInstance(this)
        } catch (_: IllegalStateException) {
            androidx.work.WorkManager.initialize(
                this,
                androidx.work.Configuration.Builder().build()
            )
        }

        com.discount.coupon.data.FundNavSyncWorker.schedule(this)
        ExpiryReminderWorker.schedule(this)
    }
}

class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    val database: AppDatabase by lazy { AppDatabase.create(appContext) }
    val repository: CouponRepository by lazy {
        CouponRepository(
            database.couponDao(),
            database.manualSavingDao(),
            database.fundSettingsDao(),
            database.fundActualDao(),
            database.fundInvestmentDao(),
            database.fundDividendDao(),
            database.fundNavDao(),
            database.fundLedgerTransactionDao(),
            appContext,
            database,
        )
    }
    val settings: SettingsStore by lazy { SettingsStore(appContext) }
    val ocr: OcrEngine by lazy { OcrEngine(appContext) }
    val ai: DeepSeekClient by lazy { DeepSeekClient() }
}
