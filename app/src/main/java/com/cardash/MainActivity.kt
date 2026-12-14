package com.cardash

import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.mutableIntStateOf
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.cardash.ui.CarDashApp
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    companion object {
        const val EXTRA_CAR = "from_car"
    }

    private val resume = mutableIntStateOf(0)
    private var applied: Triple<Boolean, Boolean, Float>? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        @Suppress("DEPRECATION")
        window.statusBarColor = Color.BLACK
        @Suppress("DEPRECATION")
        window.navigationBarColor = Color.BLACK
        handleCar(intent)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (Build.VERSION.SDK_INT >= 28) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        hideBars()

        setContent { CarDashApp(resume.intValue) }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                CarState.ui.collect { applyWindow(it) }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleCar(intent)
    }

    private fun handleCar(i: Intent?) {
        if (i?.getBooleanExtra(EXTRA_CAR, false) == true) {
            CarState.set { it.copy(carConnected = true) }
        }
    }

    /** Full screen: hide the status bar and navigation bar (swipe from an edge to peek). */
    private fun hideBars() {
        val c = WindowInsetsControllerCompat(window, window.decorView)
        c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        c.hide(WindowInsetsCompat.Type.systemBars())
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideBars()
    }

    override fun onResume() {
        super.onResume()
        hideBars()
        resume.intValue++
        Actions.startDrive(this)
    }

    override fun onStop() {
        super.onStop()
        if (!CarState.ui.value.carConnected && !isChangingConfigurations) {
            stopService(Intent(this, DriveService::class.java))
        }
    }

    /** Screen stays on in the car, shows over the lock screen, and dims at night. */
    private fun applyWindow(ui: CarUi) {
        val keepOn = ui.carConnected || ui.driving || ui.nav.active
        val overLock = ui.carConnected
        val bright = if (ui.weather?.isDay == false) 0.35f
        else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        val next = Triple(keepOn, overLock, bright)
        if (next == applied) return
        applied = next

        if (keepOn) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(overLock)
            setTurnScreenOn(overLock)
        } else {
            @Suppress("DEPRECATION")
            val f = WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            if (overLock) window.addFlags(f) else window.clearFlags(f)
        }

        val lp = window.attributes
        lp.screenBrightness = bright
        window.attributes = lp
    }
}
