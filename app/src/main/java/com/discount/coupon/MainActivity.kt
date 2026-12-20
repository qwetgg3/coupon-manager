package com.discount.coupon

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.activity.viewModels
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.discount.coupon.ui.AppViewModel
import com.discount.coupon.ui.screens.liquidGlassBackdrop
import com.discount.coupon.ui.DiscountNavHost
import com.discount.coupon.ui.theme.DiscountTheme

class MainActivity : ComponentActivity() {

    private val viewModel: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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
                            // Draw the animated glass atmosphere across the full edge-to-edge
                            // window, including the formerly blank area above the screen content.
                            modifier = Modifier.fillMaxSize().liquidGlassBackdrop(),
                            color = androidx.compose.ui.graphics.Color.Transparent,
                        ) {
                            DiscountNavHost(viewModel)
                        }
                    }
                }
            }
        }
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

    private fun hideStatusBarIcons() {
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.statusBars())
            systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }
}
