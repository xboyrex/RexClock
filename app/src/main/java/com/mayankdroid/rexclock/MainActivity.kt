package com.mayankdroid.rexclock

import android.app.WallpaperManager
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.ContentValues
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import com.mayankdroid.rexclock.databinding.ActivityMainBinding
import java.io.File
import java.io.FileOutputStream
import java.util.Calendar
import java.util.concurrent.Executors
import kotlin.math.abs

class MainActivity : AppCompatActivity() {

    private lateinit var b: ActivityMainBinding
    private val styles = ClockStyle.entries.toList()
    private val handler = Handler(Looper.getMainLooper())
    private val ioExecutor = Executors.newSingleThreadExecutor()
    private var cachedWallpaper: Bitmap? = null
    private var isSyncingPager = false

    private val swatches = intArrayOf(
        Color.WHITE,
        Color.parseColor("#ED4956"),
        Color.parseColor("#FFD400"),
        Color.parseColor("#76FF03"),
        Color.parseColor("#00E5FF"),
        Color.parseColor("#FF9100"),
        Color.parseColor("#B388FF"),
        Color.parseColor("#FF80AB"),
        Color.parseColor("#69F0AE"),
        Color.parseColor("#40C4FF"),
        Color.parseColor("#FFAB91"),
        Color.parseColor("#E0E0E0")
    )

    private lateinit var pagerAdapter: PreviewPagerAdapter
    private lateinit var pillAdapter: StylePillAdapter

    private val liveWidgetDebounce = Runnable {
        RexClockWidgetProvider.updateAllLive(this)
    }

