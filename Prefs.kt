package com.example.launcher

import android.content.Context
import android.content.res.Configuration
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

fun Context.dp(x: Int): Int = (x * resources.displayMetrics.density).toInt()

class Prefs(private val ctx: Context) {
    private val sp = ctx.getSharedPreferences("launcher", Context.MODE_PRIVATE)
    private val use = ctx.getSharedPreferences("usage", Context.MODE_PRIVATE)

    private inner class P<T>(val k: String, val d: T) : ReadWriteProperty<Any?, T> {
        @Suppress("UNCHECKED_CAST")
        override fun getValue(thisRef: Any?, property: KProperty<*>): T = when (d) {
            is Int -> sp.getInt(k, d as Int) as T
            is Boolean -> sp.getBoolean(k, d as Boolean) as T
            is String -> (sp.getString(k, d as String) ?: d) as T
            else -> d
        }
        override fun setValue(thisRef: Any?, property: KProperty<*>, value: T) {
            val e = sp.edit()
            when (value) {
                is Int -> e.putInt(k, value)
                is Boolean -> e.putBoolean(k, value)
                is String -> e.putString(k, value)
            }
            e.apply()
        }
    }

    var theme by P("theme", 0)            // 0 system, 1 light, 2 dark
    var accent by P("accent", 0)
    var cols by P("cols", 4)
    var iconDp by P("iconDp", 52)
    var labels by P("labels", true)
    var listMode by P("listMode", false)
    var sortMode by P("sortMode", 0)      // 0 A-Z, 1 most used, 2 Z-A
    var clock24 by P("clock24", true)
    var showClock by P("showClock", true)
    var showBattery by P("showBattery", true)
    var showTop by P("showTop", true)
    var showDock by P("showDock", true)
    var showWidgets by P("showWidgets", true)
    var swipe by P("swipe", true)
    var doubleTap by P("doubleTap", true)
    private var dockCsv by P("dock", "")
    private var widgetCsv by P("widgets", "")

    var dock: List<String>
        get() = dockCsv.split(",").filter { it.isNotEmpty() }
        set(v) { dockCsv = v.joinToString(",") }

    var widgets: List<Int>
        get() = widgetCsv.split(",").mapNotNull { it.toIntOrNull() }
        set(v) { widgetCsv = v.joinToString(",") }

    var hidden: Set<String>
        get() = (sp.getStringSet("hidden", emptySet()) ?: emptySet()).toSet()
        set(v) { sp.edit().putStringSet("hidden", v).apply() }

    fun count(pkg: String) = use.getInt(pkg, 0)
    fun hit(pkg: String) { use.edit().putInt(pkg, count(pkg) + 1).apply() }
    fun clearUsage() { use.edit().clear().apply() }
    fun resetAll() { sp.edit().clear().apply(); use.edit().clear().apply() }

    fun dark(): Boolean = when (theme) {
        1 -> false
        2 -> true
        else -> (ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
    }

    fun text(): Int = if (dark()) 0xFFFFFFFF.toInt() else 0xFF111111.toInt()

    companion object {
        val ACCENTS = intArrayOf(
            0xFF2196F3.toInt(), 0xFF4CAF50.toInt(), 0xFFF44336.toInt(),
            0xFF9C27B0.toInt(), 0xFFFF9800.toInt(), 0xFF009688.toInt()
        )
        val ACCENT_NAMES = arrayOf("Blue", "Green", "Red", "Purple", "Orange", "Teal")
    }
    fun accentColor(): Int = ACCENTS[accent.coerceIn(0, ACCENTS.size - 1)]
}
