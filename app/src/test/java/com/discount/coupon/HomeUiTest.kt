package com.discount.coupon

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.SQLiteMode

@RunWith(AndroidJUnit4::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class HomeUiTest {

    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    @Test
    fun homeShowsSummaryTabsAndAddButton() {
        rule.onNodeWithText("优惠券管家").assertIsDisplayed()
        rule.onNodeWithText("累计已省").assertIsDisplayed()
        rule.onNodeWithText("未使用").assertIsDisplayed()
        rule.onNodeWithText("已使用").assertIsDisplayed()
        rule.onNodeWithText("省钱曲线").assertIsDisplayed()
        rule.onAllNodesWithText("添加优惠券").onFirst().assertIsDisplayed()
    }

    @Test
    fun fundSectionShowsReinvestmentAndBuiltInFunds() {
        rule.onNodeWithText("基金专区").performClick()
        rule.onNodeWithText("优惠再投资金额").assertIsDisplayed()
        rule.onNodeWithText("自动同步").assertIsDisplayed()
        rule.onNodeWithText("020602").assertIsDisplayed()
        rule.onNodeWithText("008163").assertIsDisplayed()
        // Each built-in fund shows expected (half of the reinvestment total) and actual (manual) side by side.
        rule.onAllNodesWithText("应投").assertCountEquals(2)
        rule.onAllNodesWithText("实投").assertCountEquals(2)
        rule.onAllNodesWithText("投资").assertCountEquals(2)

        rule.onNodeWithText("020602").performClick()
        rule.onNodeWithText("基金详情").assertIsDisplayed()
        rule.onNodeWithText("应投资金额").assertIsDisplayed()
        rule.onNodeWithText("实际投资金额").assertIsDisplayed()
        rule.onNodeWithText("投资记录").assertIsDisplayed()
    }

    @Test
    fun openingChartsShowsDayMonthYearSwitches() {
        rule.onNodeWithText("省钱曲线").performClick()
        rule.onNodeWithText("每天").assertIsDisplayed()
        rule.onNodeWithText("每月").assertIsDisplayed()
        rule.onNodeWithText("每年").assertIsDisplayed()
        rule.onAllNodesWithText("近一年").assertCountEquals(0)
        rule.onNodeWithText("上半月").assertIsDisplayed()
        rule.onNodeWithText("下半月").assertIsDisplayed()
        rule.onNodeWithText("最近一周").assertIsDisplayed()
        rule.onNodeWithText("金额趋势").assertIsDisplayed()
    }

    @Test
    fun openingAddScreenShowsRecognitionEntryPoints() {
        rule.onAllNodesWithText("添加优惠券").onFirst().performClick()
        rule.onNodeWithText("拍照").assertIsDisplayed()
        rule.onNodeWithText("相册").assertIsDisplayed()
    }
}
