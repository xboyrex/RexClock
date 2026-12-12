package com.mayankdroid.rexclock

import android.content.Context
import android.graphics.Color

enum class ClockStyle(
    val id: String,
    val title: String,
    val subtitle: String
) {
    DOODLE("doodle", "Doodle Art", "Original Hand-Drawn"),
    ONEPLUS("oneplus", "OxygenOS Red-1", "OnePlus Signature"),
    NOTHING_DOT("nothing_dot", "Nothing OS Dot", "5x7 LED Matrix"),
    RETRO_FLIP("retro_flip", "Mechanical Flip", "3D Split-Flap Tiles"),
    NEON_CYBER("neon_cyber", "Cyberpunk HUD", "Neon Glow + Brackets"),
    ANALOG_SWISS("analog_swiss", "Swiss Railway", "Analog + Digital Combo"),
    SEVEN_SEG("seven_seg", "Casio 7-Seg LCD", "Geometric Digital Watch"),
    WORD_TYPO("word_typo", "Magazine Split", "Hollow Stroke + Ribbon"),
    RING_CHRONO("ring_chrono", "Dual Arc Chrono", "Smartwatch Rings"),
    GLASS_PILL("glass_pill", "Frosted Bento", "3-Tile Modular Cards"),
    OUTLINE_POP("outline_pop", "Pop-Art Offset", "3D Extruded Outline"),
    MATRIX_BAR("matrix_bar", "Accent Bar Pro", "Vertical Bar + Progress");

    companion object {
        fun fromId(id: String?): ClockStyle =
            entries.firstOrNull { it.id == id } ?: DOODLE
    }
}

enum class ClockAlign(val code: Int) {
    LEFT(0), CENTER(1), RIGHT(2);
    companion object {
        fun fromCode(code: Int): ClockAlign = entries.firstOrNull { it.code == code } ?: CENTER
    }
}

enum class TapAction(val code: Int, val label: String) {
    TOGGLE_INK(0, "Toggle Ink / Open Studio"),
    OPEN_APP(1, "Open RexClock Studio"),
    OPEN_AOD(2, "Launch Lockscreen AOD"),
    OPEN_ALARM(3, "Open System Clock");
    companion object {
        fun fromCode(code: Int): TapAction = entries.firstOrNull { it.code == code } ?: TOGGLE_INK
    }
}

object ClockPrefs {
    private const val PREFS_NAME = "rex_clock_prefs_v5"
    private const val KEY_STYLE = "style"
    private const val KEY_COLOR = "accent_color"
    private const val KEY_24H = "is_24h"
    private const val KEY_DATE = "show_date"
    private const val KEY_BATTERY = "show_battery"
    private const val KEY_DARK_INK = "dark_ink"
    private const val KEY_GLASS = "glass_card"
    private const val KEY_SHADOW = "drop_shadow"
    private const val KEY_ALIGN = "align"
    private const val KEY_SCALE = "scale_pct"
    private const val KEY_OPACITY = "opacity_pct"
    private const val KEY_Y_OFFSET = "y_offset_pct"
    private const val KEY_DIMMER = "wallpaper_dimmer_pct"
    private const val KEY_BUILTIN_BG = "builtin_bg_idx"
    private const val KEY_TAP_ACTION = "tap_action"
    private const val KEY_WALLPAPER_URI = "preview_wallpaper_uri"

    private fun p(c: Context) = c.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getStyle(c: Context): ClockStyle = ClockStyle.fromId(p(c).getString(KEY_STYLE, ClockStyle.DOODLE.id))
    fun setStyle(c: Context, v: ClockStyle) { p(c).edit().putString(KEY_STYLE, v.id).apply() }

    fun getAccentColor(c: Context): Int = p(c).getInt(KEY_COLOR, Color.WHITE)
    fun setAccentColor(c: Context, v: Int) { p(c).edit().putInt(KEY_COLOR, v).apply() }

    fun is24Hour(c: Context): Boolean = p(c).getBoolean(KEY_24H, false)
    fun set24Hour(c: Context, v: Boolean) { p(c).edit().putBoolean(KEY_24H, v).apply() }

    fun showDate(c: Context): Boolean = p(c).getBoolean(KEY_DATE, true)
    fun setShowDate(c: Context, v: Boolean) { p(c).edit().putBoolean(KEY_DATE, v).apply() }

