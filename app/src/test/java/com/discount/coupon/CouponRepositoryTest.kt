package com.discount.coupon

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.discount.coupon.data.AppDatabase
import com.discount.coupon.data.Coupon
import com.discount.coupon.data.CouponRepository
import com.discount.coupon.data.CouponStatus
import com.discount.coupon.data.FundSettings
import com.discount.coupon.data.FundNav
import com.discount.coupon.util.ImageStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class CouponRepositoryTest {

    private lateinit var db: AppDatabase
    private lateinit var repository: CouponRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = CouponRepository(
            db.couponDao(),
            db.manualSavingDao(),
            db.fundSettingsDao(),
            db.fundActualDao(),
            db.fundInvestmentDao(),
            db.fundDividendDao(),
            db.fundNavDao(),
            db.fundLedgerTransactionDao(),
            context,
            db,
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun usedTotalTracksStatusTransitions() = runBlocking {
        val id = repository.add(
            Coupon(platform = "美团", title = "满30减10", amount = 10.0, threshold = 30.0)
        )
        assertEquals(0.0, repository.usedTotal.first(), 0.001)

        repository.setStatus(repository.find(id)!!, CouponStatus.USED)
        assertEquals(10.0, repository.usedTotal.first(), 0.001)
        assertEquals(CouponStatus.USED, repository.find(id)!!.statusEnum)
        assertEquals(true, repository.find(id)!!.usedAt != null)

        repository.setStatus(repository.find(id)!!, CouponStatus.UNUSED)
        assertEquals(0.0, repository.usedTotal.first(), 0.001)
        assertEquals(null, repository.find(id)!!.usedAt)
    }

    @Test
    fun manualSavingsAddToUsedTotalAndCanBeRemoved() = runBlocking {
        assertEquals(0.0, repository.usedTotal.first(), 0.001)

        repository.addManualSaving(12.5, " 抹零 ")
        repository.addManualSaving(7.5, "现金优惠")
        assertEquals(20.0, repository.usedTotal.first(), 0.001)
        assertEquals(
            setOf("抹零", "现金优惠"),
            repository.manualSavings.first().map { it.note }.toSet(),
        )

        repository.deleteManualSaving(repository.manualSavings.first().first { it.note == "抹零" })
        assertEquals(7.5, repository.usedTotal.first(), 0.001)
    }

    @Test
    fun reinvestmentCountsOnlySavingsAboveTheBaseline() = runBlocking {
        // Simulate an existing install: 20 已省 already counted, fund starts at 0.
        repository.add(
            Coupon(platform = "美团", amount = 20.0, status = CouponStatus.USED.name)
        )
        db.fundSettingsDao().upsert(FundSettings(id = 1, baseline = 20.0))
        assertEquals(0.0, repository.reinvestTotal.first(), 0.001)

        repository.addManualSaving(40.0, "新增")
        assertEquals(40.0, repository.reinvestTotal.first(), 0.001)
        assertEquals(60.0, repository.usedTotal.first(), 0.001)

        repository.addManualSaving(10.0, "再新增")
        assertEquals(50.0, repository.reinvestTotal.first(), 0.001)

        // Removing later savings moves the fund down, never below zero.
        repository.deleteManualSaving(repository.manualSavings.first().first { it.note == "新增" })
        assertEquals(10.0, repository.reinvestTotal.first(), 0.001)
        repository.deleteManualSaving(repository.manualSavings.first().first())
        assertEquals(0.0, repository.reinvestTotal.first(), 0.001)
    }

    @Test
    fun sweepMovesOnlyPastUnusedCouponsToExpired() = runBlocking {
        val past = repository.add(
            Coupon(
                platform = "京东",
                title = "过期券",
                amount = 5.0,
                status = CouponStatus.UNUSED.name,
                expireAt = System.currentTimeMillis() - 86_400_000L,
            )
        )
        val used = repository.add(
            Coupon(
                platform = "京东",
                title = "已用券",
                amount = 8.0,
                status = CouponStatus.USED.name,
                expireAt = System.currentTimeMillis() - 86_400_000L,
            )
        )

        repository.sweepExpired()

        assertEquals(CouponStatus.EXPIRED, repository.find(past)!!.statusEnum)
        assertEquals(CouponStatus.USED, repository.find(used)!!.statusEnum)
    }

    @Test
    fun fundInvestmentsAccumulateAndKeepEachRecord() = runBlocking {
        repository.addManualSaving(246.9, "基金测试")
        val reinvestBefore = repository.reinvestTotal.first()
        repository.addFundInvestment("020602", 100.0)
        repository.addFundInvestment("020602", 23.45)
        repository.addFundInvestment("008163", 50.0)
        val actuals = repository.fundActuals.first().associateBy { it.code }
        assertEquals(123.45, actuals.getValue("020602").amount, 0.001)
        assertEquals(50.0, actuals.getValue("008163").amount, 0.001)

        val records = repository.fundInvestments.first()
        assertEquals(3, records.size)
        assertEquals(setOf(100.0, 23.45), records.filter { it.code == "020602" }.map { it.amount }.toSet())
        // 实际投资是手动记录，不会改变自动计算的再投资金额。
        assertEquals(reinvestBefore, repository.reinvestTotal.first(), 0.001)
    }

    @Test
    fun fundInvestmentsRejectOverInvestmentAndRecalculateAfterEditAndDelete() = runBlocking {
        // 应投 = 100 / 2 = 50
        repository.addManualSaving(100.0, "基金测试")
        repository.addFundInvestment("020602", 30.0)

        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { repository.addFundInvestment("020602", 25.0) }
        }
        assertEquals(30.0, repository.fundActuals.first().first { it.code == "020602" }.amount, 0.001)

        val record = repository.fundInvestments.first().first()
        repository.updateFundInvestment(record, 45.0)
        assertEquals(45.0, repository.fundActuals.first().first { it.code == "020602" }.amount, 0.001)
        assertEquals(45.0, repository.fundInvestments.first().first().amount, 0.001)

        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { repository.updateFundInvestment(repository.fundInvestments.first().first(), 55.0) }
        }
        assertEquals(45.0, repository.fundActuals.first().first { it.code == "020602" }.amount, 0.001)

        repository.deleteFundInvestment(repository.fundInvestments.first().first())
        assertTrue(repository.fundInvestments.first().isEmpty())
        assertEquals(0.0, repository.fundActuals.first().first { it.code == "020602" }.amount, 0.001)
    }

    @Test
    fun exportAndImportRoundTripAllData() = runBlocking {
        repository.add(
            Coupon(
                platform = "美团",
                title = "满30减10",
                amount = 200.0,
                threshold = 30.0,
                status = CouponStatus.USED.name,
            )
        )
        repository.addManualSaving(5.5, "补录")
        repository.addFundInvestment("008163", 88.0)
        repository.addFundInvestment("020602", 12.0)

        val json = repository.exportJson()
        repository.clearAll()
        assertEquals(0.0, repository.usedTotal.first(), 0.001)
        assertTrue(repository.fundInvestments.first().isEmpty())

        val result = repository.importJson(json)
        assertEquals(1, result.coupons)
        assertEquals(1, result.manualSavings)
        assertEquals(2, result.fundActuals)
        assertEquals(2, result.fundInvestments)
        assertEquals(205.5, repository.usedTotal.first(), 0.001)
        assertEquals(205.5, repository.reinvestTotal.first(), 0.001)
        val actuals = repository.fundActuals.first().associateBy { it.code }
        assertEquals(88.0, actuals.getValue("008163").amount, 0.001)
        assertEquals(12.0, actuals.getValue("020602").amount, 0.001)
        assertEquals(2, repository.fundInvestments.first().size)
    }

    @Test
    fun importingInvalidFundLedgerRejectsWholeBackupWithoutReplacingExistingData() = runBlocking {
        repository.add(Coupon(platform = "原数据", title = "必须保留", amount = 10.0))
        val invalidBackup = """
            {
              "app": "coupon-manager",
              "formatVersion": 5,
              "fundLedgerTransactions": [{
                "id": 1,
                "code": "020602",
                "sourceKey": "invalid-date-order",
                "type": "SUBSCRIPTION",
                "requestDate": "2026-12-20",
                "effectiveDate": "2026-12-19",
                "confirmationDate": "2026-12-21",
                "amount": 100.0,
                "fee": 0.0,
                "unitNav": 1.0,
                "sharesDelta": 100.0,
                "cashFlow": -100.0,
                "dividendAmount": 0.0,
                "status": "PRICED",
                "isEstimated": false,
                "source": "published-nav-pricing"
              }]
            }
        """.trimIndent()

        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { repository.importJson(invalidBackup) }
        }
        assertEquals("必须保留", repository.coupons.first().single().title)
        assertTrue(db.fundLedgerTransactionDao().observeAll().first().isEmpty())
    }

    @Test
    fun importingDuplicateFundLedgerKeysIsRejectedBeforeDatabaseReplacement() = runBlocking {
        repository.add(Coupon(platform = "原数据", title = "仍然存在", amount = 5.0))
        val duplicateBackup = """
            {
              "app": "coupon-manager",
              "formatVersion": 5,
              "fundLedgerTransactions": [
                {
                  "code": "020602", "sourceKey": "same-key", "type": "SUBSCRIPTION",
                  "requestDate": "2026-12-20", "amount": 100.0, "fee": 0.0,
                  "sharesDelta": 0.0, "cashFlow": -100.0, "status": "PENDING",
                  "isEstimated": false
                },
                {
                  "code": "020602", "sourceKey": "same-key", "type": "SUBSCRIPTION",
                  "requestDate": "2026-12-20", "amount": 100.0, "fee": 0.0,
                  "sharesDelta": 0.0, "cashFlow": -100.0, "status": "PENDING",
                  "isEstimated": false
                }
              ]
            }
        """.trimIndent()

        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { repository.importJson(duplicateBackup) }
        }
        assertEquals("仍然存在", repository.coupons.first().single().title)
    }

    @Test
    fun failedBackupImageRestoreKeepsExistingDatabaseAndImages() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val oldImageFile = java.io.File(context.cacheDir, "existing-coupon-image.jpg").apply {
            writeBytes(byteArrayOf(1, 2, 3))
        }
        val oldImagePath = oldImageFile.absolutePath
        repository.add(
            Coupon(
                platform = "美团",
                title = "原有优惠券",
                amount = 10.0,
                imagePath = oldImagePath
            )
        )

        val brokenBackup = """
            {
              "app": "coupon-manager",
              "formatVersion": 5,
              "coupons": [{
                "id": 99,
                "platform": "京东",
                "title": "备份优惠券",
                "amount": 20.0,
                "imagePath": "$oldImagePath"
              }],
              "images": {
                "$oldImagePath": "!"
              }
            }
        """.trimIndent()

        assertThrows(Exception::class.java) {
            runBlocking { repository.importJson(brokenBackup) }
        }

        assertTrue(java.io.File(oldImagePath).exists())
        assertEquals("原有优惠券", repository.coupons.first().single().title)
    }

    @Test
    fun historicalBackfillKeepsOnlyAmountAndOriginalTimeUntilReconfirmed() = runBlocking {
        repository.addManualSaving(200.0, "历史补录测试额度")
        repository.addHistoricalFundInvestment("020602", 50.0, "2026-12-18 14:59")

        val investment = repository.fundInvestments.first().single()
        assertEquals(50.0, investment.amount, 0.0)
        assertEquals("2026-12-18 14:59", investment.tradeDate)
        assertEquals(null, investment.unitNav)
        assertEquals(null, investment.navDate)
        assertEquals(null, investment.shares)
        assertEquals(false, investment.isEstimated)

        val ledger = db.fundLedgerTransactionDao().getAllForCode("020602").single()
        assertEquals("PENDING", ledger.status)
        assertEquals("2026-12-18", ledger.requestDate)
        assertEquals(null, ledger.effectiveDate)
        assertEquals(null, ledger.confirmationDate)
        assertEquals(null, ledger.unitNav)
        assertEquals(0.0, ledger.sharesDelta, 0.0)
        assertEquals(50.0, ledger.amount, 0.0)
    }

    @Test
    fun historicalEntryImmediatelyUsesAlreadyCachedPublishedNav() = runBlocking {
        repository.addManualSaving(200.0, "历史净值即时匹配额度")
        db.fundNavDao().upsertAll(
            listOf(FundNav("020602", "2026-12-18", 1.25, null, null))
        )

        repository.addHistoricalFundInvestment("020602", 50.0, "2026-12-18 14:59")

        val investment = repository.fundInvestments.first().single()
        assertEquals(1.25, investment.unitNav!!, 0.0)
        assertEquals("2026-12-18", investment.navDate)
        assertEquals(40.0, investment.shares!!, 0.0)
        val ledger = db.fundLedgerTransactionDao().getAllForCode("020602").single()
        assertEquals("PRICED", ledger.status)
        assertEquals(40.0, ledger.sharesDelta, 0.0)
        val snapshot = com.discount.coupon.data.FundLedgerV2Engine.snapshot(
            "020602", "2026-12-18", listOf(ledger), 1.25
        )
        assertEquals(50.0, snapshot.marketValue!!, 0.0)
        assertEquals(0.0, snapshot.profitLoss!!, 0.0)
    }

    @Test
    fun missingTargetNavUsesNextCapturedNavWithoutManualReview() = runBlocking {
        repository.addManualSaving(200.0, "净值序列计价测试额度")
        repository.addHistoricalFundInvestment("020602", 100.0, "2026-12-17 14:59")
        val investment = repository.fundInvestments.first().single()

        val laterOnly = listOf(FundNav("020602", "2026-12-18", 1.30, null, null))
        repository.pricePendingFundInvestments("020602", laterOnly, "2026-12-21")
        val priced = db.fundLedgerTransactionDao()
            .findBySourceKey("investment:" + investment.id)!!
        assertEquals("PRICED", priced.status)
        assertEquals(false, priced.isEstimated)
        assertEquals("2026-12-18", priced.effectiveDate)
        assertEquals(null, priced.confirmationDate)
        assertEquals(76.92, priced.sharesDelta, 0.01)

        val withNextNav = laterOnly + FundNav("020602", "2026-12-21", 1.31, null, null)
        repository.pricePendingFundInvestments("020602", withNextNav, "2026-12-21")
        val confirmed = db.fundLedgerTransactionDao()
            .findBySourceKey("investment:" + investment.id)!!
        assertEquals("2026-12-21", confirmed.confirmationDate)
        assertEquals(76.92, repository.fundInvestments.first().single().shares!!, 0.01)
    }


    @Test
    fun importingFormatFourResetsOldAutomaticNavPricingBeforeRestoringDerivedShares() = runBlocking {
        val backup = """
            {
              "app": "coupon-manager",
              "formatVersion": 4,
              "fundInvestments": [{
                "id": 7,
                "code": "020602",
                "amount": 100.0,
                "createdAt": 1797519540000,
                "tradeDate": "2026-12-17 14:59",
                "unitNav": 1.25,
                "navDate": "2026-12-17",
                "shares": 80.0,
                "fee": 0.0,
                "isEstimated": false
              }],
              "fundDividends": [{
                "id": 3,
                "code": "020602",
                "eventKey": "020602|2026-12-18",
                "recordDate": "2026-12-18",
                "exDate": "2026-12-18",
                "amountPerShare": 0.10,
                "eligibleShares": 80.0,
                "dividendAmount": 8.0,
                "status": "PENDING",
                "source": "backup",
                "createdAt": 1797605940000
              }],
              "fundLedgerTransactions": [{
                "id": 9,
                "code": "020602",
                "sourceKey": "investment:7",
                "type": "SUBSCRIPTION",
                "requestDate": "2026-12-17",
                "effectiveDate": "2026-12-17",
                "confirmationDate": "2026-12-18",
                "amount": 100.0,
                "fee": 0.0,
                "unitNav": 1.25,
                "sharesDelta": 80.0,
                "cashFlow": -100.0,
                "dividendAmount": 0.0,
                "status": "PRICED",
                "isEstimated": false,
                "source": "published-nav-pricing",
                "note": "旧自动计价",
                "createdAt": 1797519540000,
                "updatedAt": 1797519540000
              }]
            }
        """.trimIndent()

        repository.importJson(backup)

        val importedLedger = db.fundLedgerTransactionDao().findBySourceKey("investment:7")!!
        val importedInvestment = db.fundInvestmentDao().getAllForCode("020602").single()
        assertEquals("REVIEW_REQUIRED", importedLedger.status)
        assertEquals(true, importedLedger.isEstimated)
        assertEquals(null, importedLedger.effectiveDate)
        assertEquals(0.0, importedLedger.sharesDelta, 0.0)
        assertEquals(null, importedInvestment.unitNav)
        assertEquals(null, importedInvestment.navDate)
        assertEquals(null, importedInvestment.shares)
        assertEquals(true, importedInvestment.isEstimated)
        val importedDividend = repository.fundDividends.first().single()
        assertEquals("REVIEW_REQUIRED", importedDividend.status)
        assertEquals(null, importedDividend.eligibleShares)
        assertEquals(null, importedDividend.dividendAmount)

        repository.pricePendingFundInvestments(
            "020602",
            listOf(FundNav("020602", "2026-12-18", 1.30, null, null)),
            "2026-12-21"
        )
        val repriced = db.fundLedgerTransactionDao().findBySourceKey("investment:7")!!
        assertEquals("PRICED", repriced.status)
        assertEquals("2026-12-18", repriced.effectiveDate)
        assertEquals(76.92, repriced.sharesDelta, 0.01)

        repository.pricePendingFundInvestments(
            "020602",
            listOf(
                FundNav("020602", "2026-12-18", 1.30, null, null),
                FundNav("020602", "2026-12-21", 1.31, null, null)
            ),
            "2026-12-21"
        )
        val recalculatedDividend = repository.fundDividends.first().single()
        assertEquals("PENDING", recalculatedDividend.status)
        assertEquals(0.0, recalculatedDividend.eligibleShares!!, 0.0)
        assertEquals(0.0, recalculatedDividend.dividendAmount!!, 0.0)
    }

    @Test
    fun publishedNavPricesHistoricalSubscriptionAndRepeatedRefreshDoesNotDuplicateIt() = runBlocking {
        repository.addManualSaving(200.0, "历史申购额度")
        repository.addHistoricalFundInvestment("020602", 100.0, "2026-12-17 14:59")
        val investment = repository.fundInvestments.first().single()
        val rows = listOf(
            com.discount.coupon.data.FundNav("020602", "2026-12-17", 1.25, null, null),
            com.discount.coupon.data.FundNav("020602", "2026-12-18", 1.30, null, null)
        )

        repository.pricePendingFundInvestments("020602", rows, "2026-12-21")
        val firstLedger = db.fundLedgerTransactionDao()
            .findBySourceKey("investment:${investment.id}")!!
        assertEquals("PRICED", firstLedger.status)
        assertEquals(false, firstLedger.isEstimated)
        assertEquals("2026-12-17", firstLedger.effectiveDate)
        assertEquals("2026-12-18", firstLedger.confirmationDate)
        assertEquals(1.25, firstLedger.unitNav!!, 0.0)
        assertEquals(80.0, firstLedger.sharesDelta, 0.0)
        assertEquals(80.0, repository.fundInvestments.first().single().shares!!, 0.0)

        // 同步再次执行时，该记录已不在待计价集合，不会再次累加份额。
        repository.pricePendingFundInvestments("020602", rows, "2026-12-21")
        val allRows = db.fundLedgerTransactionDao().getAllForCode("020602")
        assertEquals(1, allRows.size)
        assertEquals(80.0, allRows.single().sharesDelta, 0.0)

        val snapshot = com.discount.coupon.data.FundLedgerV2Engine.snapshot(
            "020602", "2026-12-18", allRows, 1.30
        )
        assertEquals(80.0, snapshot.confirmedShares, 0.0)
        assertEquals(104.0, snapshot.marketValue!!, 0.0)
        assertEquals(100.0, snapshot.grossSubscriptions, 0.0)
        assertEquals(4.0, snapshot.profitLoss!!, 0.000001)
        assertEquals(4.0, snapshot.returnRatePercent!!, 0.000001)
    }

    @Test
    fun subscriptionIsPricedOnTradeDayButReturnStartsFromNextPublishedNav() = runBlocking {
        repository.addManualSaving(100.0, "份额生效回测额度")
        repository.addHistoricalFundInvestment("020602", 50.0, "2026-12-18 14:59")

        val tradeDayRows = listOf(
            FundNav("020602", "2026-12-18", 1.25, null, null)
        )
        repository.pricePendingFundInvestments("020602", tradeDayRows, "2026-12-18")
        val priced = db.fundLedgerTransactionDao().getAllForCode("020602").single()
        assertEquals("PRICED", priced.status)
        assertEquals("2026-12-18", priced.effectiveDate)
        assertEquals(null, priced.confirmationDate)
        assertEquals(40.0, priced.sharesDelta, 0.0)

        val tradeDaySnapshot = com.discount.coupon.data.FundLedgerV2Engine.snapshot(
            "020602", "2026-12-18", listOf(priced), 1.25
        )
        // 净值公布后立即显示份额、市值和盈亏；分红权益仍等待下一已公布净值日。
        assertEquals(40.0, tradeDaySnapshot.confirmedShares, 0.0)
        assertEquals(50.0, tradeDaySnapshot.marketValue!!, 0.0)
        assertEquals(50.0, tradeDaySnapshot.grossSubscriptions, 0.0)
        assertEquals(0.0, tradeDaySnapshot.profitLoss!!, 0.0)
        assertEquals(0.0, tradeDaySnapshot.returnRatePercent!!, 0.0)
        assertEquals(0.0, com.discount.coupon.data.FundLedgerV2Engine.holdingsAt(
            "020602", "2026-12-18", listOf(priced)
        ), 0.0)

        val nextPublishedRows = listOf(
            FundNav("020602", "2026-12-18", 1.25, null, null),
            FundNav("020602", "2026-12-21", 1.30, null, null)
        )
        repository.pricePendingFundInvestments("020602", nextPublishedRows, "2026-12-21")
        val settled = db.fundLedgerTransactionDao().getAllForCode("020602").single()
        assertEquals("2026-12-21", settled.confirmationDate)
        assertEquals(40.0, com.discount.coupon.data.FundLedgerV2Engine.holdingsAt(
            "020602", "2026-12-21", listOf(settled)
        ), 0.0)

        val nextDaySnapshot = com.discount.coupon.data.FundLedgerV2Engine.snapshot(
            "020602", "2026-12-21", listOf(settled), 1.30
        )
        assertEquals(40.0, nextDaySnapshot.confirmedShares, 0.0)
        assertEquals(52.0, nextDaySnapshot.marketValue!!, 0.0)
        assertEquals(2.0, nextDaySnapshot.profitLoss!!, 0.0)
        assertEquals(4.0, nextDaySnapshot.returnRatePercent!!, 0.0)
    }

    @Test
    fun historicalBackfillCanBeReconfirmedUsingOfficialShares() = runBlocking {
        repository.addManualSaving(200.0, "历史确认测试额度")
        repository.addHistoricalFundInvestment("020602", 50.0, "2026-12-18 14:59")
        val investment = repository.fundInvestments.first().single()
        val sourceKey = "investment:${investment.id}"

        repository.confirmFundSubscription(
            sourceKey = sourceKey,
            effectiveDate = "2026-12-18",
            confirmationDate = "2026-12-21",
            confirmationNav = 1.2345,
            confirmedShares = 40.5123
        )

        val ledger = db.fundLedgerTransactionDao().findBySourceKey(sourceKey)!!
        assertEquals("CONFIRMED", ledger.status)
        assertEquals(false, ledger.isEstimated)
        assertEquals(40.5123, ledger.sharesDelta, 0.0)
        val updated = repository.fundInvestments.first().single()
        assertEquals(1.2345, updated.unitNav!!, 0.0)
        assertEquals(40.5123, updated.shares!!, 0.0)
        assertEquals(false, updated.isEstimated)
    }

    @Test
    fun dividendEligibilityUsesNextTradingDayShareConfirmationDate() = runBlocking {
        // T 日 15:00 前申购：12 月 2 日净值计价，下一交易日 12 月 3 日确认份额。
        db.fundLedgerTransactionDao().insertIgnore(
            com.discount.coupon.data.FundLedgerTransaction(
                code = "020602",
                sourceKey = "pre-record-date-subscription",
                type = "SUBSCRIPTION",
                requestDate = "2026-12-02",
                effectiveDate = "2026-12-02",
                confirmationDate = "2026-12-03",
                amount = 100.0,
                unitNav = 1.0,
                sharesDelta = 100.0,
                cashFlow = -100.0,
                status = "CONFIRMED",
                source = "fund-company-confirmation"
            )
        )
        // 登记日之后才确认的份额不得参与 12 月 4 日分红。
        db.fundLedgerTransactionDao().insertIgnore(
            com.discount.coupon.data.FundLedgerTransaction(
                code = "020602",
                sourceKey = "after-record-date-subscription",
                type = "SUBSCRIPTION",
                requestDate = "2026-12-04",
                effectiveDate = "2026-12-04",
                confirmationDate = "2026-12-07",
                amount = 50.0,
                unitNav = 1.0,
                sharesDelta = 50.0,
                cashFlow = -50.0,
                status = "CONFIRMED",
                source = "fund-company-confirmation"
            )
        )

        repository.registerFundDividend(
            code = "020602",
            recordDate = "2026-12-04",
            exDate = "2026-12-04",
            amountPerShare = 0.10
        )

        val event = repository.fundDividends.first().single()
        assertEquals("PENDING", event.status)
        assertEquals(100.0, event.eligibleShares!!, 0.0)
        assertEquals(10.0, event.dividendAmount!!, 0.0)
        assertEquals(
            100.0,
            com.discount.coupon.data.FundLedgerV2Engine.holdingsAt(
                "020602",
                "2026-12-04",
                db.fundLedgerTransactionDao().getAllForCode("020602")
            ),
            0.0
        )
    }

    @Test
    fun dividendReinvestmentAddsSharesWithoutExternalCashFlow() = runBlocking {
        db.fundLedgerTransactionDao().insertIgnore(
            com.discount.coupon.data.FundLedgerTransaction(
                code = "020602",
                sourceKey = "test-subscription",
                type = "SUBSCRIPTION",
                requestDate = "2026-12-17",
                effectiveDate = "2026-12-17",
                confirmationDate = "2026-12-18",
                amount = 100.0,
                unitNav = 1.0,
                sharesDelta = 100.0,
                cashFlow = -100.0,
                status = "CONFIRMED",
                source = "fund-company-confirmation"
            )
        )

        repository.registerFundDividend(
            code = "020602",
            recordDate = "2026-12-18",
            exDate = "2026-12-21",
            amountPerShare = 0.10
        )
        val event = repository.fundDividends.first().single()
        assertEquals("PENDING", event.status)
        assertEquals(100.0, event.eligibleShares!!, 0.0)
        assertEquals(10.0, event.dividendAmount!!, 0.0)

        repository.confirmFundDividendReinvestment(
            id = event.id,
            confirmationNav = 1.2345,
            confirmedShares = 8.1,
            reinvestDate = "2026-12-21"
        )

        val updated = repository.fundDividends.first().single()
        assertEquals("CONFIRMED", updated.status)
        assertEquals(8.1, updated.reinvestShares!!, 0.0)
        val ledger = db.fundLedgerTransactionDao().getAllForCode("020602")
        val reinvestment = ledger.single { it.type == "DIVIDEND_REINVESTMENT" }
        assertEquals(0.0, reinvestment.cashFlow, 0.0)
        assertEquals(8.1, reinvestment.sharesDelta, 0.0)
        assertEquals(10.0, reinvestment.dividendAmount, 0.0)
        assertEquals(108.1, com.discount.coupon.data.FundLedgerV2Engine.holdingsAt("020602", "2026-12-21", ledger), 0.0)

        assertThrows(IllegalArgumentException::class.java) {
            runBlocking {
                repository.confirmFundDividendReinvestment(
                    event.id, 1.2345, 8.1, "2026-12-21"
                )
            }
        }
        assertEquals(1, ledger.count { it.type == "DIVIDEND_REINVESTMENT" })
    }

    @Test
    fun publishedHistoricalNavAutomaticallyPricesSubscriptionExactlyOnce() = runBlocking {
        repository.addManualSaving(100.0, "基金申购回测")
        repository.addHistoricalFundInvestment(
            code = "020602",
            amount = 50.0,
            tradeDateTime = "2026-12-18 14:59"
        )

        val navRows = listOf(
            FundNav("020602", "2026-12-18", 1.25, null, null),
            FundNav("020602", "2026-12-21", 1.30, null, null)
        )
        repository.pricePendingFundInvestments(
            code = "020602",
            rows = navRows,
            todayChina = "2026-12-21"
        )

        val investment = repository.fundInvestments.first().single()
        assertEquals(1.25, investment.unitNav!!, 0.0)
        assertEquals("2026-12-18", investment.navDate)
        assertEquals(40.0, investment.shares!!, 0.0)
        assertEquals(false, investment.isEstimated)

        val ledger = db.fundLedgerTransactionDao().getAllForCode("020602").single()
        assertEquals("PRICED", ledger.status)
        assertEquals("2026-12-21", ledger.confirmationDate)
        assertEquals(40.0, ledger.sharesDelta, 0.0)

        // 同一批净值重复刷新不能再次增加份额或重复写流水。
        repository.pricePendingFundInvestments(
            code = "020602",
            rows = navRows,
            todayChina = "2026-12-21"
        )
        assertEquals(1, db.fundLedgerTransactionDao().getAllForCode("020602").size)
        assertEquals(40.0, db.fundInvestmentDao().getAllForCode("020602").single().shares!!, 0.0)

        val snapshot = com.discount.coupon.data.FundLedgerV2Engine.snapshot(
            code = "020602",
            asOfDate = "2026-12-21",
            transactions = db.fundLedgerTransactionDao().getAllForCode("020602"),
            unitNav = 1.30
        )
        assertEquals(52.0, snapshot.marketValue!!, 0.0)
        assertEquals(2.0, snapshot.profitLoss!!, 0.0)
        assertEquals(4.0, snapshot.returnRatePercent!!, 0.0)
    }

    @Test
    fun revisedDividendAnnouncementUpdatesSameEventWithoutDuplicateEntitlement() = runBlocking {
        db.fundLedgerTransactionDao().insertIgnore(
            com.discount.coupon.data.FundLedgerTransaction(
                code = "020602",
                sourceKey = "stable-dividend-test-subscription",
                type = "SUBSCRIPTION",
                requestDate = "2026-12-17",
                effectiveDate = "2026-12-17",
                confirmationDate = "2026-12-18",
                amount = 100.0,
                unitNav = 1.0,
                sharesDelta = 100.0,
                cashFlow = -100.0,
                status = "CONFIRMED",
                source = "fund-company-confirmation"
            )
        )

        repository.registerFundDividend("020602", "2026-12-18", "2026-12-21", 0.10)
        repository.registerFundDividend("020602", "2026-12-18", "2026-12-22", 0.20)

        val events = repository.fundDividends.first().filter { it.code == "020602" }
        assertEquals(1, events.size)
        assertEquals("020602|2026-12-18", events.single().eventKey)
        assertEquals("2026-12-22", events.single().exDate)
        assertEquals(0.20, events.single().amountPerShare, 0.0)
        assertEquals(20.0, events.single().dividendAmount!!, 0.0)
    }

    @Test
    fun dividendRegistrationRejectsImpossibleCalendarDates() = runBlocking {
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking {
                repository.registerFundDividend(
                    code = "020602",
                    recordDate = "2026-02-30",
                    exDate = "2026-03-02",
                    amountPerShare = 0.10
                )
            }
        }
        assertTrue(repository.fundDividends.first().isEmpty())
    }

    @Test
    fun sumAccumulatesMultipleUsedCoupons() = runBlocking {
        repository.add(Coupon(platform = "A", amount = 3.5, status = CouponStatus.USED.name))
        repository.add(Coupon(platform = "B", amount = 6.5, status = CouponStatus.USED.name))
        repository.add(Coupon(platform = "C", amount = 100.0, status = CouponStatus.UNUSED.name))
        assertEquals(10.0, repository.usedTotal.first(), 0.001)
    }
}
