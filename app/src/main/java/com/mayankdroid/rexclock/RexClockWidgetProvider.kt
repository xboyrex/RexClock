package com.mayankdroid.rexclock

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.provider.AlarmClock
import android.widget.RemoteViews
import java.util.Calendar
import java.util.concurrent.Executors

class RexClockWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val pending = goAsync()
        renderExecutor.execute {
            try {
                updateWidgetsNow(context, appWidgetManager, appWidgetIds)
                scheduleNextMinuteTick(context)
            } finally {
                pending.finish()
            }
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        val pending = goAsync()
        renderExecutor.execute {
            try {
                updateWidgetsNow(context, appWidgetManager, intArrayOf(appWidgetId))
            } finally {
                pending.finish()
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_TOGGLE_INK -> {
                ClockPrefs.toggleDarkInk(context)
                val pending = goAsync()
                renderExecutor.execute {
                    try { updateAllLiveSync(context) } finally { pending.finish() }
                }
            }
            ACTION_TICK,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_DATE_CHANGED,
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_USER_PRESENT,
            Intent.ACTION_SCREEN_ON -> {
                val pending = goAsync()
                renderExecutor.execute {
                    try { updateAllLiveSync(context) } finally { pending.finish() }
                }
            }
        }
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        cancelMinuteTick(context)
    }

    companion object {
        const val ACTION_TICK = "com.mayankdroid.rexclock.ACTION_TICK"
        const val ACTION_TOGGLE_INK = "com.mayankdroid.rexclock.ACTION_TOGGLE_INK"

        private val renderExecutor = Executors.newSingleThreadExecutor()

        fun readBatteryPercent(context: Context): Int {
            val status = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val level = status?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = status?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
            return if (level >= 0 && scale > 0) ((level * 100) / scale).coerceIn(0, 100) else 100
        }

        fun canScheduleExact(context: Context): Boolean {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
            val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            return am.canScheduleExactAlarms()
        }

        fun hasPlacedWidgets(context: Context): Boolean {
            val manager = AppWidgetManager.getInstance(context)
            return manager.getAppWidgetIds(ComponentName(context, RexClockWidgetProvider::class.java)).isNotEmpty()
        }

        fun updateAllLive(context: Context) {
            val appCtx = context.applicationContext
            renderExecutor.execute { updateAllLiveSync(appCtx) }
        }

        private fun updateAllLiveSync(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, RexClockWidgetProvider::class.java))
            if (ids.isNotEmpty()) {
                updateWidgetsNow(context, manager, ids)
                scheduleNextMinuteTick(context)
            }
        }

        private fun updateWidgetsNow(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
            val style = ClockPrefs.getStyle(context)
            val cal = Calendar.getInstance()
            val batteryPct = if (ClockPrefs.showBattery(context)) readBatteryPercent(context) else null

            val density = context.resources.displayMetrics.density
            val dpiScale = (density / 3f).coerceIn(0.85f, 1.10f)

            val bmp = ClockRenderer.render(
                context = context,
                style = style,
                calendar = cal,
                is24Hour = ClockPrefs.is24Hour(context),
                accentColor = ClockPrefs.getAccentColor(context),
                darkInk = ClockPrefs.isDarkInk(context),
                showDate = ClockPrefs.showDate(context),
                batteryPercent = batteryPct,
                glassCard = ClockPrefs.isGlassCard(context),
                dropShadow = ClockPrefs.hasShadow(context),
                align = ClockPrefs.getAlign(context),
                userScalePct = ClockPrefs.getScalePct(context),
                opacityPct = ClockPrefs.getOpacityPct(context),
                renderScale = dpiScale
            )

            val clickIntent = buildClickIntent(context, style)
            for (id in appWidgetIds) {
                val views = RemoteViews(context.packageName, R.layout.widget_canvas)
                views.setImageViewBitmap(R.id.img_widget_canvas, bmp)
                views.setOnClickPendingIntent(R.id.img_widget_canvas, clickIntent)
                manager.updateAppWidget(id, views)
            }
        }

        private fun buildClickIntent(context: Context, style: ClockStyle): PendingIntent {
            val action = ClockPrefs.getTapAction(context)
            return when {
                action == TapAction.TOGGLE_INK && style == ClockStyle.DOODLE -> {
                    PendingIntent.getBroadcast(
                        context, 1001,
                        Intent(context, RexClockWidgetProvider::class.java).apply { this.action = ACTION_TOGGLE_INK },
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                }
                action == TapAction.OPEN_AOD -> {
                    PendingIntent.getActivity(
                        context, 2002,
                        Intent(context, LockScreenClockActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                        },
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                }
                action == TapAction.OPEN_ALARM -> {
                    val alarmIntent = Intent(AlarmClock.ACTION_SHOW_ALARMS).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK
                    }
                    PendingIntent.getActivity(
                        context, 2003, alarmIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                }
                else -> {
                    PendingIntent.getActivity(
                        context, 2001,
                        Intent(context, MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                        },
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                }
            }
        }

        private fun scheduleNextMinuteTick(context: Context) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val triggerAt = ((System.currentTimeMillis() / 60_000L) + 1L) * 60_000L
            val pi = tickPendingIntent(context)
            if (canScheduleExact(context)) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt + 50L, pi)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt + 50L, pi)
            }
        }

        private fun cancelMinuteTick(context: Context) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            alarmManager.cancel(tickPendingIntent(context))
        }

        private fun tickPendingIntent(context: Context): PendingIntent {
            val intent = Intent(context, RexClockWidgetProvider::class.java).apply { action = ACTION_TICK }
            return PendingIntent.getBroadcast(
                context, 3001, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
    }
}
