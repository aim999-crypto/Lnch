package com.example.launcher

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView

class SettingsActivity : Activity() {
    private lateinit var p: Prefs

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        p = Prefs(this)
        build()
    }

    private fun build() {
        val fg = p.text()
        val acc = p.accentColor()
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(32), dp(16), dp(32))
        }

        fun head(t: String) {
            col.addView(TextView(this).apply {
                text = t.uppercase(); setTextColor(acc); textSize = 13f
                setPadding(0, dp(20), 0, dp(4))
            })
        }
        fun row(t: String, s: String?, act: () -> Unit) {
            val l = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, dp(10), 0, dp(10))
                setOnClickListener { act() }
            }
            l.addView(TextView(this).apply { text = t; setTextColor(fg); textSize = 16f })
            if (s != null) l.addView(TextView(this).apply {
                text = s; setTextColor(0xFF888888.toInt()); textSize = 13f
            })
            col.addView(l)
        }
        fun sw(t: String, cur: Boolean, on: (Boolean) -> Unit) {
            col.addView(Switch(this).apply {
                text = t; setTextColor(fg); textSize = 16f
                setPadding(0, dp(10), 0, dp(10))
                isChecked = cur
                setOnCheckedChangeListener { _, v -> on(v) }
            })
        }
        fun choice(t: String, opts: Array<String>, cur: Int, on: (Int) -> Unit) {
            row(t, opts[cur.coerceIn(0, opts.size - 1)]) {
                AlertDialog.Builder(this).setTitle(t).setItems(opts) { _, i -> on(i); build() }.show()
            }
        }

        head("Appearance")
        choice("Theme", arrayOf("System", "Light", "Dark"), p.theme) { p.theme = it }
        choice("Accent colour", Prefs.ACCENT_NAMES, p.accent) { p.accent = it }
        row("Wallpaper", "Pick a new wallpaper") {
            startActivity(Intent.createChooser(Intent(Intent.ACTION_SET_WALLPAPER), "Wallpaper"))
        }

        head("App drawer")
        sw("List view", p.listMode) { p.listMode = it }
        choice("Columns", arrayOf("3", "4", "5", "6"), p.cols - 3) { p.cols = it + 3 }
        val sizes = intArrayOf(40, 48, 52, 56, 64, 72)
        choice("Icon size", sizes.map { "$it dp" }.toTypedArray(), sizes.indexOf(p.iconDp).coerceAtLeast(0)) { p.iconDp = sizes[it] }
        sw("Show app names", p.labels) { p.labels = it }
        choice("Sort", arrayOf("A → Z", "Most used", "Z → A"), p.sortMode) { p.sortMode = it }

        head("Home screen")
        sw("Show clock", p.showClock) { p.showClock = it }
        sw("24-hour clock", p.clock24) { p.clock24 = it }
        sw("Show battery", p.showBattery) { p.showBattery = it }
        sw("Most-used row", p.showTop) { p.showTop = it }
        sw("Dock", p.showDock) { p.showDock = it }
        sw("Widgets", p.showWidgets) { p.showWidgets = it }

        head("Gestures")
        sw("Swipe up = drawer, swipe down = notifications", p.swipe) { p.swipe = it }
        sw("Double tap = launcher settings", p.doubleTap) { p.doubleTap = it }

        head("Apps")
        row("Hidden apps", "${p.hidden.size} hidden — tap to manage") { manageHidden() }
        row("Clear usage stats", "Resets most-used ordering") { p.clearUsage() }
        row("Remove all widgets", null) { p.widgets = emptyList() }

        head("System")
        row("Set as default launcher", null) { startActivity(Intent(Settings.ACTION_HOME_SETTINGS)) }
        row("Reset everything", "Back to defaults") { p.resetAll(); build() }

        setContentView(ScrollView(this).apply {
            setBackgroundColor(if (p.dark()) 0xFF121212.toInt() else 0xFFFAFAFA.toInt())
            fitsSystemWindows = true
            addView(col)
        })
    }

    private fun manageHidden() {
        val pkgs = p.hidden.toList()
        if (pkgs.isEmpty()) return
        val names = pkgs.map {
            try { packageManager.getApplicationLabel(packageManager.getApplicationInfo(it, 0)).toString() }
            catch (_: Exception) { it }
        }.toTypedArray()
        val keep = BooleanArray(pkgs.size) { true }
        AlertDialog.Builder(this).setTitle("Checked = stays hidden")
            .setMultiChoiceItems(names, keep) { _, i, c -> keep[i] = c }
            .setPositiveButton("Save") { _, _ ->
                p.hidden = pkgs.filterIndexed { i, _ -> keep[i] }.toSet()
                build()
            }.setNegativeButton("Cancel", null).show()
    }
}
