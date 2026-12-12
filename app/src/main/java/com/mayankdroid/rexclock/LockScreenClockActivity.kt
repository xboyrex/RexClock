package com.mayankdroid.rexclock

import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.appcompat.app.AppCompatActivity
import java.util.Calendar
import kotlin.random.Random

class LockScreenClockActivity : AppCompatActivity() {

    private lateinit var clockView: ImageView
    private val handler = Handler(Looper.getMainLooper())

    private val ticker = object : Runnable {
        override fun run() {
            renderClock()
            val delay = 60_000L - (System.currentTimeMillis() % 60_000L) + 150L
            handler.postDelayed(this, delay)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_FULLSCREEN
                or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        )

        val root = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            setOnClickListener { finish() }
        }

        clockView = ImageView(this).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            val pad = (20 * resources.displayMetrics.density).toInt()
            setPadding(pad, pad, pad, pad)
        }
        root.addView(clockView, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ))
        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        handler.removeCallbacksAndMessages(null)
        handler.post(ticker)
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacksAndMessages(null)
    }

    private fun renderClock() {
        val style = ClockPrefs.getStyle(this)
        val bmp = ClockRenderer.render(
            context = this,
            style = style,
            calendar = Calendar.getInstance(),
            is24Hour = ClockPrefs.is24Hour(this),
            accentColor = ClockPrefs.getAccentColor(this),
            darkInk = false,
            showDate = ClockPrefs.showDate(this),
            batteryPercent = if (ClockPrefs.showBattery(this)) RexClockWidgetProvider.readBatteryPercent(this) else null,
            glassCard = false,
            dropShadow = false,
            align = ClockPrefs.getAlign(this),
            userScalePct = ClockPrefs.getScalePct(this),
            opacityPct = ClockPrefs.getOpacityPct(this),
            renderScale = 1f
        )
        clockView.setImageBitmap(bmp)
        clockView.translationX = Random.nextInt(-10, 11).toFloat()
        clockView.translationY = Random.nextInt(-18, 19).toFloat()
    }
}
