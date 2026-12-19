package com.discount.coupon.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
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

private data class MainDestination(
    val route: String,
    val label: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
)

@Composable
fun DiscountNavHost(vm: AppViewModel) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val destinations = listOf(
        MainDestination("home", "首页", Icons.Rounded.Home),
        MainDestination("savings", "省钱", Icons.Rounded.Savings),
        MainDestination("funds", "基金", Icons.Rounded.AccountBalance),
        MainDestination("charts", "统计", Icons.Rounded.BarChart),
    )
    val showBottomBar = destinations.any { it.route == currentRoute }

    Scaffold(
        containerColor = Color.Transparent,
        bottomBar = {
            if (showBottomBar) {
                Surface(
                    modifier = Modifier
                        .padding(start = 14.dp, end = 14.dp, bottom = 8.dp)
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    Color(0xFF1B3155).copy(alpha = 0.98f),
                                    Color(0xFF101D35).copy(alpha = 0.98f),
                                    Color(0xFF211D43).copy(alpha = 0.98f),
                                )
                            ),
                            RoundedCornerShape(25.dp)
                        ),
                    shape = RoundedCornerShape(25.dp),
                    color = Color.Transparent,
                    border = BorderStroke(1.dp, Color(0xFF71D9FF).copy(alpha = 0.30f)),
                    shadowElevation = 20.dp,
                ) {
                    NavigationBar(
                        containerColor = Color.Transparent,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        tonalElevation = 0.dp,
                    ) {
                        destinations.forEach { destination ->
                            val selected = currentRoute == destination.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    if (!selected) {
                                        navController.navigate(destination.route) {
                                            popUpTo(navController.graph.startDestinationId) {
                                                saveState = true
                                            }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = destination.icon,
                                        contentDescription = destination.label,
                                    )
                                },
                                label = { Text(destination.label) },
                                alwaysShowLabel = true,
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = Color(0xFF8BE7FF),
                                    selectedTextColor = Color(0xFF8BE7FF),
                                    indicatorColor = Color(0xFF5BCFFF).copy(alpha = 0.18f),
                                    unselectedIconColor = Color(0xFF91A5C5),
                                    unselectedTextColor = Color(0xFF91A5C5),
                                ),
                            )
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = "home",
            modifier = Modifier.padding(innerPadding),
        ) {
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
}
