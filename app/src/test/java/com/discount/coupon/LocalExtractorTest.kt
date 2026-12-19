package com.discount.coupon

import com.discount.coupon.ocr.LocalExtractor
import com.discount.coupon.util.DateUtils
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalExtractorTest {

    @Test
    fun parsesFullReductionCoupon() {
        val result = LocalExtractor.extract(
            "美团外卖\n满100减30\n有效期至2026年12月31日\n仅限外卖使用"
        )
        assertEquals("美团", result.platform)
        assertEquals(30.0, result.amount, 0.001)
        assertEquals(100.0, result.threshold, 0.001)
        assertNotNull(result.expireAt)
        assertEquals("满100减30", result.title)
    }

    @Test
    fun parsesDirectDiscount() {
        val result = LocalExtractor.extract("京东 立减 15 元 无门槛优惠券")
        assertEquals("京东", result.platform)
        assertEquals(15.0, result.amount, 0.001)
        assertEquals(0.0, result.threshold, 0.001)
    }

    @Test
    fun parsesThresholdAndAmountSeparately() {
        val result = LocalExtractor.extract("饿了么红包 ¥8 满20可用")
        assertEquals("饿了么", result.platform)
        assertEquals(8.0, result.amount, 0.001)
        assertEquals(20.0, result.threshold, 0.001)
    }

    @Test
    fun parsesExpiryWithoutYear() {
        val text = "${LocalDate.now().monthValue}月${LocalDate.now().dayOfMonth}日 到期 瑞幸咖啡 减6元"
        val result = LocalExtractor.extract(text)
        assertEquals("瑞幸", result.platform)
        assertEquals(6.0, result.amount, 0.001)
        assertNotNull(result.expireAt)
        assertTrue(DateUtils.daysLeft(result.expireAt!!) <= 370)
    }

    @Test
    fun returnsZeroWhenNoAmount() {
        val result = LocalExtractor.extract("优惠券使用说明 请妥善保管")
        assertEquals(0.0, result.amount, 0.001)
        assertEquals(0.0, result.threshold, 0.001)
    }

    @Test
    fun dateParserAcceptsCommonFormats() {
        assertEquals(LocalDate.of(2026, 12, 31), DateUtils.parseDate("2026-12-31"))
        assertEquals(LocalDate.of(2026, 12, 31), DateUtils.parseDate("2026/12/31"))
        assertEquals(LocalDate.of(2026, 12, 31), DateUtils.parseDate("2026年12月31日"))
        assertEquals(LocalDate.of(2026, 12, 31), DateUtils.parseDate("2026-12-31T23:59:59"))
        assertNull(DateUtils.parseDate("长期有效"))
        assertNull(DateUtils.parseDate(null))
    }

    @Test
    fun moneyFormatterIsCompact() {
        assertEquals("10", DateUtils.money(10.0))
        assertEquals("10.5", DateUtils.money(10.5))
        assertEquals("10.99", DateUtils.money(10.99))
    }
}
