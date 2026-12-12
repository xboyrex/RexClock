package com.mayankdroid.rexclock

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.net.Uri
import java.util.Calendar

object WallpaperStudio {

    val BUILTIN_NAMES = arrayOf("Crimson Mesh", "Midnight Aurora", "Carbon Grid", "Pure AMOLED")

    fun loadBackgroundBitmap(context: Context, reqW: Int = 1080, reqH: Int = 2340): Bitmap {
        val uriStr = ClockPrefs.getWallpaperUri(context)
        if (!uriStr.isNullOrBlank()) {
            decodeSampledUri(context, Uri.parse(uriStr), reqW, reqH)?.let { return it }
        }
        return generateBuiltinWallpaper(ClockPrefs.getBuiltinBgIndex(context), reqW, reqH)
    }

    private fun decodeSampledUri(context: Context, uri: Uri, reqW: Int, reqH: Int): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var inSample = 1
            while ((bounds.outWidth / inSample) > reqW * 2 || (bounds.outHeight / inSample) > reqH * 2) {
                inSample *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = inSample }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            }
        } catch (_: Exception) {
            null
        }
    }

    fun generateBuiltinWallpaper(index: Int, w: Int = 720, h: Int = 1560): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        when (index % 4) {
            0 -> {
                // Crimson Mesh
                c.drawColor(Color.parseColor("#070609"))
                val p1 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(w * 0.2f, h * 0.25f, w * 0.85f,
                        Color.parseColor("#99ED4956"), Color.TRANSPARENT, Shader.TileMode.CLAMP)
                }
                val p2 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(w * 0.85f, h * 0.72f, w * 0.9f,
                        Color.parseColor("#665B2EFF"), Color.TRANSPARENT, Shader.TileMode.CLAMP)
                }
                c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p1)
                c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p2)
            }
            1 -> {
                // Midnight Aurora
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(),
                        intArrayOf(Color.parseColor("#040814"), Color.parseColor("#0B2447"), Color.parseColor("#06141B")),
                        null, Shader.TileMode.CLAMP)
                }
                c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
                val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(w * 0.65f, h * 0.35f, w * 0.8f,
                        Color.parseColor("#5500E5FF"), Color.TRANSPARENT, Shader.TileMode.CLAMP)
                }
                c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), glow)
            }
            2 -> {
                // Carbon Grid
                c.drawColor(Color.parseColor("#0A0A0D"))
                val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(24, 255, 255, 255)
                    strokeWidth = 2f
                }
                val step = w / 12f
                var x = 0f
                while (x < w) { c.drawLine(x, 0f, x, h.toFloat(), line); x += step }
                var y = 0f
                while (y < h) { c.drawLine(0f, y, w.toFloat(), y, line); y += step }
                val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(w * 0.5f, h * 0.28f, w * 0.75f,
                        Color.parseColor("#44ED4956"), Color.TRANSPARENT, Shader.TileMode.CLAMP)
                }
                c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), glow)
            }
            else -> {
                // Pure AMOLED
                c.drawColor(Color.BLACK)
            }
        }
        return bmp
    }

    /** Composites full phone wallpaper (center-cropped to target resolution) + dimmer + optional baked clock. */
    fun composeFullWallpaper(
        context: Context,
        style: ClockStyle,
        includeClock: Boolean,
        targetW: Int = 1080,
        targetH: Int = 2340
    ): Bitmap {
        val out = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val bg = loadBackgroundBitmap(context, targetW, targetH)

        // Center-crop background
        val scale = maxOf(targetW.toFloat() / bg.width, targetH.toFloat() / bg.height)
        val dw = bg.width * scale
        val dh = bg.height * scale
        val left = (targetW - dw) / 2f
        val top = (targetH - dh) / 2f
        canvas.drawBitmap(bg, null, RectF(left, top, left + dw, top + dh), Paint(Paint.FILTER_BITMAP_FLAG))

        // Wallpaper dimmer scrim
        val dimAlpha = ((ClockPrefs.getDimmerPct(context) / 100f) * 255).toInt().coerceIn(0, 200)
        if (dimAlpha > 0) {
            canvas.drawColor(Color.argb(dimAlpha, 0, 0, 0))
        }

        if (includeClock) {
            val batt = if (ClockPrefs.showBattery(context)) RexClockWidgetProvider.readBatteryPercent(context) else null
            val clockBmp = ClockRenderer.render(
                context = context,
                style = style,
                calendar = Calendar.getInstance(),
                is24Hour = ClockPrefs.is24Hour(context),
                accentColor = ClockPrefs.getAccentColor(context),
                darkInk = ClockPrefs.isDarkInk(context),
                showDate = ClockPrefs.showDate(context),
                batteryPercent = batt,
                glassCard = ClockPrefs.isGlassCard(context),
                dropShadow = ClockPrefs.hasShadow(context),
                align = ClockPrefs.getAlign(context),
                userScalePct = ClockPrefs.getScalePct(context),
                opacityPct = ClockPrefs.getOpacityPct(context),
                renderScale = 1f
            )
            val cw = targetW * 0.94f
            val ch = cw * (clockBmp.height.toFloat() / clockBmp.width.toFloat())
            val yPct = ClockPrefs.getYOffsetPct(context) / 100f
            val minY = targetH * 0.08f
            val maxY = targetH * 0.62f
            val cy = minY + (maxY - minY) * yPct
            val cx = (targetW - cw) / 2f
            canvas.drawBitmap(clockBmp, null, RectF(cx, cy, cx + cw, cy + ch), Paint(Paint.FILTER_BITMAP_FLAG))
            clockBmp.recycle()
        }
        return out
    }
}
