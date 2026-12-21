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
        assertEquals(0.0, repository.fundActuals.first().firstOrNull { it.code == "020602" }?.amount ?: 0.0, 0.001)
    }

    @Test
    fun fundDividendsDoNotIncreaseActualInvestmentAndReinvestmentAddsShares() = runBlocking {
        repository.addManualSaving(500.0, "基金测试")
        repository.addFundInvestment("020602", 100.0)
        val beforeShares = repository.fundInvestments.first().single().shares ?: 0.0

        repository.addFundDividend("020602", 8.0, 1.25, reinvest = false)
        repository.addFundDividend("020602", 12.5, 1.25, reinvest = true)

        val rows = repository.fundInvestments.first()
        assertEquals(3, rows.size)
        assertEquals(100.0, repository.fundActuals.first().single { it.code == "020602" }.amount, 0.001)
        assertEquals(8.0, rows.filter { it.transactionType == "CASH_DIVIDEND" }.sumOf { it.dividendAmount }, 0.001)
        assertEquals(12.5, rows.filter { it.transactionType == "REINVEST_DIVIDEND" }.sumOf { it.dividendAmount }, 0.001)
        assertEquals(beforeShares + 10.0, rows.sumOf { it.shares ?: 0.0 }, 0.001)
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
    fun dividendEditDeleteAndBackupRestoreKeepLedgerConsistent() = runBlocking {
        repository.addManualSaving(500.0, "基金测试")
        repository.addFundInvestment("020602", 100.0)
        val buyShares = repository.fundInvestments.first().single().shares ?: 0.0

        repository.addFundDividend("020602", 10.0, 1.25, reinvest = false)
        repository.addFundDividend("020602", 12.5, 1.25, reinvest = true)

        val dividendRows = repository.fundInvestments.first()
            .filter { it.transactionType != "BUY" }
        val cash = dividendRows.single { it.transactionType == "CASH_DIVIDEND" }
        val reinvest = dividendRows.single { it.transactionType == "REINVEST_DIVIDEND" }

        // 编辑现金分红金额；切换再投资类型后应按新净值重算份额。
        repository.updateFundDividend(cash, 11.0, 1.20)
        repository.updateFundDividend(
            reinvest.copy(transactionType = "CASH_DIVIDEND"),
            13.0,
            1.30
        )
        val edited = repository.fundInvestments.first()
        assertEquals(100.0, repository.fundActuals.first().single { it.code == "020602" }.amount, 0.001)
        assertEquals(24.0, edited.filter { it.transactionType == "CASH_DIVIDEND" }.sumOf { it.dividendAmount }, 0.001)
        assertEquals(0.0, edited.filter { it.transactionType == "REINVEST_DIVIDEND" }.sumOf { it.dividendAmount }, 0.001)
        assertEquals(buyShares, edited.sumOf { it.shares ?: 0.0 }, 0.001)

        // 再将一笔现金分红切回红利再投资，份额按分红金额/确认净值计算。
        val switched = edited.single { it.transactionType == "CASH_DIVIDEND" && it.dividendAmount == 13.0 }
        repository.updateFundDividend(
            switched.copy(transactionType = "REINVEST_DIVIDEND"),
            13.0,
            1.30
        )
        val afterSwitch = repository.fundInvestments.first()
        assertEquals(buyShares + 10.0, afterSwitch.sumOf { it.shares ?: 0.0 }, 0.001)

        val backup = repository.exportJson()
        repository.clearAll()
        repository.importJson(backup)
        val restored = repository.fundInvestments.first()
        assertEquals(3, restored.size)
        assertEquals(100.0, repository.fundActuals.first().single { it.code == "020602" }.amount, 0.001)
        assertEquals(13.0, restored.single { it.transactionType == "REINVEST_DIVIDEND" }.dividendAmount, 0.001)
        assertEquals(buyShares + 10.0, restored.sumOf { it.shares ?: 0.0 }, 0.001)

        // 删除再投资流水后，份额随账本自动回退，实际买入金额不变。
        repository.deleteFundInvestment(restored.single { it.transactionType == "REINVEST_DIVIDEND" })
        val afterDelete = repository.fundInvestments.first()
        assertEquals(buyShares, afterDelete.sumOf { it.shares ?: 0.0 }, 0.001)
        assertEquals(100.0, repository.fundActuals.first().single { it.code == "020602" }.amount, 0.001)
    }

    @Test
    fun legacyBackupWithoutDividendFieldsRestoresAsBuyLedger() = runBlocking {
        val legacy = """
            {
              "app": "coupon-manager",
              "formatVersion": 2,
              "fundActuals": [{"code": "020602", "amount": 80.0, "updatedAt": 1234}],
              "fundInvestments": [
                {"code": "020602", "amount": 50.0, "createdAt": 1000}
              ]
            }
        """.trimIndent()

        repository.importJson(legacy)
        val rows = repository.fundInvestments.first()
        assertEquals(1, rows.size)
        assertEquals("BUY", rows.single().transactionType)
        assertEquals(0.0, rows.single().dividendAmount, 0.001)
        assertEquals(50.0, repository.fundActuals.first().single { it.code == "020602" }.amount, 0.001)
    }

    @Test
    fun sumAccumulatesMultipleUsedCoupons() = runBlocking {
        repository.add(Coupon(platform = "A", amount = 3.5, status = CouponStatus.USED.name))
        repository.add(Coupon(platform = "B", amount = 6.5, status = CouponStatus.USED.name))
        repository.add(Coupon(platform = "C", amount = 100.0, status = CouponStatus.UNUSED.name))
        assertEquals(10.0, repository.usedTotal.first(), 0.001)
    }
}
