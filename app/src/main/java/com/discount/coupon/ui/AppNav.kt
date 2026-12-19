package com.discount.coupon.ui

import androidx.compose.runtime.Composable
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.discount.coupon.ui.screens.AddScreen
import com.discount.coupon.ui.screens.ChartScreen
import com.discount.coupon.ui.screens.DetailScreen
import com.discount.coupon.ui.screens.FundDetailScreen
import com.discount.coupon.ui.screens.FundScreen
import com.discount.coupon.ui.screens.HomeScreen
import com.discount.coupon.ui.screens.SavingsScreen
import com.discount.coupon.ui.screens.SettingsScreen

@Composable
fun DiscountNavHost(vm: AppViewModel) {
    val navController = rememberNavController()

    NavHost(navController = navController, startDestination = "home") {
        composable("home") {
            HomeScreen(
                vm = vm,
                onAdd = { navController.navigate("add") },
                onOpen = { coupon -> navController.navigate("detail/${coupon.id}") },
                onEdit = { coupon -> navController.navigate("edit/${coupon.id}") },
                onSettings = { navController.navigate("settings") },
                onOpenSavings = { navController.navigate("savings") },
                onOpenFunds = { navController.navigate("funds") },
                onOpenCharts = { navController.navigate("charts") },
            )
        }
        composable("savings") {
            SavingsScreen(vm = vm, onBack = { navController.popBackStack() })
        }
        composable("charts") {
            ChartScreen(vm = vm, onBack = { navController.popBackStack() })
        }
        composable("funds") {
            FundScreen(
                vm = vm,
                onBack = { navController.popBackStack() },
                onOpenFund = { code -> navController.navigate("funds/$code") },
            )
        }
        composable(
            route = "funds/{code}",
            arguments = listOf(navArgument("code") { type = NavType.StringType }),
        ) { entry ->
            val code = entry.arguments?.getString("code").orEmpty()
            val fund = findBuiltInFund(code)
            if (fund == null) {
                navController.popBackStack()
            } else {
                FundDetailScreen(
                    vm = vm,
                    fund = fund,
                    onBack = { navController.popBackStack() },
                )
            }
        }
        composable("add") {
            AddScreen(
                couponId = null,
                onBack = { navController.popBackStack() },
                onSaved = { navController.popBackStack() },
                onOpenSettings = { navController.navigate("settings") },
            )
        }
        composable(
            route = "detail/{id}",
            arguments = listOf(navArgument("id") { type = NavType.LongType }),
        ) { entry ->
            val id = entry.arguments?.getLong("id") ?: 0L
            DetailScreen(
                vm = vm,
                couponId = id,
                onBack = { navController.popBackStack() },
                onEdit = { coupon -> navController.navigate("edit/${coupon.id}") },
            )
        }
        composable(
            route = "edit/{id}",
            arguments = listOf(navArgument("id") { type = NavType.LongType }),
        ) { entry ->
            val id = entry.arguments?.getLong("id") ?: 0L
            AddScreen(
                couponId = id,
                onBack = { navController.popBackStack() },
                onSaved = { navController.popBackStack() },
                onOpenSettings = { navController.navigate("settings") },
            )
        }
        composable("settings") {
            SettingsScreen(onBack = { navController.popBackStack() })
        }
    }
}
