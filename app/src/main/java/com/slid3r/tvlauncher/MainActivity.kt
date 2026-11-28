package com.slid3r.tvlauncher

import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.*
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Calendar

class MainActivity : AppCompatActivity() {

    private lateinit var bgLayer: ImageView
    private lateinit var fgLayer: ImageView
    private lateinit var tvGreeting: TextView
    private lateinit var tvDateWeather: TextView
    private lateinit var tvFocusedAppLabel: TextView
    private lateinit var tvAlertStatus: TextView
    private lateinit var alertDot: View
    private lateinit var alertPill: LinearLayout
    private lateinit var rvDock: RecyclerView

    private val prefs by lazy { getSharedPreferences("kivi_launcher_prefs", Context.MODE_PRIVATE) }
    private val dockApps = mutableListOf<AppInfo>()
    private lateinit var dockAdapter: DockAdapter

    private val pickWallpaperLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let {
            prefs.edit().putString("custom_wallpaper_uri", it.toString()).apply()
            applyCustomWallpaper(it)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        bgLayer = findViewById(R.id.bgLayer)
        fgLayer = findViewById(R.id.fgLayer)
        tvGreeting = findViewById(R.id.tvGreeting)
        tvDateWeather = findViewById(R.id.tvDateWeather)
        tvFocusedAppLabel = findViewById(R.id.tvFocusedAppLabel)
        tvAlertStatus = findViewById(R.id.tvAlertStatus)
        alertDot = findViewById(R.id.alertDot)
        alertPill = findViewById(R.id.alertPill)
        rvDock = findViewById(R.id.rvDock)

        setupWallpaper()
        setupDock()
        setupButtons()
        startLiveUpdaters()
    }

    private fun setupWallpaper() {
        val savedUri = prefs.getString("custom_wallpaper_uri", null)
        if (savedUri != null) {
            try {
                applyCustomWallpaper(Uri.parse(savedUri))
                return
            } catch (_: Exception) { }
        }
        renderProceduralMountainDepthWallpaper()
    }

    private fun applyCustomWallpaper(uri: Uri) {
        bgLayer.setImageURI(uri)
        fgLayer.setImageDrawable(null)
    }