    fun showBattery(c: Context): Boolean = p(c).getBoolean(KEY_BATTERY, false)
    fun setShowBattery(c: Context, v: Boolean) { p(c).edit().putBoolean(KEY_BATTERY, v).apply() }

    fun isDarkInk(c: Context): Boolean = p(c).getBoolean(KEY_DARK_INK, false)
    fun setDarkInk(c: Context, v: Boolean) { p(c).edit().putBoolean(KEY_DARK_INK, v).apply() }
    fun toggleDarkInk(c: Context): Boolean {
        val next = !isDarkInk(c)
        setDarkInk(c, next)
        return next
    }

    fun isGlassCard(c: Context): Boolean = p(c).getBoolean(KEY_GLASS, false)
    fun setGlassCard(c: Context, v: Boolean) { p(c).edit().putBoolean(KEY_GLASS, v).apply() }

    fun hasShadow(c: Context): Boolean = p(c).getBoolean(KEY_SHADOW, true)
    fun setShadow(c: Context, v: Boolean) { p(c).edit().putBoolean(KEY_SHADOW, v).apply() }

    fun getAlign(c: Context): ClockAlign = ClockAlign.fromCode(p(c).getInt(KEY_ALIGN, ClockAlign.CENTER.code))
    fun setAlign(c: Context, v: ClockAlign) { p(c).edit().putInt(KEY_ALIGN, v.code).apply() }

    fun getScalePct(c: Context): Int = p(c).getInt(KEY_SCALE, 100).coerceIn(75, 115)
    fun setScalePct(c: Context, v: Int) { p(c).edit().putInt(KEY_SCALE, v.coerceIn(75, 115)).apply() }

    fun getOpacityPct(c: Context): Int = p(c).getInt(KEY_OPACITY, 100).coerceIn(40, 100)
    fun setOpacityPct(c: Context, v: Int) { p(c).edit().putInt(KEY_OPACITY, v.coerceIn(40, 100)).apply() }

    fun getYOffsetPct(c: Context): Int = p(c).getInt(KEY_Y_OFFSET, 22).coerceIn(0, 100)
    fun setYOffsetPct(c: Context, v: Int) { p(c).edit().putInt(KEY_Y_OFFSET, v.coerceIn(0, 100)).apply() }

    fun getDimmerPct(c: Context): Int = p(c).getInt(KEY_DIMMER, 22).coerceIn(0, 75)
    fun setDimmerPct(c: Context, v: Int) { p(c).edit().putInt(KEY_DIMMER, v.coerceIn(0, 75)).apply() }

    fun getBuiltinBgIndex(c: Context): Int = p(c).getInt(KEY_BUILTIN_BG, 0).coerceIn(0, 3)
    fun cycleBuiltinBg(c: Context): Int {
        val next = (getBuiltinBgIndex(c) + 1) % 4
        p(c).edit().putInt(KEY_BUILTIN_BG, next).remove(KEY_WALLPAPER_URI).apply()
        return next
    }

    fun getTapAction(c: Context): TapAction = TapAction.fromCode(p(c).getInt(KEY_TAP_ACTION, TapAction.TOGGLE_INK.code))
    fun setTapAction(c: Context, v: TapAction) { p(c).edit().putInt(KEY_TAP_ACTION, v.code).apply() }

    fun getWallpaperUri(c: Context): String? = p(c).getString(KEY_WALLPAPER_URI, null)
    fun setWallpaperUri(c: Context, uri: String?) {
        if (uri == null) p(c).edit().remove(KEY_WALLPAPER_URI).apply()
        else p(c).edit().putString(KEY_WALLPAPER_URI, uri).apply()
    }

    fun resetDefaults(c: Context) {
        p(c).edit()
            .putInt(KEY_COLOR, Color.WHITE)
            .putBoolean(KEY_24H, false)
            .putBoolean(KEY_DATE, true)
            .putBoolean(KEY_BATTERY, false)
            .putBoolean(KEY_DARK_INK, false)
            .putBoolean(KEY_GLASS, false)
            .putBoolean(KEY_SHADOW, true)
            .putInt(KEY_ALIGN, ClockAlign.CENTER.code)
            .putInt(KEY_SCALE, 100)
            .putInt(KEY_OPACITY, 100)
            .putInt(KEY_Y_OFFSET, 22)
            .putInt(KEY_DIMMER, 22)
            .apply()
    }
}
