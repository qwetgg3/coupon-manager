package com.discount.coupon.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import com.discount.coupon.ui.screens.rememberGlassLight
import com.discount.coupon.ui.screens.rememberRainGlassOverlay
import com.discount.coupon.ui.components.GradientText

private data class MainDestination(
    val route: String,
    val label: String,
    val icon: ImageVector,
)

@Composable
fun DiscountNavHost(
    vm: AppViewModel,
    notificationCouponId: Long? = null,
    onNotificationNavigationHandled: () -> Unit = {},
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    LaunchedEffect(notificationCouponId, currentRoute) {
        val couponId = notificationCouponId
        if (couponId != null && currentRoute != null) {
            if (currentRoute != "home") {
                navController.popBackStack("home", inclusive = false)
            }
            navController.navigate("detail/$couponId") {
                launchSingleTop = true
            }
            onNotificationNavigationHandled()
        }
    }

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
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(start = 14.dp, end = 14.dp, bottom = 10.dp),
                    shape = RoundedCornerShape(29.dp),
                    color = Color.White.copy(alpha = 0.74f),
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp, Color.White.copy(alpha = 0.96f)
                    ),
                    shadowElevation = 24.dp,
                ) {
                    Row(
                        modifier = Modifier
                            .padding(6.dp)
                            .then(rememberGlassLight(Color(0xFF3985C8)))
                            .background(
                                Brush.linearGradient(
                                    listOf(Color.White.copy(alpha = 0.16f), Color(0xFFE9F2FF).copy(alpha = 0.20f), Color(0xFFF0E9FF).copy(alpha = 0.16f))
                                )
                            ),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        destinations.forEach { destination ->
                            val selected = currentRoute == destination.route
                            val iconScale by animateFloatAsState(
                                targetValue = if (selected) 1.10f else 1f,
                                animationSpec = spring(dampingRatio = 0.62f, stiffness = 420f),
                                label = "navigation-icon-scale",
                            )
                            val iconTint by animateColorAsState(
                                targetValue = if (selected) Color(0xFF2469C9) else Color(0xFF71829A),
                                animationSpec = androidx.compose.animation.core.tween(220),
                                label = "navigation-icon-tint",
                            )
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(62.dp)
                                    .clickable {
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
                                shape = RoundedCornerShape(21.dp),
                                color = if (selected) Color.White.copy(alpha = 0.78f) else Color.Transparent,
                                border = if (selected) androidx.compose.foundation.BorderStroke(
                                    1.dp, Color.White.copy(alpha = 0.98f)
                                ) else null,
                                shadowElevation = if (selected) 11.dp else 0.dp,
                            ) {
                                Column(
                                    modifier = Modifier
                                        .background(
                                            if (selected) {
                                                Brush.linearGradient(
                                                    colors = listOf(
                                                        Color(0xFFFFFFFF),
                                                        Color(0xFFDCEBFF),
                                                        Color(0xFFECE4FF),
                                                        Color(0xFFE1F8F3),
                                                    ),
                                                    start = androidx.compose.ui.geometry.Offset.Zero,
                                                    end = androidx.compose.ui.geometry.Offset(0f, 150f),
                                                )
                                            } else {
                                                Brush.linearGradient(
                                                    listOf(Color.Transparent, Color.Transparent)
                                                )
                                            }
                                        )
                                        .then(if (selected) rememberGlassLight(Color(0xFF3985C8)) else Modifier)
                                        .padding(vertical = 7.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                ) {
                                    Icon(
                                        imageVector = destination.icon,
                                        contentDescription = destination.label,
                                        tint = iconTint,
                                        modifier = Modifier.graphicsLayer {
                                            scaleX = iconScale
                                            scaleY = iconScale
                                        },
                                    )
                                    if (selected) {
                                        GradientText(
                                            text = destination.label,
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontSize = 13.sp,
                                                lineHeight = 18.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                            ),
                                            maxLines = 1,
                                        )
                                    } else {
                                        Text(
                                            text = destination.label,
                                            color = Color(0xFF71829A),
                                            fontSize = 13.sp,
                                            lineHeight = 18.sp,
                                            fontWeight = FontWeight.Medium,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = "home",
            modifier = Modifier
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .windowInsetsPadding(WindowInsets.displayCutout),
            enterTransition = {
                fadeIn(animationSpec = tween(260)) +
                    slideInHorizontally(
                        initialOffsetX = { width -> width / 18 },
                        animationSpec = tween(300),
                    )
            },
            exitTransition = {
                fadeOut(animationSpec = tween(170)) +
                    slideOutHorizontally(
                        targetOffsetX = { width -> -width / 28 },
                        animationSpec = tween(170),
                    )
            },
            popEnterTransition = {
                fadeIn(animationSpec = tween(260)) +
                    slideInHorizontally(
                        initialOffsetX = { width -> -width / 22 },
                        animationSpec = tween(300),
                    )
            },
            popExitTransition = {
                fadeOut(animationSpec = tween(170)) +
                    slideOutHorizontally(
                        targetOffsetX = { width -> width / 28 },
                        animationSpec = tween(170),
                    )
            },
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
        // Shared foreground crystal rain across every destination, with identical animation timing.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(rememberRainGlassOverlay())
        )
    }
}
