package com.mayankdroid.rexclock

import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.service.dreams.DreamService
import android.widget.FrameLayout
import android.widget.ImageView
import java.util.Calendar
import kotlin.random.Random

class RexClockDreamService : DreamService() {

    private lateinit var clockView: ImageView
    private val handler = Handler(Looper.getMainLooper())

    private val ticker = object : Runnable {
        override fun run() {
            updateClock()
            val delay = 60_000L - (System.currentTimeMillis() % 60_000L) + 200L
            handler.postDelayed(this, delay)
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        isInteractive = false
        isFullscreen = true
        isScreenBright = false

        val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        clockView = ImageView(this).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            val pad = (24 * resources.displayMetrics.density).toInt()
            setPadding(pad, pad, pad, pad)
        }
        root.addView(clockView)
        setContentView(root)
    }

    override fun onDreamingStarted() {
        super.onDreamingStarted()
        handler.post(ticker)
    }

    override fun onDreamingStopped() {
        super.onDreamingStopped()
        handler.removeCallbacksAndMessages(null)
    }

    private fun updateClock() {
        val bmp = ClockRenderer.render(
            context = this,
            style = ClockPrefs.getStyle(this),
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
        clockView.translationX = Random.nextInt(-12, 13).toFloat()
        clockView.translationY = Random.nextInt(-20, 21).toFloat()
    }
}
