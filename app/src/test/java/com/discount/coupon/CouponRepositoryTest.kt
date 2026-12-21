package com.discount.coupon

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.discount.coupon.data.AppDatabase
import com.discount.coupon.data.Coupon
import com.discount.coupon.data.CouponRepository
import com.discount.coupon.data.CouponStatus
import com.discount.coupon.data.FundSettings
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
    fun historicalBackfillKeepsOnlyAmountAndOriginalTimeUntilReconfirmed() = runBlocking {
        repository.addManualSaving(200.0, "历史补录测试额度")
        repository.addHistoricalFundInvestment("020602", 50.0, "2026-12-18 14:59")

        val investment = repository.fundInvestments.first().single()
        assertEquals(50.0, investment.amount, 0.0)
        assertEquals("2026-12-18 14:59", investment.tradeDate)
        assertEquals(null, investment.unitNav)
        assertEquals(null, investment.navDate)
        assertEquals(null, investment.shares)
        assertEquals(true, investment.isEstimated)

        val ledger = db.fundLedgerTransactionDao().getAllForCode("020602").single()
        assertEquals("REVIEW_REQUIRED", ledger.status)
        assertEquals("2026-12-18", ledger.requestDate)
        assertEquals(null, ledger.effectiveDate)
        assertEquals(null, ledger.confirmationDate)
        assertEquals(null, ledger.unitNav)
        assertEquals(0.0, ledger.sharesDelta, 0.0)
        assertEquals(50.0, ledger.amount, 0.0)
    }

    @Test
    fun sumAccumulatesMultipleUsedCoupons() = runBlocking {
        repository.add(Coupon(platform = "A", amount = 3.5, status = CouponStatus.USED.name))
        repository.add(Coupon(platform = "B", amount = 6.5, status = CouponStatus.USED.name))
        repository.add(Coupon(platform = "C", amount = 100.0, status = CouponStatus.UNUSED.name))
        assertEquals(10.0, repository.usedTotal.first(), 0.001)
    }
}
