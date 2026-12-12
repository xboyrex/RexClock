package com.mayankdroid.rexclock

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

object ClockRenderer {

    private val fontCache = ConcurrentHashMap<String, Typeface>()

    private val DOT_GLYPHS: Map<Char, Array<String>> = mapOf(
        '0' to arrayOf("01110", "10001", "10011", "10101", "11001", "10001", "01110"),
        '1' to arrayOf("00100", "01100", "00100", "00100", "00100", "00100", "01110"),
        '2' to arrayOf("01110", "10001", "00001", "00110", "01000", "10000", "11111"),
        '3' to arrayOf("11110", "00001", "00001", "01110", "00001", "00001", "11110"),
        '4' to arrayOf("00010", "00110", "01010", "10010", "11111", "00010", "00010"),
        '5' to arrayOf("11111", "10000", "11110", "00001", "00001", "10001", "01110"),
        '6' to arrayOf("01110", "10000", "11110", "10001", "10001", "10001", "01110"),
        '7' to arrayOf("11111", "00001", "00010", "00100", "01000", "01000", "01000"),
        '8' to arrayOf("01110", "10001", "10001", "01110", "10001", "10001", "01110"),
        '9' to arrayOf("01110", "10001", "10001", "01111", "00001", "00010", "01100"),
        ':' to arrayOf("00000", "00100", "00100", "00000", "00100", "00100", "00000")
    )

    // 7-segment bitmask: A(top), B(tr), C(br), D(bot), E(bl), F(tl), G(mid)
    private val SEG_MASKS = mapOf(
        '0' to booleanArrayOf(true, true, true, true, true, true, false),
        '1' to booleanArrayOf(false, true, true, false, false, false, false),
        '2' to booleanArrayOf(true, true, false, true, true, false, true),
        '3' to booleanArrayOf(true, true, true, true, false, false, true),
        '4' to booleanArrayOf(false, true, true, false, false, true, true),
        '5' to booleanArrayOf(true, false, true, true, false, true, true),
        '6' to booleanArrayOf(true, false, true, true, true, true, true),
        '7' to booleanArrayOf(true, true, true, false, false, false, false),
        '8' to booleanArrayOf(true, true, true, true, true, true, true),
        '9' to booleanArrayOf(true, true, true, true, false, true, true)
    )

    private fun font(c: Context, name: String): Typeface {
        return fontCache.getOrPut(name) {
            try {
                Typeface.createFromAsset(c.assets, "fonts/$name")
            } catch (_: Exception) {
                Typeface.DEFAULT_BOLD
            }
        }
    }

    fun render(
        context: Context,
        style: ClockStyle,
        calendar: Calendar,
        is24Hour: Boolean,
        accentColor: Int,
        darkInk: Boolean,
        showDate: Boolean,
        batteryPercent: Int?,
        glassCard: Boolean,
        dropShadow: Boolean,
        align: ClockAlign = ClockAlign.CENTER,
        userScalePct: Int = 100,
        opacityPct: Int = 100,
        renderScale: Float = 1f
    ): Bitmap {
        val baseW = 1200f
        val baseH = 540f
        val w = (baseW * renderScale).toInt().coerceAtLeast(320)
        val h = (baseH * renderScale).toInt().coerceAtLeast(144)
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.scale(renderScale, renderScale)

        if (glassCard) {
            drawGlassBackdrop(canvas, baseW, baseH, dark = !(style == ClockStyle.DOODLE && darkInk))
        }

        val scaleFactor = (userScalePct / 100f).coerceIn(0.75f, 1.15f)
        val maxSafeShift = (72f / scaleFactor).coerceAtMost(72f)
        val shiftX = when (align) {
            ClockAlign.LEFT -> -maxSafeShift
            ClockAlign.CENTER -> 0f
            ClockAlign.RIGHT -> maxSafeShift
        }

        val effectiveAlpha = ((opacityPct / 100f) * 255).toInt().coerceIn(90, 255)
        val tintedColor = Color.argb(
            effectiveAlpha,
            Color.red(accentColor),
            Color.green(accentColor),
            Color.blue(accentColor)
        )

        canvas.save()
        canvas.translate(baseW / 2f + shiftX, baseH / 2f)
        canvas.scale(scaleFactor, scaleFactor)
        canvas.translate(-baseW / 2f, -baseH / 2f)

        when (style) {
            ClockStyle.DOODLE -> drawDoodleExactSafe(context, canvas, calendar, is24Hour, tintedColor, darkInk, showDate, batteryPercent, dropShadow)
            ClockStyle.ONEPLUS -> drawOnePlusOxygen(context, canvas, calendar, is24Hour, tintedColor, showDate, batteryPercent, dropShadow)
            ClockStyle.NOTHING_DOT -> drawNothingDot(context, canvas, calendar, is24Hour, tintedColor, showDate, batteryPercent, dropShadow)
            ClockStyle.RETRO_FLIP -> drawRetroFlip(context, canvas, calendar, is24Hour, tintedColor, showDate, batteryPercent, dropShadow)
            ClockStyle.NEON_CYBER -> drawNeonCyber(context, canvas, calendar, is24Hour, tintedColor, showDate, batteryPercent)
            ClockStyle.ANALOG_SWISS -> drawAnalogSwiss(context, canvas, calendar, is24Hour, tintedColor, showDate, batteryPercent, dropShadow)
            ClockStyle.SEVEN_SEG -> drawSevenSeg(context, canvas, calendar, is24Hour, tintedColor, showDate, batteryPercent, dropShadow)
            ClockStyle.WORD_TYPO -> drawMagazineSplit(context, canvas, calendar, is24Hour, tintedColor, showDate, batteryPercent, dropShadow)
            ClockStyle.RING_CHRONO -> drawRingChrono(context, canvas, calendar, is24Hour, tintedColor, showDate, batteryPercent, dropShadow)
            ClockStyle.GLASS_PILL -> drawFrostedBento(context, canvas, calendar, is24Hour, tintedColor, showDate, batteryPercent)
            ClockStyle.OUTLINE_POP -> drawOutlinePop(context, canvas, calendar, is24Hour, tintedColor, showDate, batteryPercent)
            ClockStyle.MATRIX_BAR -> drawAccentBar(context, canvas, calendar, is24Hour, tintedColor, showDate, batteryPercent, dropShadow)
        }

        canvas.restore()
        return bitmap
    }

