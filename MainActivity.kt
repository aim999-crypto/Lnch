package com.example.launcher

import android.app.Activity
import android.app.AlertDialog
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.Settings
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.GridView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

class MainActivity : Activity() {

    data class App(val pkg: String, val label: String, val icon: Drawable, val intent: Intent)

    private lateinit var p: Prefs
    private lateinit var host: AppWidgetHost
    private lateinit var awm: AppWidgetManager
    private lateinit var root: FrameLayout
    private lateinit var clock: TextView
    private lateinit var date: TextView
    private lateinit var widgetBox: LinearLayout
    private lateinit var topRow: LinearLayout
    private lateinit var dock: LinearLayout
    private lateinit var drawer: LinearLayout
    private lateinit var search: EditText
    private lateinit var adapter: AppAdapter

    private var apps = listOf<App>()
    private var drawerOpen = false
    private var pendingId = -1
    private val ui = Handler(Looper.getMainLooper())
    private val REQ_BIND = 11
    private val REQ_CFG = 12

    private val tick = object : Runnable {
        override fun run() { updateClock(); ui.postDelayed(this, 1000) }
    }

    private val pkgRx = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) { loadApps() }
    }

    private val gd by lazy {
        GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onFling(e1: MotionEvent?, e2: MotionEvent, vx: Float, vy: Float): Boolean {
                if (e1 == null || !p.swipe) return false
                val dy = e2.y - e1.y
                val dx = e2.x - e1.x
                if (abs(dy) > abs(dx) && abs(dy) > dp(100)) {
                    if (dy < 0) openDrawer() else expandPanel()
                    return true
                }
                return false
            }
            override fun onDoubleTap(e: MotionEvent): Boolean {
                if (p.doubleTap) openSettings()
                return true
            }
        })
    }

    // ---------- lifecycle ----------
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        p = Prefs(this)
        awm = AppWidgetManager.getInstance(this)
        host = AppWidgetHost(this, 1024)
        val f = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }
        registerReceiver(pkgRx, f)
        loadApps()
    }

    override fun onStart() { super.onStart(); host.startListening() }
    override fun onStop() { super.onStop(); host.stopListening() }
    override fun onResume() { super.onResume(); render(); ui.post(tick) }
    override fun onPause() { super.onPause(); ui.removeCallbacks(tick) }
    override fun onDestroy() { super.onDestroy(); try { unregisterReceiver(pkgRx) } catch (_: Exception) {} }
    override fun onConfigurationChanged(c: Configuration) { super.onConfigurationChanged(c); render() }
    override fun onNewIntent(i: Intent?) { super.onNewIntent(i); if (drawerOpen) closeDrawer() }
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() { if (drawerOpen) closeDrawer() }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (!drawerOpen) gd.onTouchEvent(ev)
        return super.dispatchTouchEvent(ev)
    }

    // ---------- data ----------
    private fun loadApps() {
        Thread {
            val pm = packageManager
            val q = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val list = pm.queryIntentActivities(q, 0)
                .filter { it.activityInfo.packageName != packageName }
                .map {
                    val ai = it.activityInfo
                    App(
                        ai.packageName, it.loadLabel(pm).toString(), it.loadIcon(pm),
                        Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                            .setClassName(ai.packageName, ai.name)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
                    )
                }
            runOnUiThread { apps = list; if (::adapter.isInitialized) refresh() }
        }.start()
    }

    private fun visible(q: String = ""): List<App> {
        val hid = p.hidden
        val l = apps.filter { it.pkg !in hid && (q.isEmpty() || it.label.contains(q, true)) }
        return when (p.sortMode) {
            1 -> l.sortedByDescending { p.count(it.pkg) }
            2 -> l.sortedByDescending { it.label.lowercase() }
            else -> l.sortedBy { it.label.lowercase() }
        }
    }

    // ---------- UI ----------
    private fun render() {
        val fg = p.text()
        val acc = p.accentColor()
        val dark = p.dark()

        root = FrameLayout(this).apply {
            setBackgroundColor(if (dark) 0x55000000 else 0x55FFFFFF)
            fitsSystemWindows = true
        }
        val home = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(8))
            setOnLongClickListener { homeMenu(); true }
        }

        clock = TextView(this).apply {
            textSize = 56f; setTextColor(acc)
            visibility = if (p.showClock) View.VISIBLE else View.GONE
        }
        date = TextView(this).apply { textSize = 16f; setTextColor(fg) }
        home.addView(clock)
        home.addView(date)

        home.addView(TextView(this).apply {
            text = "＋ Widget"; textSize = 14f; setTextColor(acc)
            setPadding(0, dp(8), 0, dp(8))
            setOnClickListener { pickWidget() }
            visibility = if (p.showWidgets) View.VISIBLE else View.GONE
        })
        widgetBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        home.addView(ScrollView(this).apply { addView(widgetBox) }, LinearLayout.LayoutParams(-1, 0, 1f))

        topRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        home.addView(topRow, LinearLayout.LayoutParams(-1, -2))

        dock = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(8), dp(4), dp(8), dp(4))
            background = GradientDrawable().apply {
                cornerRadius = dp(24).toFloat()
                setColor(if (dark) 0x66000000 else 0x66FFFFFF)
            }
        }
        home.addView(dock, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })

        val bar = LinearLayout(this).apply { gravity = Gravity.CENTER }
        fun barBtn(t: String, act: () -> Unit) = TextView(this).apply {
            text = t; textSize = 28f; setTextColor(fg); gravity = Gravity.CENTER
            setPadding(dp(24), dp(8), dp(24), dp(8)); setOnClickListener { act() }
        }
        bar.addView(barBtn("📞") { startAct(Intent(Intent.ACTION_DIAL)) })
        bar.addView(barBtn("⌃") { openDrawer() })
        bar.addView(barBtn("📷") { startAct(Intent(MediaStore.ACTION_IMAGE_CAPTURE)) })
        home.addView(bar, LinearLayout.LayoutParams(-1, -2))
        root.addView(home, FrameLayout.LayoutParams(-1, -1))

        // drawer
        drawer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(if (dark) 0xF2000000.toInt() else 0xF2FFFFFF.toInt())
            setPadding(dp(12), dp(12), dp(12), dp(8))
            visibility = View.GONE
            isClickable = true
        }
        search = EditText(this).apply {
            hint = "Search apps…"; setTextColor(fg); setHintTextColor(0x88888888.toInt())
            isSingleLine = true; imeOptions = EditorInfo.IME_ACTION_SEARCH
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun afterTextChanged(s: Editable?) { refreshDrawer() }
            })
            setOnEditorActionListener { _, _, _ ->
                val q = text.toString()
                val r = visible(q)
                if (r.size == 1) launch(r[0]) else if (r.isEmpty() && q.isNotBlank()) web(q)
                true
            }
        }
        val head = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        head.addView(search, LinearLayout.LayoutParams(0, -2, 1f))
        head.addView(TextView(this).apply {
            text = "🌐"; textSize = 22f; setPadding(dp(12), dp(8), dp(12), dp(8))
            setOnClickListener { web(search.text.toString()) }
        })
        head.addView(TextView(this).apply {
            text = "✕"; textSize = 22f; setTextColor(fg); setPadding(dp(12), dp(8), dp(4), dp(8))
            setOnClickListener { closeDrawer() }
        })
        drawer.addView(head)

        adapter = AppAdapter()
        val grid = GridView(this).apply {
            numColumns = if (p.listMode) 1 else p.cols
            verticalSpacing = dp(4)
            setSelector(android.R.color.transparent)
            this.adapter = this@MainActivity.adapter
        }
        drawer.addView(grid, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(drawer, FrameLayout.LayoutParams(-1, -1))

        drawerOpen = false
        setContentView(root)
        updateClock()
        renderWidgets()
        refresh()
    }

    private inner class AppAdapter : BaseAdapter() {
        var items = listOf<App>()
        override fun getCount() = items.size
        override fun getItem(i: Int) = items[i]
        override fun getItemId(i: Int) = i.toLong()
        override fun getView(i: Int, v: View?, g: ViewGroup?): View =
            tile(items[i], p.iconDp, p.labels, p.listMode)
    }

    private fun tile(a: App, size: Int, label: Boolean, row: Boolean = false): LinearLayout {
        val t = LinearLayout(this).apply {
            orientation = if (row) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
            gravity = if (row) Gravity.CENTER_VERTICAL else Gravity.CENTER
            setPadding(dp(6), dp(8), dp(6), dp(8))
        }
        t.addView(ImageView(this).apply { setImageDrawable(a.icon) }, LinearLayout.LayoutParams(dp(size), dp(size)))
        if (label) {
            t.addView(TextView(this).apply {
                text = a.label; setTextColor(p.text()); maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                textSize = if (row) 16f else 12f
                gravity = if (row) Gravity.START else Gravity.CENTER
                setPadding(if (row) dp(12) else 0, dp(4), 0, 0)
            })
        }
        t.setOnClickListener { launch(a) }
        t.setOnLongClickListener { appMenu(a); true }
        return t
    }

    private fun refresh() {
        refreshDrawer()
        topRow.removeAllViews()
        if (p.showTop) {
            val hid = p.hidden
            apps.filter { it.pkg !in hid && p.count(it.pkg) > 0 }
                .sortedByDescending { p.count(it.pkg) }.take(5)
                .forEach { topRow.addView(tile(it, 40, true), LinearLayout.LayoutParams(0, -2, 1f)) }
        }
        dock.removeAllViews()
        dock.visibility = if (p.showDock) View.VISIBLE else View.GONE
        p.dock.mapNotNull { pk -> apps.find { it.pkg == pk } }
            .forEach { dock.addView(tile(it, p.iconDp, false), LinearLayout.LayoutParams(0, -2, 1f)) }
    }

    private fun refreshDrawer() {
        adapter.items = visible(search.text.toString())
        adapter.notifyDataSetChanged()
    }

    private fun updateClock() {
        val now = Date()
        clock.text = SimpleDateFormat(if (p.clock24) "HH:mm" else "h:mm a", Locale.getDefault()).format(now)
        var d = SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(now)
        if (p.showBattery) {
            val b = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val lvl = b?.getIntExtra("level", 0) ?: 0
            val sc = b?.getIntExtra("scale", 100) ?: 100
            d += "  •  🔋 ${lvl * 100 / sc}%"
        }
        date.text = d
    }

    // ---------- drawer ----------
    private fun openDrawer() {
        drawer.visibility = View.VISIBLE
        drawer.translationY = resources.displayMetrics.heightPixels.toFloat()
        drawer.animate().translationY(0f).setDuration(200).start()
        drawerOpen = true
    }

    private fun closeDrawer() {
        (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(search.windowToken, 0)
        drawerOpen = false
        drawer.animate().translationY(resources.displayMetrics.heightPixels.toFloat()).setDuration(180)
            .withEndAction { drawer.visibility = View.GONE; search.setText("") }.start()
    }

    // ---------- actions ----------
    private fun launch(a: App) {
        p.hit(a.pkg)
        startAct(a.intent)
    }

    private fun startAct(i: Intent) {
        try { startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        catch (e: Exception) { Toast.makeText(this, "Can't open", Toast.LENGTH_SHORT).show() }
    }

    private fun web(q: String) {
        if (q.isBlank()) return
        startAct(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(q))))
    }

    private fun openSettings() = startActivity(Intent(this, SettingsActivity::class.java))

    private fun expandPanel() {
        try {
            val sb = getSystemService("statusbar")
            Class.forName("android.app.StatusBarManager").getMethod("expandNotificationsPanel").invoke(sb)
        } catch (_: Exception) {}
    }

    private fun appMenu(a: App) {
        val inDock = a.pkg in p.dock
        val opts = arrayOf(if (inDock) "Remove from dock" else "Add to dock", "Hide app", "App info", "Uninstall")
        AlertDialog.Builder(this).setTitle(a.label).setItems(opts) { _, i ->
            when (i) {
                0 -> if (inDock) p.dock = p.dock - a.pkg
                     else if (p.dock.size < 5) p.dock = p.dock + a.pkg
                     else Toast.makeText(this, "Dock full (5)", Toast.LENGTH_SHORT).show()
                1 -> p.hidden = p.hidden + a.pkg
                2 -> startAct(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + a.pkg)))
                3 -> startAct(Intent(Intent.ACTION_DELETE, Uri.parse("package:" + a.pkg)))
            }
            refresh()
        }.show()
    }

    private fun homeMenu() {
        val opts = arrayOf("Change wallpaper", "Add widget", "Launcher settings")
        AlertDialog.Builder(this).setItems(opts) { _, i ->
            when (i) {
                0 -> startAct(Intent.createChooser(Intent(Intent.ACTION_SET_WALLPAPER), "Wallpaper"))
                1 -> pickWidget()
                2 -> openSettings()
            }
        }.show()
    }

    // ---------- widgets ----------
    private fun pickWidget() {
        val provs = awm.installedProviders
        val names = provs.map { it.loadLabel(packageManager) ?: it.provider.packageName }.toTypedArray()
        AlertDialog.Builder(this).setTitle("Add widget").setItems(names) { _, w -> bindWidget(provs[w]) }.show()
    }

    private fun bindWidget(info: AppWidgetProviderInfo) {
        val id = host.allocateAppWidgetId()
        pendingId = id
        if (awm.bindAppWidgetIdIfAllowed(id, info.provider)) {
            configureOrAdd(id)
        } else {
            startActivityForResult(
                Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider), REQ_BIND
            )
        }
    }

    private fun configureOrAdd(id: Int) {
        if (awm.getAppWidgetInfo(id)?.configure != null)
            host.startAppWidgetConfigureActivityForResult(this, id, 0, REQ_CFG, null)
        else addWidget(id)
    }

    private fun addWidget(id: Int) {
        p.widgets = p.widgets + id
        renderWidgets()
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        super.onActivityResult(req, res, data)
        when (req) {
            REQ_BIND -> if (res == RESULT_OK) configureOrAdd(pendingId) else host.deleteAppWidgetId(pendingId)
            REQ_CFG -> if (res == RESULT_OK) addWidget(pendingId) else host.deleteAppWidgetId(pendingId)
        }
    }

    private fun renderWidgets() {
        widgetBox.removeAllViews()
        if (!p.showWidgets) return
        for (id in p.widgets) {
            val info = awm.getAppWidgetInfo(id) ?: continue
            val v = host.createView(applicationContext, id, info)
            v.setOnLongClickListener {
                AlertDialog.Builder(this).setTitle("Remove widget?")
                    .setPositiveButton("Remove") { _, _ ->
                        host.deleteAppWidgetId(id); p.widgets = p.widgets - id; renderWidgets()
                    }.setNegativeButton("Cancel", null).show()
                true
            }
            widgetBox.addView(v, LinearLayout.LayoutParams(-1, maxOf(info.minHeight, dp(80))))
        }
    }
}