    private fun renderProceduralMountainDepthWallpaper() {
        val w = 1280
        val h = 720

        val bgBmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val bgCanvas = Canvas(bgBmp)
        val skyPaint = Paint().apply {
            shader = LinearGradient(
                0f, 0f, 0f, h.toFloat(),
                intArrayOf(0xFF0E1D2F.toInt(), 0xFF28465E.toInt(), 0xFFD98A4E.toInt(), 0xFF1A1E24.toInt()),
                floatArrayOf(0f, 0.45f, 0.72f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        bgCanvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), skyPaint)
        bgLayer.setImageDrawable(BitmapDrawable(resources, bgBmp))

        val fgBmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val fgCanvas = Canvas(fgBmp)
        val mountainPath = Path().apply {
            moveTo(0f, h.toFloat())
            lineTo(0f, h * 0.68f)
            lineTo(w * 0.25f, h * 0.58f)
            lineTo(w * 0.50f, h * 0.34f)
            lineTo(w * 0.76f, h * 0.59f)
            lineTo(w.toFloat(), h * 0.66f)
            lineTo(w.toFloat(), h.toFloat())
            close()
        }
        val mountainPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                w * 0.5f, h * 0.34f, w * 0.5f, h.toFloat(),
                intArrayOf(0xFF3E3532.toInt(), 0xFF1C2229.toInt(), 0xFF090C10.toInt()),
                null,
                Shader.TileMode.CLAMP
            )
        }
        fgCanvas.drawPath(mountainPath, mountainPaint)
        fgLayer.setImageDrawable(BitmapDrawable(resources, fgBmp))
    }

    private fun setupDock() {
        val allTvApps = loadInstalledTvApps()
        val savedOrder = prefs.getString("dock_packages", null)?.split(",")?.filter { it.isNotBlank() }

        dockApps.clear()
        if (!savedOrder.isNullOrEmpty()) {
            for (pkg in savedOrder) {
                allTvApps.find { it.packageName == pkg }?.let { dockApps.add(it) }
            }
        }
        if (dockApps.isEmpty()) {
            dockApps.addAll(allTvApps.take(7))
        }

        dockAdapter = DockAdapter(
            apps = dockApps,
            onFocused = { label -> tvFocusedAppLabel.text = label },
            onClick = { app ->
                packageManager.getLeanbackLaunchIntentForPackage(app.packageName)
                    ?: packageManager.getLaunchIntentForPackage(app.packageName)
                    ?.let { startActivity(it) }
            },
            onOrderChanged = { newOrder ->
                prefs.edit().putString("dock_packages", newOrder.joinToString(",")).apply()
            }
        )

        rvDock.layoutManager = LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        rvDock.adapter = dockAdapter
    }

    private fun setupButtons() {
        val btnInputs: ImageButton = findViewById(R.id.btnInputs)
        val btnAllApps: ImageButton = findViewById(R.id.btnAllApps)
        val btnWallpaper: ImageButton = findViewById(R.id.btnWallpaper)

        btnInputs.setOnFocusChangeListener { _, hasFocus ->
            if (hasFocus) tvFocusedAppLabel.text = "Джерела сигналу (HDMI / TV)"
        }
        btnInputs.setOnClickListener {
            try {
                startActivity(Intent("com.android.tv.action.VIEW_INPUTS"))
            } catch (_: Exception) {
                startActivity(Intent(android.provider.Settings.ACTION_SETTINGS))
            }
        }

        btnAllApps.setOnFocusChangeListener { _, hasFocus ->
            if (hasFocus) tvFocusedAppLabel.text = "Всі додатки (додати або прибрати з доку)"
        }
        btnAllApps.setOnClickListener { showAllAppsDialog() }

        btnWallpaper.setOnFocusChangeListener { _, hasFocus ->
            if (hasFocus) tvFocusedAppLabel.text = "Змінити шпалери"
        }
        btnWallpaper.setOnClickListener {
            val options = arrayOf("Обрати власне фото з пам'яті ТВ", "Вбудована гора (Ефект глибини)")
            AlertDialog.Builder(this)
                .setTitle("Шпалери робочого столу")
                .setItems(options) { _, which ->
                    if (which == 0) {
                        pickWallpaperLauncher.launch("image/*")
                    } else {
                        prefs.edit().remove("custom_wallpaper_uri").apply()
                        renderProceduralMountainDepthWallpaper()
                    }
                }
                .show()
        }
    }

    private fun showAllAppsDialog() {
        val allApps = loadInstalledTvApps()
        val names = allApps.map { app ->
            val inDock = dockApps.any { it.packageName == app.packageName }
            if (inDock) "★ ${app.label} (у доці — натисніть, щоб прибрати)" else app.label
        }.toTypedArray()

        AlertDialog.Builder(this)
            .setTitle("Керування додатками у доці")
            .setItems(names) { _, which ->
                val selected = allApps[which]
                val exists = dockApps.indexOfFirst { it.packageName == selected.packageName }
                if (exists >= 0) {
                    dockApps.removeAt(exists)
                    dockAdapter.notifyItemRemoved(exists)
                } else {
                    dockApps.add(selected)
                    dockAdapter.notifyItemInserted(dockApps.size - 1)
                }
                prefs.edit().putString("dock_packages", dockApps.map { it.packageName }.joinToString(",")).apply()
            }
            .show()
    }

    private fun loadInstalledTvApps(): List<AppInfo> {
        val pm = packageManager
        val result = mutableMapOf<String, AppInfo>()

        val leanbackIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER)
        val standardIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)

        for (ri in pm.queryIntentActivities(leanbackIntent, 0) + pm.queryIntentActivities(standardIntent, 0)) {
            val pkg = ri.activityInfo.packageName
            if (pkg != packageName && !result.containsKey(pkg)) {
                result[pkg] = AppInfo(
                    label = ri.loadLabel(pm).toString(),
                    packageName = pkg,
                    icon = ri.loadIcon(pm)
                )
            }
        }
        return result.values.sortedBy { it.label.lowercase() }
    }

    private fun startLiveUpdaters() {
        lifecycleScope.launch {
            while (isActive) {
                val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
                val greeting = when (hour) {
                    in 5..11 -> "Доброго ранку"
                    in 12..17 -> "Добрий день"
                    in 18..22 -> "Добрий вечір"
                    else -> "Доброї ночі"
                }
                tvGreeting.text = "$greeting · Полтава"
                tvDateWeather.text = StatusUpdater.fetchPoltavaWeather()
                delay(30 * 60 * 1000L)
            }
        }

        lifecycleScope.launch {
            var alertStartMillis: Long? = null
            while (isActive) {
                val state = StatusUpdater.fetchPoltavaCityAlert(alertStartMillis)
                alertStartMillis = state.startedAtMillis
                tvAlertStatus.text = state.statusText

                val dotDrawable = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(if (state.isAlert) 0xFFFF3B30.toInt() else 0xFF4ADE80.toInt())
                }
                alertDot.background = dotDrawable

                val pillDrawable = GradientDrawable().apply {
                    cornerRadius = 40f
                    setColor(if (state.isAlert) 0xB3991B1B.toInt() else 0x66141820.toInt())
                    setStroke(2, if (state.isAlert) 0xFFFF6B6B.toInt() else 0x33FFFFFF.toInt())
                }
                alertPill.background = pillDrawable

                delay(25 * 1000L)
            }
        }
    }
}