    private fun drawGlassBackdrop(canvas: Canvas, w: Float, h: Float, dark: Boolean) {
        val rect = RectF(24f, 24f, w - 24f, h - 24f)
        canvas.drawRoundRect(rect, 48f, 48f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (dark) Color.argb(175, 14, 14, 18) else Color.argb(195, 244, 244, 248)
        })
        canvas.drawRoundRect(rect, 48f, 48f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
            color = if (dark) Color.argb(55, 255, 255, 255) else Color.argb(55, 0, 0, 0)
        })
    }

    private fun applyShadow(paint: Paint, enabled: Boolean, radius: Float = 12f) {
        if (enabled) {
            paint.setShadowLayer(radius, 0f, radius * 0.45f, Color.argb(155, 0, 0, 0))
        }
    }

    // 1. DOODLE ART — 100% Pixel-Exact Original Staggered Layout (Zero Clipping)
    private fun drawDoodleExactSafe(
        context: Context, canvas: Canvas, calendar: Calendar, is24Hour: Boolean,
        accentColor: Int, darkInk: Boolean, showDate: Boolean, batteryPercent: Int?, dropShadow: Boolean
    ) {
        val inkColor = if (darkInk) Color.argb(Color.alpha(accentColor), 0, 0, 0) else accentColor
        val tintPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = PorterDuffColorFilter(inkColor, PorterDuff.Mode.SRC_IN)
        }

        val hour24 = calendar.get(Calendar.HOUR_OF_DAY)
        val hour12 = calendar.get(Calendar.HOUR).let { if (it == 0) 12 else it }
        val hourIdx = if (is24Hour) hour24 else hour12
        val minute = calendar.get(Calendar.MINUTE)
        val dayOfMonth = calendar.get(Calendar.DAY_OF_MONTH)
        val dayOfWeek = calendar.get(Calendar.DAY_OF_WEEK) - 1
        val month = calendar.get(Calendar.MONTH) + 1

        val hourBmp = loadAsset(context, "clock/hour/shi_$hourIdx.png")
        val dotsBmp = loadAsset(context, "clock/dots.png")
        val minBmp = loadAsset(context, "clock/minute/fen_$minute.png")
        val hayBmp = loadAsset(context, "clock/hay.png")
        val dateBmp = loadAsset(context, "clock/date/ri_$dayOfMonth.png")
        val dayBmp = loadAsset(context, "clock/day/xq_$dayOfWeek.png")
        val monthBmp = loadAsset(context, "clock/month/yue_$month.png")

        if (hourBmp != null && minBmp != null) {
            hayBmp?.let { drawScaled(canvas, it, RectF(164f, 152f, 344f, 364f), tintPaint); it.recycle() }
            if (showDate) {
                dayBmp?.let { drawScaled(canvas, it, RectF(168f, 326f, 504f, 476f), tintPaint); it.recycle() }
            }
            drawScaled(canvas, hourBmp, RectF(304f, 36f, 578f, 342f), tintPaint)
            dotsBmp?.let { drawScaled(canvas, it, RectF(568f, 98f, 616f, 198f), tintPaint); it.recycle() }
            if (showDate) {
                monthBmp?.let { drawScaled(canvas, it, RectF(624f, 48f, 948f, 154f), tintPaint); it.recycle() }
            }
            drawScaled(canvas, minBmp, RectF(584f, 154f, 858f, 454f), tintPaint)
            if (showDate) {
                dateBmp?.let { drawScaled(canvas, it, RectF(828f, 148f, 994f, 294f), tintPaint); it.recycle() }
            }
            hourBmp.recycle()
            minBmp.recycle()
        }

        if (batteryPercent != null) {
            val bp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = inkColor; textSize = 32f; typeface = font(context, "inter_bold.otf"); textAlign = Paint.Align.RIGHT
            }
            applyShadow(bp, dropShadow && !darkInk, 6f)
            canvas.drawText("BAT $batteryPercent%", 1036f, 472f, bp)
        }
    }

    // 2. ONEPLUS OXYGENOS (Signature Red '1')
    private fun drawOnePlusOxygen(
        c: Context, canvas: Canvas, cal: Calendar, is24h: Boolean,
        color: Int, showDate: Boolean, batt: Int?, shadow: Boolean
    ) {
        val time = formatTime(cal, is24h)
        val semi = font(c, "inter_semibold.otf")
        val onePlusRed = Color.argb(Color.alpha(color), 235, 0, 40)

        val basePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 258f; typeface = semi; letterSpacing = -0.02f
        }
        applyShadow(basePaint, shadow, 12f)

        val totalWidth = basePaint.measureText(time)
        var x = 600f - totalWidth / 2f
        val y = 336f

        for (ch in time) {
            basePaint.color = if (ch == '1') onePlusRed else color
            val s = ch.toString()
            canvas.drawText(s, x, y, basePaint)
            x += basePaint.measureText(s)
        }

        val meta = buildMeta(cal, showDate, batt, "EEE, MMM d")
        if (meta.isNotEmpty()) {
            val dp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color; textSize = 42f; typeface = font(c, "inter_bold.otf"); textAlign = Paint.Align.CENTER
            }
            applyShadow(dp, shadow, 8f)
            canvas.drawText(meta, 600f, 434f, dp)
        }
    }

    // 3. NOTHING OS DOT (5x7 LED Matrix)
    private fun drawNothingDot(
        c: Context, canvas: Canvas, cal: Calendar, is24h: Boolean,
        color: Int, showDate: Boolean, batt: Int?, shadow: Boolean
    ) {
        val timeText = formatTime(cal, is24h)
        val dotOn = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
        val dotOff = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; alpha = 30 }
        val redDot = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = Color.argb(Color.alpha(color), 235, 0, 40)
        }
        applyShadow(dotOn, shadow, 6f)

        val cell = 28f
        val r = 10.5f
        val totalCols = timeText.length * 5 + (timeText.length - 1) * 2
        val startX = (1200f - totalCols * cell) / 2f
        val startY = 98f

        timeText.forEachIndexed { idx, ch ->
            val g = DOT_GLYPHS[ch] ?: return@forEachIndexed
            val ox = startX + idx * 7 * cell
            for (row in 0 until 7) {
                for (col in 0 until 5) {
                    val cx = ox + col * cell + cell / 2f
                    val cy = startY + row * cell + cell / 2f
                    if (g[row][col] == '1') {
                        canvas.drawCircle(cx, cy, r, if (ch == ':') redDot else dotOn)
                    } else if (ch != ':') {
                        canvas.drawCircle(cx, cy, r * 0.36f, dotOff)
                    }
                }
            }
        }

        val mono = font(c, "mono_bold.otf")
        val sub = buildMeta(cal, showDate, batt, "EEE // dd MMM").uppercase(Locale.getDefault())
        if (sub.isNotEmpty()) {
            val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color; textSize = 36f; letterSpacing = 0.16f; typeface = mono; textAlign = Paint.Align.CENTER
            }
            applyShadow(sp, shadow, 8f)
            canvas.drawText(sub, 600f, 412f, sp)
        }
    }

    // 4. MECHANICAL SPLIT-FLAP (3D Shaded AMOLED Tiles + Center Hinge)
    private fun drawRetroFlip(
        c: Context, canvas: Canvas, cal: Calendar, is24h: Boolean,
        color: Int, showDate: Boolean, batt: Int?, shadow: Boolean
    ) {
        val (hh, mm) = splitTime(cal, is24h)
        val black = font(c, "inter_black.otf")
        val mono = font(c, "mono_bold.otf")

        val tileL = RectF(180f, 64f, 575f, 396f)
        val tileR = RectF(625f, 64f, 1020f, 396f)

        val tilePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 64f, 0f, 396f,
                Color.parseColor("#24242C"), Color.parseColor("#111116"), Shader.TileMode.CLAMP)
        }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = 3f; this.color = Color.argb(70, 255, 255, 255)
        }
        val hingePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = Color.argb(220, 0, 0, 0) }
        val pinPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = Color.parseColor("#44444F") }

        listOf(tileL to hh, tileR to mm).forEachIndexed { idx, (rect, num) ->
            canvas.drawRoundRect(rect, 34f, 34f, tilePaint)
            canvas.drawRoundRect(rect, 34f, 34f, strokePaint)

            val numPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color; textSize = 236f; typeface = black; textAlign = Paint.Align.CENTER
            }
            applyShadow(numPaint, shadow, 8f)
            canvas.drawText(num, rect.centerX(), rect.centerY() + 84f, numPaint)

            // Center split hinge
            canvas.drawRect(rect.left, rect.centerY() - 5f, rect.right, rect.centerY() + 5f, hingePaint)
            canvas.drawRoundRect(RectF(rect.left + 12f, rect.centerY() - 18f, rect.left + 26f, rect.centerY() + 18f), 6f, 6f, pinPaint)
            canvas.drawRoundRect(RectF(rect.right - 26f, rect.centerY() - 18f, rect.right - 12f, rect.centerY() + 18f), 6f, 6f, pinPaint)

            val tag = if (idx == 0) {
                if (is24h) "24H" else SimpleDateFormat("a", Locale.getDefault()).format(cal.time).uppercase(Locale.getDefault())
            } else {
                if (batt != null) "$batt%" else SimpleDateFormat("EEE", Locale.getDefault()).format(cal.time).uppercase(Locale.getDefault())
            }
            val tagP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = Color.argb(175, Color.red(color), Color.green(color), Color.blue(color))
                textSize = 26f; typeface = mono
            }
            canvas.drawText(tag, rect.left + 28f, rect.top + 46f, tagP)
        }

        val meta = buildMeta(cal, showDate, batt, "EEEE • MMMM d").uppercase(Locale.getDefault())
        if (meta.isNotEmpty()) {
            val dp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color; textSize = 34f; letterSpacing = 0.14f; typeface = mono; textAlign = Paint.Align.CENTER
            }
            applyShadow(dp, shadow, 8f)
            canvas.drawText(meta, 600f, 468f, dp)
        }
    }

    // 5. CYBERPUNK NEON HUD (Multi-layer Glow + Corner Brackets + Segmented Bar)
    private fun drawNeonCyber(
        c: Context, canvas: Canvas, cal: Calendar, is24h: Boolean,
        color: Int, showDate: Boolean, batt: Int?
    ) {
        val mono = font(c, "mono_bold.otf")
        val neon = if (color == Color.WHITE) Color.parseColor("#00F0FF") else color
        val bracketP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = neon; style = Paint.Style.STROKE; strokeWidth = 6f; strokeCap = Paint.Cap.SQUARE
            setShadowLayer(16f, 0f, 0f, neon)
        }
        // 4 HUD corner brackets
        val l = 140f; val r = 1060f; val t = 64f; val b = 468f; val len = 54f
        canvas.drawLine(l, t, l + len, t, bracketP); canvas.drawLine(l, t, l, t + len, bracketP)
        canvas.drawLine(r, t, r - len, t, bracketP); canvas.drawLine(r, t, r, t + len, bracketP)
        canvas.drawLine(l, b, l + len, b, bracketP); canvas.drawLine(l, b, l, b - len, bracketP)
        canvas.drawLine(r, b, r - len, b, bracketP); canvas.drawLine(r, b, r, b - len, bracketP)

        val time = formatTime(cal, is24h)
        val glowP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = neon; textSize = 230f; typeface = mono; textAlign = Paint.Align.CENTER
            setShadowLayer(32f, 0f, 0f, neon)
        }
        canvas.drawText(time, 600f, 304f, glowP)
        val coreP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = Color.WHITE; textSize = 230f; typeface = mono; textAlign = Paint.Align.CENTER
        }
        canvas.drawText(time, 600f, 304f, coreP)

        // Segmented progress bar (minutes or battery)
        val pct = batt ?: ((cal.get(Calendar.MINUTE) * 100) / 60)
        val segs = 20
        val filled = (pct * segs) / 100
        val barStart = 320f
        val segW = 22f
        val gap = 6f
        for (i in 0 until segs) {
            val sx = barStart + i * (segW + gap)
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = if (i < filled) neon else Color.argb(45, Color.red(neon), Color.green(neon), Color.blue(neon))
            }
            canvas.drawRoundRect(RectF(sx, 356f, sx + segW, 372f), 4f, 4f, p)
        }

        val meta = buildMeta(cal, showDate, batt, "EEE // dd.MM.yy").uppercase(Locale.getDefault())
        if (meta.isNotEmpty()) {
            val mp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = neon; textSize = 32f; letterSpacing = 0.16f; typeface = mono; textAlign = Paint.Align.CENTER
            }
            canvas.drawText(meta, 600f, 434f, mp)
        }
    }

    // 6. SWISS RAILWAY MINIMAL (Vector Analog Watch + Digital Readout)
    private fun drawAnalogSwiss(
        c: Context, canvas: Canvas, cal: Calendar, is24h: Boolean,
        color: Int, showDate: Boolean, batt: Int?, shadow: Boolean
    ) {
        val cx = 360f
        val cy = 270f
        val radius = 195f

        val dialBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = Color.argb(180, 14, 14, 18) }
        val ringP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color; style = Paint.Style.STROKE; strokeWidth = 6f
        }
        canvas.drawCircle(cx, cy, radius, dialBg)
        canvas.drawCircle(cx, cy, radius, ringP)

        // 12 Hour ticks
        for (i in 0 until 12) {
            val ang = (i * 30.0 - 90.0) * PI / 180.0
            val major = i % 3 == 0
            val inner = radius - if (major) 34f else 20f
            val outer = radius - 10f
            val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color; strokeWidth = if (major) 8f else 4f; strokeCap = Paint.Cap.ROUND
            }
            canvas.drawLine(
                (cx + cos(ang) * inner).toFloat(), (cy + sin(ang) * inner).toFloat(),
                (cx + cos(ang) * outer).toFloat(), (cy + sin(ang) * outer).toFloat(), tp
            )
        }

        val hVal = cal.get(Calendar.HOUR)
        val mVal = cal.get(Calendar.MINUTE)
        val hourAng = (((hVal + mVal / 60.0) * 30.0) - 90.0) * PI / 180.0
        val minAng = ((mVal * 6.0) - 90.0) * PI / 180.0

        val hourHand = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color; strokeWidth = 14f; strokeCap = Paint.Cap.ROUND
        }
        val minHand = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color; strokeWidth = 9f; strokeCap = Paint.Cap.ROUND
        }
        canvas.drawLine(cx, cy, (cx + cos(hourAng) * (radius * 0.52f)).toFloat(), (cy + sin(hourAng) * (radius * 0.52f)).toFloat(), hourHand)
        canvas.drawLine(cx, cy, (cx + cos(minAng) * (radius * 0.76f)).toFloat(), (cy + sin(minAng) * (radius * 0.76f)).toFloat(), minHand)

        // Signature Swiss red center dot
        canvas.drawCircle(cx, cy, 13f, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = Color.parseColor("#ED4956") })

        // Right-side digital & date companion
        val rx = 610f
        val timeP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color; textSize = 136f; typeface = font(c, "inter_bold.otf"); letterSpacing = -0.03f
        }
        applyShadow(timeP, shadow, 10f)
        canvas.drawText(formatTime(cal, is24h), rx, 260f, timeP)

        if (showDate) {
            val dayP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = Color.parseColor("#ED4956"); textSize = 44f; typeface = font(c, "inter_bold.otf")
            }
            val dateP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color; textSize = 40f; typeface = font(c, "inter_semibold.otf")
            }
            canvas.drawText(SimpleDateFormat("EEEE", Locale.getDefault()).format(cal.time).uppercase(Locale.getDefault()), rx, 336f, dayP)
            val sub = buildMeta(cal, true, batt, "MMM d, yyyy")
            canvas.drawText(sub, rx, 392f, dateP)
        } else if (batt != null) {
            val bp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color; textSize = 40f; typeface = font(c, "inter_semibold.otf")
            }
            canvas.drawText("BATTERY $batt%", rx, 344f, bp)
        }
    }

    // 7. RETRO CASIO 7-SEGMENT LCD (Custom Polygon Segments + Ghost Unlit Segments)
    private fun drawSevenSeg(
        c: Context, canvas: Canvas, cal: Calendar, is24h: Boolean,
        color: Int, showDate: Boolean, batt: Int?, shadow: Boolean
    ) {
        val (hh, mm) = splitTime(cal, is24h)
        val onP = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
        val offP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = Color.argb(26, Color.red(color), Color.green(color), Color.blue(color))
        }
        applyShadow(onP, shadow, 8f)

        val dw = 148f
        val dh = 264f
        val topY = 92f
        val xs = floatArrayOf(188f, 378f, 650f, 840f)
        val chars = charArrayOf(hh[0], hh[1], mm[0], mm[1])

        for (i in 0 until 4) {
            drawSevenSegDigit(canvas, chars[i], xs[i], topY, dw, dh, onP, offP)
        }

        // Geometric colon squares
        canvas.drawRect(574f, topY + 74f, 604f, topY + 104f, onP)
        canvas.drawRect(574f, topY + 162f, 604f, topY + 192f, onP)

        // Casio pill footer
        val meta = buildMeta(cal, showDate, batt, "EEE  dd-MM-yyyy").uppercase(Locale.getDefault())
        if (meta.isNotEmpty()) {
            val mono = font(c, "mono_bold.otf")
            val mp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color; textSize = 36f; letterSpacing = 0.14f; typeface = mono; textAlign = Paint.Align.CENTER
            }
            val tw = mp.measureText(meta)
            val box = RectF(600f - tw / 2f - 32f, 408f, 600f + tw / 2f + 32f, 470f)
            canvas.drawRoundRect(box, 14f, 14f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE; strokeWidth = 3f; this.color = Color.argb(110, Color.red(color), Color.green(color), Color.blue(color))
            })
            canvas.drawText(meta, 600f, 451f, mp)
        }
    }

    private fun drawSevenSegDigit(
        canvas: Canvas, ch: Char, x: Float, y: Float, w: Float, h: Float, onP: Paint, offP: Paint
    ) {
        val mask = SEG_MASKS[ch] ?: return
        val t = 26f
        val half = h / 2f
        val g = 6f

        fun hSeg(sy: Float, on: Boolean) {
            val path = Path().apply {
                moveTo(x + t * 0.6f + g, sy)
                lineTo(x + w - t * 0.6f - g, sy)
                lineTo(x + w - t * 0.2f - g, sy + t / 2f)
                lineTo(x + w - t * 0.6f - g, sy + t)
                lineTo(x + t * 0.6f + g, sy + t)
                lineTo(x + t * 0.2f + g, sy + t / 2f)
                close()
            }
            canvas.drawPath(path, if (on) onP else offP)
        }

        fun vSeg(sx: Float, sy: Float, len: Float, on: Boolean) {
            val path = Path().apply {
                moveTo(sx + t / 2f, sy + g)
                lineTo(sx + t, sy + t * 0.5f + g)
                lineTo(sx + t, sy + len - t * 0.5f - g)
                lineTo(sx + t / 2f, sy + len - g)
                lineTo(sx, sy + len - t * 0.5f - g)
                lineTo(sx, sy + t * 0.5f + g)
                close()
            }
            canvas.drawPath(path, if (on) onP else offP)
        }

        hSeg(y, mask[0])                         // A
        vSeg(x + w - t, y + t * 0.4f, half - t * 0.4f, mask[1]) // B
        vSeg(x + w - t, y + half, half - t * 0.4f, mask[2])     // C
        hSeg(y + h - t, mask[3])                 // D
        vSeg(x, y + half, half - t * 0.4f, mask[4])             // E
        vSeg(x, y + t * 0.4f, half - t * 0.4f, mask[5])         // F
        hSeg(y + half - t / 2f, mask[6])         // G
    }

    // 8. EDITORIAL MAGAZINE SPLIT (Hollow Outline Hours + Solid Minutes + Angled Accent Ribbon)
    private fun drawMagazineSplit(
        c: Context, canvas: Canvas, cal: Calendar, is24h: Boolean,
        color: Int, showDate: Boolean, batt: Int?, shadow: Boolean
    ) {
        val (hh, mm) = splitTime(cal, is24h)
        val black = font(c, "inter_black.otf")
        val serif = font(c, "palatino_bold.otf")

        val outlineP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color; style = Paint.Style.STROKE; strokeWidth = 7f
            textSize = 310f; typeface = black; letterSpacing = -0.05f; textAlign = Paint.Align.RIGHT
        }
        val solidP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color; textSize = 310f; typeface = black; letterSpacing = -0.05f; textAlign = Paint.Align.LEFT
        }
        applyShadow(solidP, shadow, 12f)
        canvas.drawText(hh, 594f, 344f, outlineP)
        canvas.drawText(mm, 590f, 344f, solidP)

        if (showDate) {
            val day = SimpleDateFormat("EEEE", Locale.getDefault()).format(cal.time)
            canvas.save()
            canvas.rotate(-5f, 600f, 250f)
            val rp = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = Color.parseColor("#ED4956") }
            val dp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = Color.WHITE; textSize = 46f; typeface = serif; textAlign = Paint.Align.CENTER
            }
            val tw = dp.measureText(day)
            canvas.drawRoundRect(RectF(600f - tw / 2f - 28f, 206f, 600f + tw / 2f + 28f, 272f), 14f, 14f, rp)
            canvas.drawText(day, 600f, 254f, dp)
            canvas.restore()
        }

        val sub = buildMeta(cal, showDate, batt, "MMMM dd, yyyy").uppercase(Locale.getDefault())
        if (sub.isNotEmpty()) {
            val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color; textSize = 34f; letterSpacing = 0.16f; typeface = font(c, "inter_bold.otf"); textAlign = Paint.Align.CENTER
            }
            applyShadow(sp, shadow, 6f)
            canvas.drawText(sub, 600f, 444f, sp)
        }
    }

    // 9. DUAL ARC CHRONOGRAPH (Circular Progress Rings Flanking Bold Time)
    private fun drawRingChrono(
        c: Context, canvas: Canvas, cal: Calendar, is24h: Boolean,
        color: Int, showDate: Boolean, batt: Int?, shadow: Boolean
    ) {
        val (hh, mm) = splitTime(cal, is24h)
        val bold = font(c, "inter_bold.otf")
        val mono = font(c, "mono_bold.otf")
        val red = Color.parseColor("#ED4956")

        // Left ring: Day progress
        val dayPct = (cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)) / 1440f
        drawArcRing(canvas, 210f, 255f, 112f, dayPct, color, "DAY", "${(dayPct * 100).toInt()}%", mono)

        // Right ring: Battery or Minute progress
        val rightPct = if (batt != null) batt / 100f else cal.get(Calendar.MINUTE) / 60f
        val rightLabel = if (batt != null) "BAT" else "MIN"
        val rightVal = if (batt != null) "$batt%" else "${cal.get(Calendar.MINUTE)}m"
        drawArcRing(canvas, 990f, 255f, 112f, rightPct, red, rightLabel, rightVal, mono)

        // Center bold time
        val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color; textSize = 186f; typeface = bold; letterSpacing = -0.03f; textAlign = Paint.Align.CENTER
        }
        applyShadow(tp, shadow, 10f)
        canvas.drawText("$hh:$mm", 600f, 302f, tp)

        val meta = buildMeta(cal, showDate, null, "EEE, MMM d").uppercase(Locale.getDefault())
        if (meta.isNotEmpty()) {
            val mp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color; alpha = 215; textSize = 36f; letterSpacing = 0.12f; typeface = mono; textAlign = Paint.Align.CENTER
            }
            canvas.drawText(meta, 600f, 412f, mp)
        }
    }

    private fun drawArcRing(
        canvas: Canvas, cx: Float, cy: Float, r: Float, pct: Float,
        arcColor: Int, label: String, value: String, tf: Typeface
    ) {
        val oval = RectF(cx - r, cy - r, cx + r, cy + r)
        val track = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(45, 255, 255, 255); style = Paint.Style.STROKE; strokeWidth = 16f
        }
        val prog = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = arcColor; style = Paint.Style.STROKE; strokeWidth = 16f; strokeCap = Paint.Cap.ROUND
        }
        canvas.drawArc(oval, 0f, 360f, false, track)
        canvas.drawArc(oval, -90f, (pct.coerceIn(0.03f, 1f)) * 360f, false, prog)

        val vp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE; textSize = 40f; typeface = tf; textAlign = Paint.Align.CENTER
        }
        val lp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(170, 255, 255, 255); textSize = 22f; typeface = tf; textAlign = Paint.Align.CENTER
        }
        canvas.drawText(value, cx, cy + 8f, vp)
        canvas.drawText(label, cx, cy + 40f, lp)
    }

    // 10. FROSTED BENTO CARDS (3 Modular Rounded Glass Tiles)
    private fun drawFrostedBento(
        c: Context, canvas: Canvas, cal: Calendar, is24h: Boolean,
        color: Int, showDate: Boolean, batt: Int?
    ) {
        val (hh, mm) = splitTime(cal, is24h)
        val black = font(c, "inter_black.otf")
        val bold = font(c, "inter_bold.otf")
        val cardFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = Color.argb(190, 18, 18, 24) }
        val cardStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = 3f; this.color = Color.argb(65, 255, 255, 255)
        }
        val accentFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = Color.parseColor("#ED4956") }

        val r1 = RectF(108f, 84f, 444f, 448f)
        val r2 = RectF(468f, 84f, 804f, 448f)
        val r3 = RectF(828f, 84f, 1092f, 448f)

        canvas.drawRoundRect(r1, 42f, 42f, cardFill); canvas.drawRoundRect(r1, 42f, 42f, cardStroke)
        canvas.drawRoundRect(r2, 42f, 42f, cardFill); canvas.drawRoundRect(r2, 42f, 42f, cardStroke)
        canvas.drawRoundRect(r3, 42f, 42f, accentFill)

        val numP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color; textSize = 216f; typeface = black; textAlign = Paint.Align.CENTER
        }
        canvas.drawText(hh, r1.centerX(), r1.centerY() + 76f, numP)
        canvas.drawText(mm, r2.centerX(), r2.centerY() + 76f, numP)

        val dayP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = Color.WHITE; textSize = 44f; typeface = black; textAlign = Paint.Align.CENTER
        }
        val dateNumP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = Color.WHITE; textSize = 116f; typeface = black; textAlign = Paint.Align.CENTER
        }
        val subP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = Color.argb(225, 255, 255, 255); textSize = 32f; typeface = bold; textAlign = Paint.Align.CENTER
        }
        canvas.drawText(SimpleDateFormat("EEE", Locale.getDefault()).format(cal.time).uppercase(Locale.getDefault()), r3.centerX(), 168f, dayP)
        canvas.drawText(SimpleDateFormat("dd", Locale.getDefault()).format(cal.time), r3.centerX(), 302f, dateNumP)
        val bottomTxt = if (batt != null) "BAT $batt%" else SimpleDateFormat("MMM", Locale.getDefault()).format(cal.time).uppercase(Locale.getDefault())
        canvas.drawText(bottomTxt, r3.centerX(), 386f, subP)
    }

    // 11. POP-ART 3D EXTRUDED OUTLINE (Bold Offset Shadow Layers)
    private fun drawOutlinePop(
        c: Context, canvas: Canvas, cal: Calendar, is24h: Boolean,
        color: Int, showDate: Boolean, batt: Int?
    ) {
        val time = formatTime(cal, is24h)
        val black = font(c, "inter_black.otf")
        val accentShadow = if (color == Color.parseColor("#ED4956")) Color.parseColor("#FFD400") else Color.parseColor("#ED4956")

        val backP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = accentShadow; textSize = 282f; typeface = black; letterSpacing = -0.04f; textAlign = Paint.Align.CENTER
        }
        val strokeP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = Color.BLACK; style = Paint.Style.STROKE; strokeWidth = 14f
            textSize = 282f; typeface = black; letterSpacing = -0.04f; textAlign = Paint.Align.CENTER
        }
        val frontP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color; textSize = 282f; typeface = black; letterSpacing = -0.04f; textAlign = Paint.Align.CENTER
        }

        canvas.drawText(time, 616f, 342f, backP)
        canvas.drawText(time, 600f, 326f, strokeP)
        canvas.drawText(time, 600f, 326f, frontP)

        val meta = buildMeta(cal, showDate, batt, "EEEE • MMM d").uppercase(Locale.getDefault())
        if (meta.isNotEmpty()) {
            val mp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = Color.BLACK; textSize = 34f; typeface = black; letterSpacing = 0.08f; textAlign = Paint.Align.CENTER
            }
            val tw = mp.measureText(meta)
            val pill = RectF(600f - tw / 2f - 30f, 392f, 600f + tw / 2f + 30f, 452f)
            canvas.drawRoundRect(RectF(pill.left + 8f, pill.top + 8f, pill.right + 8f, pill.bottom + 8f), 16f, 16f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = accentShadow })
            canvas.drawRoundRect(pill, 16f, 16f, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color })
            canvas.drawText(meta, 600f, 434f, mp)
        }
    }

    // 12. MINIMAL ACCENT BAR PRO (Left Vertical Accent Bar + Stacked Date + Day Progress)
    private fun drawAccentBar(
        c: Context, canvas: Canvas, cal: Calendar, is24h: Boolean,
        color: Int, showDate: Boolean, batt: Int?, shadow: Boolean
    ) {
        val bold = font(c, "inter_bold.otf")
        val semi = font(c, "inter_semibold.otf")
        val mono = font(c, "mono_bold.otf")

        // Sleek left vertical accent bar
        canvas.drawRoundRect(RectF(156f, 118f, 174f, 418f), 9f, 9f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = Color.parseColor("#ED4956") })

        val timeP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color; textSize = 212f; typeface = bold; letterSpacing = -0.04f
        }
        applyShadow(timeP, shadow, 10f)
        canvas.drawText(formatTime(cal, is24h), 212f, 314f, timeP)

        if (showDate) {
            val dayP = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; textSize = 48f; typeface = bold }
            val dateP = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; alpha = 200; textSize = 38f; typeface = semi }
            applyShadow(dayP, shadow, 6f)
            canvas.drawText(SimpleDateFormat("EEEE", Locale.getDefault()).format(cal.time), 812f, 224f, dayP)
            canvas.drawText(SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(cal.time), 812f, 282f, dateP)
        }
        if (batt != null) {
            val bp = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = Color.parseColor("#ED4956"); textSize = 34f; typeface = mono }
            canvas.drawText("PWR $batt%", 812f, 336f, bp)
        }

        // Bottom live day progress bar
        val pct = (cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)) / 1440f
        val track = RectF(212f, 382f, 1030f, 398f)
        canvas.drawRoundRect(track, 8f, 8f, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = Color.argb(45, 255, 255, 255) })
        canvas.drawRoundRect(RectF(212f, 382f, 212f + (818f * pct.coerceIn(0.04f, 1f)), 398f), 8f, 8f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color })
    }

    private fun drawScaled(canvas: Canvas, src: Bitmap, dst: RectF, paint: Paint) {
        val scale = minOf(dst.width() / src.width, dst.height() / src.height)
        val w = src.width * scale
        val h = src.height * scale
        val left = dst.centerX() - w / 2f
        val top = dst.centerY() - h / 2f
        canvas.drawBitmap(src, null, RectF(left, top, left + w, top + h), paint)
    }

    private fun loadAsset(context: Context, path: String): Bitmap? = try {
        context.assets.open(path).use { BitmapFactory.decodeStream(it) }
    } catch (_: Exception) {
        null
    }

    private fun splitTime(cal: Calendar, is24h: Boolean): Pair<String, String> {
        val parts = formatTime(cal, is24h).split(":")
        return Pair(parts.getOrElse(0) { "12" }, parts.getOrElse(1) { "00" })
    }

    private fun buildMeta(cal: Calendar, showDate: Boolean, batt: Int?, pattern: String): String {
        val list = mutableListOf<String>()
        if (showDate) list += SimpleDateFormat(pattern, Locale.getDefault()).format(cal.time)
        if (batt != null) list += "$batt%"
        return list.joinToString("  •  ")
    }

    fun formatTime(cal: Calendar, is24h: Boolean): String {
        val pattern = if (is24h) "HH:mm" else "hh:mm"
        return SimpleDateFormat(pattern, Locale.getDefault()).format(cal.time)
    }
}
