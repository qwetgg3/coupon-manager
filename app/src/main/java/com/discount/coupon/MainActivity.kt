package com.discount.coupon

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.activity.viewModels
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.discount.coupon.ui.AppViewModel
import com.discount.coupon.ui.screens.liquidGlassBackdrop
import com.discount.coupon.ui.DiscountNavHost
import com.discount.coupon.ui.theme.DiscountTheme

class MainActivity : ComponentActivity() {

    private val viewModel: AppViewModel by viewModels()
    private var notificationCouponId by mutableStateOf<Long?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        notificationCouponId = intent?.getLongExtra(EXTRA_COUPON_ID, -1L)
            ?.takeIf { it > 0L }
        requestNotificationPermissionIfNeeded()
        enableEdgeToEdge()
        hideStatusBarIcons()
        setContent {
            DiscountTheme(darkTheme = false) {
                // Scale the complete Compose UI proportionally on compact displays.
                // The system-bar insets remain physical-pixel accurate.
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val baseWidth = 393.dp
                    val baseHeight = 852.dp
                    val uiScale = minOf(
                        maxWidth / baseWidth,
                        maxHeight / baseHeight,
                    ).coerceIn(0.92f, 1.0f)
                    val currentDensity = LocalDensity.current
                    CompositionLocalProvider(
                        LocalDensity provides Density(
                            density = currentDensity.density * uiScale,
                            fontScale = currentDensity.fontScale,
                        )
                    ) {
                        Surface(
                            modifier = Modifier.fillMaxSize().liquidGlassBackdrop(),
                            color = androidx.compose.ui.graphics.Color.Transparent,
                        ) {
                            DiscountNavHost(
                                vm = viewModel,
                                notificationCouponId = notificationCouponId,
                                onNotificationNavigationHandled = {
                                    notificationCouponId = null
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        notificationCouponId = intent.getLongExtra(EXTRA_COUPON_ID, -1L)
            .takeIf { it > 0L }
    }

    override fun onResume() {
        super.onResume()
        hideStatusBarIcons()
        viewModel.refreshExpiry()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideStatusBarIcons()
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        ) return

        val preferences = getSharedPreferences("app_permissions", MODE_PRIVATE)
        if (preferences.getBoolean("notification_permission_requested", false)) return

        preferences.edit()
            .putBoolean("notification_permission_requested", true)
            .apply()
        requestPermissions(
            arrayOf(Manifest.permission.POST_NOTIFICATIONS),
            REQUEST_NOTIFICATION_PERMISSION,
        )
    }

    private fun hideStatusBarIcons() {
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.statusBars())
            systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    companion object {
        const val EXTRA_COUPON_ID = "com.discount.coupon.EXTRA_COUPON_ID"
        private const val REQUEST_NOTIFICATION_PERMISSION = 1201
    }
}
