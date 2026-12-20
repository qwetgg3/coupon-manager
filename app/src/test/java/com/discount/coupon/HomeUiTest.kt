package com.discount.coupon

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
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
    fun homeShowsSummaryAndPrimaryActions() {
        rule.onAllNodesWithText("未使用优惠券").assertCountEquals(0)
        rule.onNodeWithText("待使用").assertIsDisplayed()
        rule.onNodeWithText("已使用/过期").assertIsDisplayed()
        rule.onNodeWithText("添加优惠券").assertIsDisplayed()
        rule.onAllNodesWithText("优惠券收纳").assertCountEquals(0)
        rule.onNodeWithContentDescription("设置").assertIsDisplayed()
        rule.onNodeWithText("首页").assertIsDisplayed()
        rule.onNodeWithText("省钱").assertIsDisplayed()
        rule.onNodeWithText("基金").assertIsDisplayed()
        rule.onNodeWithText("统计").assertIsDisplayed()
    }

    @Test
    fun fundTabShowsBuiltInFunds() {
        rule.onNodeWithText("基金").performClick()
        rule.onNodeWithText("020602").assertIsDisplayed()
        rule.onNodeWithText("008163").assertIsDisplayed()
        rule.onNodeWithText("自动同步", substring = true).assertIsDisplayed()
    }

    @Test
    fun statisticsTabShowsPeriodSwitches() {
        rule.onNodeWithText("统计").performClick()
        rule.onNodeWithText("省钱数据总览").assertIsDisplayed()
        rule.onNodeWithText("周").assertIsDisplayed()
        rule.onNodeWithText("月").assertIsDisplayed()
        rule.onNodeWithText("年").assertIsDisplayed()
        rule.onNodeWithText("全部").assertIsDisplayed()
        rule.onNodeWithText("近7天每日变化").assertIsDisplayed()
    }

    @Test
    fun addActionShowsRecognitionEntryPoints() {
        rule.onNodeWithText("添加优惠券").performClick()
        rule.onNodeWithText("拍照").assertIsDisplayed()
        rule.onNodeWithText("相册").assertIsDisplayed()
    }
}
