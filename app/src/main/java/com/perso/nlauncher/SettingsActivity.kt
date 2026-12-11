package com.perso.nlauncher

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.util.TypedValue
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat

private val ACTIONS = listOf(
    "Rien" to "none", "Tiroir d'apps" to "drawer", "Panneau de notifications" to "notif",
    "Verrouiller l'écran" to "lock", "Réglages NLauncher" to "settings"
)
private val FONTS = listOf(
    "Normal" to "sans-serif", "Fin" to "sans-serif-light", "Condensé" to "sans-serif-condensed",
    "Serif" to "serif", "Mono" to "monospace", "Décontracté" to "casual"
)
private val COLORS = listOf(
    "Blanc" to 0xFFFFFFFF.toInt(), "Jaune" to 0xFFFFEB3B.toInt(), "Cyan" to 0xFF4DD0E1.toInt(),
    "Vert" to 0xFF81C784.toInt(), "Rose" to 0xFFF48FB1.toInt(), "Orange" to 0xFFFFB74D.toInt()
).map { it.first to it.second.toString() }

class SettingsActivity : AppCompatActivity() {
    private lateinit var prefs: Prefs
    private lateinit var col: LinearLayout
    private lateinit var notifBtn: Button
    private lateinit var lockBtn: Button
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(32), dp(24), dp(48))
        }
        setContentView(ScrollView(this).apply { addView(col); fitsSystemWindows = true })

        col.addView(TextView(this).apply { text = "Réglages NLauncher"; setTextSize(TypedValue.COMPLEX_UNIT_SP, 28f) })

        section("Apparence")
        seek("Taille des favoris", 18, 44, { prefs.fontSize }) { prefs.fontSize = it }
        seek("Taille de la liste d'apps", 16, 36, { prefs.drawerFont }) { prefs.drawerFont = it }
        seek("Taille de l'horloge", 36, 96, { prefs.clockSize }) { prefs.clockSize = it }
        pick("Police", FONTS, { prefs.fontFamily }) { prefs.fontFamily = it }
        pick("Couleur du texte", COLORS, { prefs.textColor.toString() }) { prefs.textColor = it.toInt() }
        seek("Assombrissement du fond", 0, 80, { prefs.dim }, "%") { prefs.dim = it }
        seek("Opacité du tiroir", 50, 100, { prefs.drawerOpacity }, "%") { prefs.drawerOpacity = it }
        sw("Aligner à droite", prefs.alignRight) { prefs.alignRight = it }
        sw("Afficher les icônes", prefs.showIcons) { prefs.showIcons = it }
        sw("Masquer la barre d'état", prefs.hideStatus) { prefs.hideStatus = it }

        section("Accueil")
        sw("Afficher l'horloge", prefs.showClock) { prefs.showClock = it }
        sw("Afficher la date", prefs.showDate) { prefs.showDate = it }
        sw("Horloge 24 h", prefs.clock24) { prefs.clock24 = it }
        sw("Widgets en haut (sinon au-dessus des favoris)", prefs.widgetsTop) { prefs.widgetsTop = it }

        section("Widgets notifications et musique")
        sw("Afficher les notifications", prefs.showNotifs) { prefs.showNotifs = it }
        seek("Nombre de notifications affichées", 1, 8, { prefs.notifMax }) { prefs.notifMax = it }
        sw("Afficher le texte des notifications", prefs.notifText) { prefs.notifText = it }
        sw("Afficher le lecteur de musique", prefs.showMusic) { prefs.showMusic = it }
        notifBtn = btn("") { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
        col.addView(notifBtn)
        col.addView(note("Appui sur une notification : l'ouvre. Appui long : la supprime."))

        section("Tiroir d'apps")
        sw("Lancer automatiquement s'il reste 1 seul résultat", prefs.autoLaunch) { prefs.autoLaunch = it }
        sw("Ouvrir le clavier à l'ouverture", prefs.autoKeyboard) { prefs.autoKeyboard = it }
        sw("Vibration sur la barre alphabétique", prefs.haptics) { prefs.haptics = it }
        col.addView(btn("Apps masquées") { hiddenDialog() })

        section("Gestes")
        actionPicker("Balayer vers le haut", "up")
        actionPicker("Balayer vers le bas", "down")
        actionPicker("Balayer vers la gauche", "left")
        actionPicker("Balayer vers la droite", "right")
        actionPicker("Double tap", "dbl")
        actionPicker("Appui long sur le fond", "long")
        lockBtn = btn("") { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        col.addView(lockBtn)

        section("Système")
        col.addView(btn("Définir comme lanceur par défaut") { startActivity(Intent(Settings.ACTION_HOME_SETTINGS)) })
        col.addView(btn("Infos de l'app (autoriser les paramètres restreints)") {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        })
        col.addView(note("Android 13+ : si l'accès aux notifications ou l'accessibilité est grisé, ouvre les infos de l'app, menu ⋮, « Autoriser les paramètres restreints »."))
        col.addView(btn("Réinitialiser les noms personnalisés") {
            prefs.clearLabels(); Toast.makeText(this, "Noms réinitialisés", Toast.LENGTH_SHORT).show()
        })
    }

    override fun onResume() {
        super.onResume()
        val n = NotifService.hasAccess(this)
        notifBtn.text = "Accès aux notifications : " + if (n) "activé ✓" else "désactivé (toucher pour activer)"
        val en = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: ""
        lockBtn.text = "Service double tap / verrouillage : " + if (en.contains(packageName)) "activé ✓" else "désactivé (toucher pour activer)"
    }

    // ---------- Helpers UI ----------
    private fun section(t: String) = col.addView(TextView(this).apply {
        text = t; setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f); setTextColor(0xFF4DD0E1.toInt())
        setPadding(0, dp(28), 0, dp(6))
    })

    private fun note(t: String) = TextView(this).apply {
        text = t; setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f); alpha = 0.7f; setPadding(0, dp(4), 0, dp(8))
    }

    private fun sw(label: String, init: Boolean, onChange: (Boolean) -> Unit) = col.addView(SwitchCompat(this).apply {
        text = label; isChecked = init; setPadding(0, dp(12), 0, dp(12))
        setOnCheckedChangeListener { _, c -> onChange(c) }
    })

    private fun btn(label: String, onClick: () -> Unit) = Button(this).apply {
        text = label; setOnClickListener { onClick() }
    }

    private fun seek(label: String, lo: Int, hi: Int, get: () -> Int, suffix: String = "", set: (Int) -> Unit) {
        val tv = TextView(this)
        fun upd() { tv.text = "$label : ${get()}$suffix" }
        upd()
        col.addView(tv.apply { setPadding(0, dp(10), 0, 0) })
        col.addView(SeekBar(this).apply {
            this.max = hi - lo; progress = get() - lo
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) { set(p + lo); upd() }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        })
    }

    private fun pick(label: String, options: List<Pair<String, String>>, get: () -> String, set: (String) -> Unit) {
        val b = Button(this)
        fun upd() { b.text = "$label : ${options.firstOrNull { it.second == get() }?.first ?: get()}" }
        upd()
        b.setOnClickListener {
            AlertDialog.Builder(this).setTitle(label)
                .setItems(options.map { it.first }.toTypedArray()) { _, i -> set(options[i].second); upd() }.show()
        }
        col.addView(b)
    }

    private fun actionName(v: String): String {
        ACTIONS.firstOrNull { it.second == v }?.let { return it.first }
        if (v.startsWith("app:")) {
            val p = v.substring(4)
            return "App : " + (loadApps(prefs, true).firstOrNull { it.pkg == p }?.label ?: p)
        }
        return v
    }

    private fun actionPicker(label: String, key: String) {
        val b = Button(this)
        fun upd() { b.text = "$label : ${actionName(prefs.action(key))}" }
        upd()
        b.setOnClickListener {
            val names = ACTIONS.map { it.first } + "Lancer une app…"
            AlertDialog.Builder(this).setTitle(label).setItems(names.toTypedArray()) { _, i ->
                if (i < ACTIONS.size) { prefs.setAction(key, ACTIONS[i].second); upd() }
                else {
                    val apps = loadApps(prefs, true).distinctBy { it.pkg }
                    AlertDialog.Builder(this).setTitle("Choisir l'app")
                        .setItems(apps.map { it.label }.toTypedArray()) { _, j ->
                            prefs.setAction(key, "app:${apps[j].pkg}"); upd()
                        }.show()
                }
            }.show()
        }
        col.addView(b)
    }

    private fun hiddenDialog() {
        val apps = loadApps(prefs, true).distinctBy { it.pkg }
        val hid = prefs.hidden.toMutableSet()
        val checked = BooleanArray(apps.size) { apps[it].pkg in hid }
        AlertDialog.Builder(this).setTitle("Apps masquées")
            .setMultiChoiceItems(apps.map { it.label }.toTypedArray(), checked) { _, i, c ->
                if (c) hid.add(apps[i].pkg) else hid.remove(apps[i].pkg)
            }
            .setPositiveButton("OK") { _, _ -> prefs.hidden = hid }
            .setNegativeButton("Annuler", null)
            .show()
    }
}
