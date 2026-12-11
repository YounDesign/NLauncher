package com.perso.nlauncher

import android.content.Context
import android.content.Intent
import java.text.Normalizer
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

data class AppEntry(val pkg: String, val cls: String, val label: String)

class Prefs(ctx: Context) {
    private val sp = ctx.getSharedPreferences("nlauncher", Context.MODE_PRIVATE)

    private fun int(k: String, d: Int) = object : ReadWriteProperty<Any?, Int> {
        override fun getValue(thisRef: Any?, property: KProperty<*>) = sp.getInt(k, d)
        override fun setValue(thisRef: Any?, property: KProperty<*>, value: Int) { sp.edit().putInt(k, value).apply() }
    }
    private fun bool(k: String, d: Boolean) = object : ReadWriteProperty<Any?, Boolean> {
        override fun getValue(thisRef: Any?, property: KProperty<*>) = sp.getBoolean(k, d)
        override fun setValue(thisRef: Any?, property: KProperty<*>, value: Boolean) { sp.edit().putBoolean(k, value).apply() }
    }
    private fun str(k: String, d: String) = object : ReadWriteProperty<Any?, String> {
        override fun getValue(thisRef: Any?, property: KProperty<*>) = sp.getString(k, d) ?: d
        override fun setValue(thisRef: Any?, property: KProperty<*>, value: String) { sp.edit().putString(k, value).apply() }
    }

    // Apparence
    var fontSize by int("fs", 30)
    var drawerFont by int("dfs", 24)
    var clockSize by int("cs", 64)
    var fontFamily by str("ff", "sans-serif")
    var textColor by int("tc", 0xFFFFFFFF.toInt())
    var dim by int("dim", 33)
    var drawerOpacity by int("dop", 95)
    var alignRight by bool("right", false)
    var showIcons by bool("icons", false)
    var hideStatus by bool("hidestatus", false)
    // Accueil
    var showClock by bool("clock", true)
    var showDate by bool("date", true)
    var clock24 by bool("c24", true)
    var widgetsTop by bool("wtop", false)
    // Widgets
    var showNotifs by bool("notifs", true)
    var notifMax by int("nmax", 3)
    var notifText by bool("ntext", true)
    var showMusic by bool("music", true)
    // Tiroir
    var autoLaunch by bool("autol", false)
    var autoKeyboard by bool("autok", false)
    var haptics by bool("hap", true)

    var favorites: List<String>
        get() = (sp.getString("fav", "") ?: "").split("\n").filter { it.isNotBlank() }
        set(v) { sp.edit().putString("fav", v.joinToString("\n")).apply() }

    var hidden: Set<String>
        get() = HashSet(sp.getStringSet("hid", emptySet()) ?: emptySet())
        set(v) { sp.edit().putStringSet("hid", HashSet(v)).apply() }

    fun action(k: String): String = sp.getString("act_$k", DEFAULT_ACTIONS[k]) ?: "none"
    fun setAction(k: String, v: String) { sp.edit().putString("act_$k", v).apply() }

    fun label(pkg: String): String? = sp.getString("n_$pkg", null)
    fun setLabel(pkg: String, l: String?) {
        val e = sp.edit()
        if (l.isNullOrBlank()) e.remove("n_$pkg") else e.putString("n_$pkg", l.trim())
        e.apply()
    }
    fun clearLabels() {
        val e = sp.edit()
        sp.all.keys.filter { it.startsWith("n_") }.forEach { e.remove(it) }
        e.apply()
    }

    companion object {
        val DEFAULT_ACTIONS = mapOf(
            "up" to "drawer", "down" to "notif", "left" to "none",
            "right" to "none", "dbl" to "lock", "long" to "settings"
        )
    }
}

fun norm(s: String): String =
    Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").lowercase()

fun sortKey(s: String): Char {
    val c = Normalizer.normalize(s.trim(), Normalizer.Form.NFD).firstOrNull()?.uppercaseChar() ?: '#'
    return if (c in 'A'..'Z') c else '#'
}

fun Context.loadApps(prefs: Prefs, includeHidden: Boolean = false): List<AppEntry> {
    val hid = prefs.hidden
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return packageManager.queryIntentActivities(intent, 0)
        .filter { includeHidden || it.activityInfo.packageName !in hid }
        .map {
            val p = it.activityInfo.packageName
            AppEntry(p, it.activityInfo.name, prefs.label(p) ?: it.loadLabel(packageManager).toString())
        }
        .sortedWith(compareBy({ sortKey(it.label) }, { it.label.lowercase() }))
}
