package com.discount.coupon.ui

data class BuiltInFund(
    val code: String,
    val name: String,
    val tag: String,
)

val builtInFunds = listOf(
    BuiltInFund(
        code = "020602",
        name = "易方达中证红利低波动ETF联接发起式A",
        tag = "红利低波",
    ),
    BuiltInFund(
        code = "008163",
        name = "南方标普中国A股大盘红利低波50ETF联接A",
        tag = "ETF联接",
    ),
    BuiltInFund(
        code = "510300",
        name = "沪深300ETF（场内）",
        tag = "场内ETF",
    ),
)

fun findBuiltInFund(code: String): BuiltInFund? = builtInFunds.firstOrNull { it.code == code }