    private val pickWallpaperLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: Exception) { }
            ClockPrefs.setWallpaperUri(this, uri.toString())
            reloadWallpaperAndRefresh()
            Toast.makeText(this, "Wallpaper loaded in live preview!", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityMainBinding.inflate(layoutInflater)
        setContentView(b.root)

        setupPreviewCarousel()
        setupStylePills()
        setupTabs()
        setupSwatches()
        setupControls()
        setupActions()
        syncUiFromPrefs()
        reloadWallpaperAndRefresh()
    }

    override fun onResume() {
        super.onResume()
        refreshButtonState()
        pagerAdapter.notifyDataSetChanged()
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacksAndMessages(null)
    }

    private fun setupPreviewCarousel() {
        pagerAdapter = PreviewPagerAdapter()
        b.pagerPreview.adapter = pagerAdapter
        b.pagerPreview.offscreenPageLimit = 2
        b.pagerPreview.setPageTransformer { page, position ->
            val scale = 0.88f + (1f - abs(position)) * 0.12f
            page.scaleY = scale
            page.scaleX = scale
            page.alpha = 0.55f + (1f - abs(position)) * 0.45f
        }
        b.pagerPreview.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                if (isSyncingPager) return
                val picked = styles[position]
                ClockPrefs.setStyle(this@MainActivity, picked)
                pillAdapter.setSelected(position)
                b.rvStylePills.smoothScrollToPosition(position)
                scheduleWidgetSync()
            }
        })
    }

    private fun setupStylePills() {
        pillAdapter = StylePillAdapter { pos ->
            isSyncingPager = true
            b.pagerPreview.setCurrentItem(pos, true)
            isSyncingPager = false
            ClockPrefs.setStyle(this, styles[pos])
            pillAdapter.setSelected(pos)
            scheduleWidgetSync()
        }
        b.rvStylePills.layoutManager = LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        b.rvStylePills.adapter = pillAdapter
    }

    private fun setupTabs() {
        val tabs = listOf(b.tabColor, b.tabLayout, b.tabEffects, b.tabPro)
        val panels = listOf(b.panelColor, b.panelLayout, b.panelEffects, b.panelPro)
        tabs.forEachIndexed { idx, tab ->
            tab.setOnClickListener {
                tabs.forEachIndexed { i, t ->
                    t.setBackgroundResource(if (i == idx) R.drawable.bg_pill_selected else R.drawable.bg_pill_unselected)
                    t.setTextColor(if (i == idx) Color.WHITE else Color.parseColor("#9E9EA8"))
                }
                panels.forEachIndexed { i, p ->
                    p.visibility = if (i == idx) View.VISIBLE else View.GONE
                }
            }
        }
    }

    private fun setupSwatches() {
        b.layoutColorSwatches.removeAllViews()
        val selected = ClockPrefs.getAccentColor(this)
        val sizePx = (34 * resources.displayMetrics.density).toInt()
        val marginPx = (8 * resources.displayMetrics.density).toInt()
        swatches.forEach { colorVal ->
            val dot = View(this).apply {
                layoutParams = LinearLayout.LayoutParams(sizePx, sizePx).apply { marginEnd = marginPx }
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(colorVal)
                    if (colorVal == selected) setStroke((3 * resources.displayMetrics.density).toInt(), Color.parseColor("#ED4956"))
                }
                setOnClickListener {
                    ClockPrefs.setAccentColor(this@MainActivity, colorVal)
                    setupSwatches()
                    refreshAllPreviewsAndWidget()
                }
            }
            b.layoutColorSwatches.addView(dot)
        }
    }

    private fun setupControls() {
        b.btnCustomHex.setOnClickListener { showHexColorDialog() }

        b.switchDarkInk.setOnCheckedChangeListener { _, v ->
            ClockPrefs.setDarkInk(this, v)
            refreshAllPreviewsAndWidget()
        }
        b.switch24h.setOnCheckedChangeListener { _, v ->
            ClockPrefs.set24Hour(this, v)
            refreshAllPreviewsAndWidget()
        }
        b.switchShowDate.setOnCheckedChangeListener { _, v ->
            ClockPrefs.setShowDate(this, v)
            refreshAllPreviewsAndWidget()
        }
        b.switchShowBattery.setOnCheckedChangeListener { _, v ->
            ClockPrefs.setShowBattery(this, v)
            refreshAllPreviewsAndWidget()
        }
        b.switchShadow.setOnCheckedChangeListener { _, v ->
            ClockPrefs.setShadow(this, v)
            refreshAllPreviewsAndWidget()
        }
        b.switchGlassCard.setOnCheckedChangeListener { _, v ->
            ClockPrefs.setGlassCard(this, v)
            refreshAllPreviewsAndWidget()
        }

        b.btnAlignLeft.setOnClickListener { setAlign(ClockAlign.LEFT) }
        b.btnAlignCenter.setOnClickListener { setAlign(ClockAlign.CENTER) }
        b.btnAlignRight.setOnClickListener { setAlign(ClockAlign.RIGHT) }

        b.seekScale.setOnSeekBarChangeListener(simpleSeek { progress ->
            val pct = 75 + progress
            ClockPrefs.setScalePct(this, pct)
            b.tvScaleLabel.text = "Clock Size • $pct%"
            refreshAllPreviewsAndWidget()
        })

        b.seekYOffset.setOnSeekBarChangeListener(simpleSeek { progress ->
            ClockPrefs.setYOffsetPct(this, progress)
            b.tvYOffsetLabel.text = "Wallpaper Vertical Position • $progress%"
            pagerAdapter.notifyDataSetChanged()
        })

        b.seekOpacity.setOnSeekBarChangeListener(simpleSeek { progress ->
            val pct = 40 + progress
            ClockPrefs.setOpacityPct(this, pct)
            b.tvOpacityLabel.text = "Clock Opacity • $pct%"
            refreshAllPreviewsAndWidget()
        })

        b.seekDimmer.setOnSeekBarChangeListener(simpleSeek { progress ->
            ClockPrefs.setDimmerPct(this, progress)
            b.tvDimmerLabel.text = "Wallpaper Dimmer • $progress%"
            pagerAdapter.notifyDataSetChanged()
        })

        b.btnTapAction.setOnClickListener {
            val all = TapAction.entries
            val next = all[(ClockPrefs.getTapAction(this).ordinal + 1) % all.size]
            ClockPrefs.setTapAction(this, next)
            b.btnTapAction.text = next.label
            scheduleWidgetSync()
        }
    }

    private fun setupActions() {
        b.btnPinWidget.setOnClickListener { pinOrRefreshWidget() }
        b.btnSetWallpaper.setOnClickListener { showSetWallpaperDialog() }
        b.btnPickWallpaper.setOnClickListener { pickWallpaperLauncher.launch(arrayOf("image/*")) }
        b.btnCycleBg.setOnClickListener {
            val idx = ClockPrefs.cycleBuiltinBg(this)
            reloadWallpaperAndRefresh()
            Toast.makeText(this, "Wallpaper: ${WallpaperStudio.BUILTIN_NAMES[idx]}", Toast.LENGTH_SHORT).show()
        }
        b.btnLockscreenAod.setOnClickListener {
            startActivity(Intent(this, LockScreenClockActivity::class.java))
        }
        b.btnSavePng.setOnClickListener { saveWallpaperPng() }
        b.btnReset.setOnClickListener {
            ClockPrefs.resetDefaults(this)
            syncUiFromPrefs()
            setupSwatches()
            refreshAllPreviewsAndWidget()
            Toast.makeText(this, "Reset to default studio settings", Toast.LENGTH_SHORT).show()
        }
        b.btnFixRealtime.setOnClickListener {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                try {
                    startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                        data = Uri.parse("package:$packageName")
                    })
                } catch (_: Exception) {
                    Toast.makeText(this, "Allow Alarms & Reminders in App Settings", Toast.LENGTH_LONG).show()
                }
            }
        }
        b.btnInstagram.setOnClickListener { openUrl("https://www.instagram.com/mayank.zx7") }
        b.btnGithub.setOnClickListener { openUrl("https://github.com/xboyrex") }
        b.btnTelegram.setOnClickListener { openUrl("https://t.me/MayankDroid7") }
    }

    private fun syncUiFromPrefs() {
        val currentIdx = styles.indexOf(ClockPrefs.getStyle(this)).coerceAtLeast(0)
        isSyncingPager = true
        b.pagerPreview.setCurrentItem(currentIdx, false)
        isSyncingPager = false
        pillAdapter.setSelected(currentIdx)

        b.switchDarkInk.isChecked = ClockPrefs.isDarkInk(this)
        b.switch24h.isChecked = ClockPrefs.is24Hour(this)
        b.switchShowDate.isChecked = ClockPrefs.showDate(this)
        b.switchShowBattery.isChecked = ClockPrefs.showBattery(this)
        b.switchShadow.isChecked = ClockPrefs.hasShadow(this)
        b.switchGlassCard.isChecked = ClockPrefs.isGlassCard(this)

        val scale = ClockPrefs.getScalePct(this)
        b.seekScale.progress = scale - 75
        b.tvScaleLabel.text = "Clock Size • $scale%"

        val yOff = ClockPrefs.getYOffsetPct(this)
        b.seekYOffset.progress = yOff
        b.tvYOffsetLabel.text = "Wallpaper Vertical Position • $yOff%"

        val op = ClockPrefs.getOpacityPct(this)
        b.seekOpacity.progress = op - 40
        b.tvOpacityLabel.text = "Clock Opacity • $op%"

        val dim = ClockPrefs.getDimmerPct(this)
        b.seekDimmer.progress = dim
        b.tvDimmerLabel.text = "Wallpaper Dimmer • $dim%"

        b.btnTapAction.text = ClockPrefs.getTapAction(this).label
        updateAlignButtons(ClockPrefs.getAlign(this))
        refreshButtonState()
    }

    private fun setAlign(align: ClockAlign) {
        ClockPrefs.setAlign(this, align)
        updateAlignButtons(align)
        refreshAllPreviewsAndWidget()
    }

    private fun updateAlignButtons(align: ClockAlign) {
        b.btnAlignLeft.setBackgroundResource(if (align == ClockAlign.LEFT) R.drawable.bg_pill_selected else R.drawable.bg_pill_unselected)
        b.btnAlignCenter.setBackgroundResource(if (align == ClockAlign.CENTER) R.drawable.bg_pill_selected else R.drawable.bg_pill_unselected)
        b.btnAlignRight.setBackgroundResource(if (align == ClockAlign.RIGHT) R.drawable.bg_pill_selected else R.drawable.bg_pill_unselected)
    }

    private fun refreshButtonState() {
        val placed = RexClockWidgetProvider.hasPlacedWidgets(this)
        b.btnPinWidget.text = getString(if (placed) R.string.btn_sync_live_widget else R.string.btn_pin_widget)
        b.tvLiveBadge.text = if (placed) "● LIVE SYNC" else "● READY"
        b.btnFixRealtime.visibility = if (RexClockWidgetProvider.canScheduleExact(this)) View.GONE else View.VISIBLE
    }

    private fun reloadWallpaperAndRefresh() {
        ioExecutor.execute {
            val bmp = WallpaperStudio.loadBackgroundBitmap(this, 720, 1560)
            runOnUiThread {
                cachedWallpaper = bmp
                pagerAdapter.notifyDataSetChanged()
            }
        }
    }

    private fun refreshAllPreviewsAndWidget() {
        pagerAdapter.notifyDataSetChanged()
        scheduleWidgetSync()
    }

    private fun scheduleWidgetSync() {
        handler.removeCallbacks(liveWidgetDebounce)
        handler.postDelayed(liveWidgetDebounce, 50L)
    }

    private fun pinOrRefreshWidget() {
        if (RexClockWidgetProvider.hasPlacedWidgets(this)) {
            RexClockWidgetProvider.updateAllLive(this)
            Toast.makeText(this, "Live widget synced!", Toast.LENGTH_SHORT).show()
            return
        }
        val mgr = AppWidgetManager.getInstance(this)
        val provider = ComponentName(this, RexClockWidgetProvider::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && mgr.isRequestPinAppWidgetSupported) {
            mgr.requestPinAppWidget(provider, null, null)
        } else {
            Toast.makeText(this, "Long-press Home Screen -> Widgets -> RexClock", Toast.LENGTH_LONG).show()
        }
    }

    private fun showSetWallpaperDialog() {
        val options = arrayOf(
            "Home Screen Wallpaper (Clean + Use Live Widget)",
            "Lock Screen Wallpaper (With Clock Baked In)",
            "Both Home & Lock Screen (Clean Wallpaper)",
            "Both Home & Lock Screen (With Clock Baked In)"
        )
        AlertDialog.Builder(this)
            .setTitle("Apply Wallpaper from Studio")
            .setItems(options) { _, which ->
                val style = ClockPrefs.getStyle(this)
                Toast.makeText(this, "Applying wallpaper...", Toast.LENGTH_SHORT).show()
                ioExecutor.execute {
                    try {
                        val wm = WallpaperManager.getInstance(this)
                        val includeClock = (which == 1 || which == 3)
                        val flag = when (which) {
                            0 -> WallpaperManager.FLAG_SYSTEM
                            1 -> WallpaperManager.FLAG_LOCK
                            else -> WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK
                        }
                        val composed = WallpaperStudio.composeFullWallpaper(this, style, includeClock)
                        wm.setBitmap(composed, null, true, flag)
                        composed.recycle()
                        runOnUiThread {
                            Toast.makeText(this, "Wallpaper applied successfully!", Toast.LENGTH_SHORT).show()
                        }
                    } catch (e: Exception) {
                        runOnUiThread {
                            Toast.makeText(this, "Wallpaper apply failed: ${e.message}", Toast.LENGTH_LONG).show()
                        }
                    }
                }
            }
            .show()
    }

    private fun saveWallpaperPng() {
        val style = ClockPrefs.getStyle(this)
        Toast.makeText(this, "Saving studio PNG...", Toast.LENGTH_SHORT).show()
        ioExecutor.execute {
            try {
                val bmp = WallpaperStudio.composeFullWallpaper(this, style, includeClock = true)
                val filename = "RexClock_${style.id}_${System.currentTimeMillis()}.png"
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, filename)
                        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                        put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/RexClock")
                    }
                    val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    if (uri != null) {
                        contentResolver.openOutputStream(uri)?.use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                    }
                } else {
                    val dir = File(getExternalFilesDir(Environment.DIRECTORY_PICTURES), "RexClock").apply { mkdirs() }
                    FileOutputStream(File(dir, filename)).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                }
                bmp.recycle()
                runOnUiThread { Toast.makeText(this, "Saved to Pictures/RexClock!", Toast.LENGTH_SHORT).show() }
            } catch (e: Exception) {
                runOnUiThread { Toast.makeText(this, "Save failed: ${e.message}", Toast.LENGTH_SHORT).show() }
            }
        }
    }

    private fun showHexColorDialog() {
        val input = EditText(this).apply {
            hint = "#ED4956"
            setText(String.format("#%06X", 0xFFFFFF and ClockPrefs.getAccentColor(this@MainActivity)))
            setTextColor(Color.WHITE)
            setHintTextColor(Color.GRAY)
            setPadding(48, 32, 48, 32)
        }
        AlertDialog.Builder(this)
            .setTitle("Custom Hex Color")
            .setView(input)
            .setPositiveButton("Apply") { _, _ ->
                try {
                    val raw = input.text.toString().trim().let { if (it.startsWith("#")) it else "#$it" }
                    val parsed = Color.parseColor(raw)
                    ClockPrefs.setAccentColor(this, parsed)
                    setupSwatches()
                    refreshAllPreviewsAndWidget()
                } catch (_: Exception) {
                    Toast.makeText(this, "Invalid Hex (example: #00E5FF)", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun openUrl(url: String) {
        try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } catch (_: Exception) { }
    }

    private fun simpleSeek(onChange: (Int) -> Unit) = object : SeekBar.OnSeekBarChangeListener {
        override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
            if (fromUser) onChange(progress)
        }
        override fun onStartTrackingTouch(sb: SeekBar?) {}
        override fun onStopTrackingTouch(sb: SeekBar?) {}
    }

    inner class PreviewPagerAdapter : RecyclerView.Adapter<PreviewPagerAdapter.VH>() {
        inner class VH(v: View) : RecyclerView.ViewHolder(v) {
            val bg: ImageView = v.findViewById(R.id.img_page_wallpaper)
            val dimmer: View = v.findViewById(R.id.view_page_dimmer)
            val clock: ImageView = v.findViewById(R.id.img_page_clock)
            val badge: TextView = v.findViewById(R.id.tv_page_badge)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val v = LayoutInflater.from(parent.context).inflate(R.layout.item_preview_page, parent, false)
            return VH(v)
        }

        override fun getItemCount(): Int = styles.size

        override fun onBindViewHolder(holder: VH, position: Int) {
            val style = styles[position]
            cachedWallpaper?.let { holder.bg.setImageBitmap(it) }
            holder.dimmer.alpha = ClockPrefs.getDimmerPct(this@MainActivity) / 100f

            val density = resources.displayMetrics.density
            val yPct = ClockPrefs.getYOffsetPct(this@MainActivity) / 100f
            val topMarginPx = ((28f + yPct * 145f) * density).toInt()
            val lp = holder.clock.layoutParams as FrameLayout.LayoutParams
            lp.topMargin = topMarginPx
            holder.clock.layoutParams = lp

            val batt = if (ClockPrefs.showBattery(this@MainActivity)) RexClockWidgetProvider.readBatteryPercent(this@MainActivity) else null
            val bmp = ClockRenderer.render(
                context = this@MainActivity,
                style = style,
                calendar = Calendar.getInstance(),
                is24Hour = ClockPrefs.is24Hour(this@MainActivity),
                accentColor = ClockPrefs.getAccentColor(this@MainActivity),
                darkInk = ClockPrefs.isDarkInk(this@MainActivity),
                showDate = ClockPrefs.showDate(this@MainActivity),
                batteryPercent = batt,
                glassCard = ClockPrefs.isGlassCard(this@MainActivity),
                dropShadow = ClockPrefs.hasShadow(this@MainActivity),
                align = ClockPrefs.getAlign(this@MainActivity),
                userScalePct = ClockPrefs.getScalePct(this@MainActivity),
                opacityPct = ClockPrefs.getOpacityPct(this@MainActivity),
                renderScale = 0.72f
            )
            holder.clock.setImageBitmap(bmp)
            holder.badge.text = "${position + 1}/${styles.size} • ${style.title}"
        }
    }

    inner class StylePillAdapter(private val onPick: (Int) -> Unit) : RecyclerView.Adapter<StylePillAdapter.VH>() {
        private var selectedPos = 0

        fun setSelected(pos: Int) {
            val prev = selectedPos
            selectedPos = pos
            notifyItemChanged(prev)
            notifyItemChanged(pos)
        }

        inner class VH(val tv: TextView) : RecyclerView.ViewHolder(tv)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val tv = LayoutInflater.from(parent.context).inflate(R.layout.item_style_pill, parent, false) as TextView
            return VH(tv)
        }

        override fun getItemCount(): Int = styles.size

        override fun onBindViewHolder(holder: VH, position: Int) {
            holder.tv.text = styles[position].title
            val isSel = position == selectedPos
            holder.tv.setBackgroundResource(if (isSel) R.drawable.bg_pill_selected else R.drawable.bg_pill_unselected)
            holder.tv.setTextColor(if (isSel) Color.WHITE else Color.parseColor("#B0B0BC"))
            holder.tv.setOnClickListener { onPick(position) }
        }
    }
}
