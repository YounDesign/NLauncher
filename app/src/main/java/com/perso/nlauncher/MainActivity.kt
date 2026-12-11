package com.perso.nlauncher

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.media.MediaMetadata
import android.media.session.PlaybackState
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.service.notification.StatusBarNotification
import android.text.Editable
import android.text.Spannable
import android.text.SpannableStringBuilder
import android.text.TextUtils
import android.text.TextWatcher
import android.text.style.StyleSpan
import android.util.TypedValue
import android.view.GestureDetector
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextClock
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import kotlin.math.abs

private const val MP = ViewGroup.LayoutParams.MATCH_PARENT
private const val WC = ViewGroup.LayoutParams.WRAP_CONTENT
private const val LETTERS = "#ABCDEFGHIJKLMNOPQRSTUVWXYZ"

class VH(val tv: TextView) : RecyclerView.ViewHolder(tv)

class MainActivity : AppCompatActivity() {
    private lateinit var prefs: Prefs
    private lateinit var root: FrameLayout
    private lateinit var home: LinearLayout
    private lateinit var clockBox: LinearLayout
    private lateinit var timeView: TextClock
    private lateinit var dateView: TextClock
    private lateinit var widgetBox: LinearLayout
    private lateinit var favBox: LinearLayout
    private lateinit var drawer: LinearLayout
    private lateinit var body: LinearLayout
    private lateinit var search: EditText
    private lateinit var recycler: RecyclerView
    private lateinit var bar: LinearLayout
    private lateinit var gd: GestureDetector
    private val adapter = AppAdapter()
    private val handler = Handler(Looper.getMainLooper())
    private var all = listOf<AppEntry>()
    private var barActive = false
    private var lastIdx = -1
    private var lastSig = ""

    private val ticker = object : Runnable {
        override fun run() { refreshWidgets(); handler.postDelayed(this, 2000) }
    }
    private val backCb = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() { closeDrawer() }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun face() = Typeface.create(prefs.fontFamily, Typeface.NORMAL)
    private fun scrim() = (prefs.dim * 255 / 100) shl 24
    private fun drawerBg() = ((prefs.drawerOpacity * 255 / 100) shl 24) or 0x101014

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        onBackPressedDispatcher.addCallback(this, backCb)

        root = FrameLayout(this)
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, ins ->
            val i = ins.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime())
            v.setPadding(0, i.top, 0, i.bottom)
            ins
        }

        // ---------- Accueil ----------
        home = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(28), dp(24), dp(28), dp(24))
            setOnLongClickListener { runAction(prefs.action("long")); true }
        }
        timeView = TextClock(this)
        dateView = TextClock(this).apply { setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f) }
        clockBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(timeView, LinearLayout.LayoutParams(WC, WC))
            addView(dateView, LinearLayout.LayoutParams(WC, WC))
        }
        widgetBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(12), 0, dp(12))
        }
        favBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        home.addView(clockBox, LinearLayout.LayoutParams(MP, WC))
        home.addView(View(this), LinearLayout.LayoutParams(MP, 0, 1f))
        home.addView(favBox, LinearLayout.LayoutParams(MP, WC))

        // ---------- Tiroir ----------
        search = EditText(this).apply {
            hint = "Rechercher une app…"
            setHintTextColor(0x88FFFFFF.toInt())
            setTextColor(0xFFFFFFFF.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            background = null
            setSingleLine(true)
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            setPadding(dp(28), dp(20), dp(28), dp(12))
            addTextChangedListener(object : TextWatcher {
                override fun afterTextChanged(s: Editable?) {
                    applyFilter(s?.toString() ?: "")
                    if (prefs.autoLaunch && !s.isNullOrBlank() && adapter.items.size == 1) launch(adapter.items[0])
                }
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            })
            setOnEditorActionListener { _, _, _ -> adapter.items.firstOrNull()?.let { launch(it) }; true }
        }
        recycler = RecyclerView(this).apply {
            layoutManager = LinearLayoutManager(this@MainActivity)
            adapter = this@MainActivity.adapter
            setPadding(dp(28), 0, dp(28), dp(8))
            clipToPadding = false
        }
        bar = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        for (c in LETTERS) {
            bar.addView(TextView(this).apply {
                text = c.toString()
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                setTextColor(0xCCFFFFFF.toInt())
                gravity = Gravity.CENTER
            }, LinearLayout.LayoutParams(MP, 0, 1f))
        }
        bar.setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { barActive = false; lastIdx = -1 }
                else -> {
                    barActive = true
                    v.parent.requestDisallowInterceptTouchEvent(true)
                    val idx = ((e.y / v.height) * LETTERS.length).toInt().coerceIn(0, LETTERS.length - 1)
                    if (idx != lastIdx) {
                        lastIdx = idx
                        if (prefs.haptics) v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        jumpTo(LETTERS[idx])
                    }
                }
            }
            true
        }
        body = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        drawer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            addView(search, LinearLayout.LayoutParams(MP, WC))
            addView(body, LinearLayout.LayoutParams(MP, 0, 1f))
        }

        root.addView(home, FrameLayout.LayoutParams(MP, MP))
        root.addView(drawer, FrameLayout.LayoutParams(MP, MP))
        setContentView(root)

        // ---------- Gestes ----------
        gd = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onFling(e1: MotionEvent?, e2: MotionEvent, vx: Float, vy: Float): Boolean {
                if (e1 == null || barActive) return false
                val dy = e2.y - e1.y
                val dx = e2.x - e1.x
                if (maxOf(abs(dx), abs(dy)) < dp(80)) return false
                val vertical = abs(dy) >= abs(dx)
                if (drawer.visibility == View.VISIBLE) {
                    if (vertical && dy > 0 && !recycler.canScrollVertically(-1)) { closeDrawer(); return true }
                    return false
                }
                val key = if (vertical) { if (dy < 0) "up" else "down" } else { if (dx < 0) "left" else "right" }
                return runAction(prefs.action(key))
            }
            override fun onDoubleTap(e: MotionEvent): Boolean {
                if (drawer.visibility != View.VISIBLE) runAction(prefs.action("dbl"))
                return true
            }
        })
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        gd.onTouchEvent(ev)
        return super.dispatchTouchEvent(ev)
    }

    override fun onResume() {
        super.onResume()
        reload()
        NotifService.onChange = { handler.post { refreshWidgets() } }
        handler.removeCallbacks(ticker)
        handler.post(ticker)
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(ticker)
        NotifService.onChange = null
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        closeDrawer()
    }

    // ---------- Actions configurables ----------
    private fun runAction(a: String): Boolean {
        when {
            a == "drawer" -> openDrawer()
            a == "notif" -> expandNotifications()
            a == "lock" -> if (!LockService.lock())
                Toast.makeText(this, "Active le service d'accessibilité NLauncher (Réglages)", Toast.LENGTH_LONG).show()
            a == "settings" -> startActivity(Intent(this, SettingsActivity::class.java))
            a.startsWith("app:") -> packageManager.getLaunchIntentForPackage(a.substring(4))?.let { startActivity(it) }
            else -> return false
        }
        return true
    }

    private fun expandNotifications() {
        try {
            Class.forName("android.app.StatusBarManager").getMethod("expandNotificationsPanel")
                .invoke(getSystemService("statusbar"))
        } catch (_: Exception) {}
    }

    // ---------- Données / affichage ----------
    private fun reload() {
        val right = prefs.alignRight
        val gravity = if (right) Gravity.END else Gravity.START
        all = loadApps(prefs)
        val byPkg = all.reversed().associateBy { it.pkg }

        if (drawer.visibility != View.VISIBLE) root.setBackgroundColor(scrim()) else root.setBackgroundColor(drawerBg())
        val ctl = WindowCompat.getInsetsController(window, window.decorView)
        if (prefs.hideStatus) ctl.hide(WindowInsetsCompat.Type.statusBars()) else ctl.show(WindowInsetsCompat.Type.statusBars())

        // Horloge
        val f12 = if (prefs.clock24) "HH:mm" else "h:mm"
        timeView.format12Hour = f12; timeView.format24Hour = f12
        timeView.setTextSize(TypedValue.COMPLEX_UNIT_SP, prefs.clockSize.toFloat())
        timeView.setTextColor(prefs.textColor); timeView.typeface = face()
        dateView.format12Hour = "EEEE d MMMM"; dateView.format24Hour = "EEEE d MMMM"
        dateView.setTextColor(prefs.textColor); dateView.alpha = 0.8f; dateView.typeface = face()
        dateView.visibility = if (prefs.showDate) View.VISIBLE else View.GONE
        clockBox.visibility = if (prefs.showClock) View.VISIBLE else View.GONE
        clockBox.gravity = gravity

        // Position des widgets
        home.removeView(widgetBox)
        home.addView(widgetBox, if (prefs.widgetsTop) 1 else 2, LinearLayout.LayoutParams(MP, WC))
        widgetBox.gravity = gravity

        // Favoris
        favBox.removeAllViews()
        val favs = prefs.favorites.mapNotNull { byPkg[it] }
        if (favs.isEmpty()) {
            favBox.addView(TextView(this).apply {
                text = "Ouvre le tiroir d'apps puis appuie longuement sur une app pour l'ajouter aux favoris."
                setTextColor(prefs.textColor); alpha = 0.7f
                this.gravity = gravity
            }, LinearLayout.LayoutParams(MP, WC))
        }
        for (a in favs) {
            val tv = TextView(this)
            row(tv, a, prefs.fontSize.toFloat())
            favBox.addView(tv, LinearLayout.LayoutParams(MP, WC))
        }

        // Tiroir
        body.removeAllViews()
        val barLp = LinearLayout.LayoutParams(dp(30), MP)
        val listLp = LinearLayout.LayoutParams(0, MP, 1f)
        if (right) { body.addView(bar, barLp); body.addView(recycler, listLp) }
        else { body.addView(recycler, listLp); body.addView(bar, barLp) }
        applyFilter(search.text.toString())
        refreshWidgets(true)
    }

    private fun applyFilter(q: String) {
        val n = norm(q.trim())
        adapter.items = if (n.isEmpty()) all else all.filter { norm(it.label).contains(n) }
        adapter.notifyDataSetChanged()
        bar.visibility = if (n.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun jumpTo(c: Char) {
        val items = adapter.items
        var p = items.indexOfFirst { sortKey(it.label) >= c }
        if (p < 0) p = items.size - 1
        if (p >= 0) (recycler.layoutManager as LinearLayoutManager).scrollToPositionWithOffset(p, 0)
    }

    // ---------- Widgets notifications + musique ----------
    private fun refreshWidgets(force: Boolean = false) {
        val access = NotifService.hasAccess(this)
        val right = prefs.alignRight
        val gravity = if (right) Gravity.END else Gravity.START
        val notifs = if (prefs.showNotifs && access) NotifService.active().filter {
            !it.isOngoing && (it.notification.flags and Notification.FLAG_GROUP_SUMMARY) == 0 && it.packageName != packageName
        }.sortedByDescending { it.postTime } else emptyList()
        val shown = notifs.take(prefs.notifMax)
        val mc = if (prefs.showMusic && access) NotifService.controller(this) else null
        val md = mc?.metadata
        val title = md?.getString(MediaMetadata.METADATA_KEY_TITLE)
        val artist = md?.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: md?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
        val playing = mc?.playbackState?.state == PlaybackState.STATE_PLAYING
        val wantsWidgets = prefs.showNotifs || prefs.showMusic

        val sig = "$access|$right|$title|$artist|$playing|${notifs.size}|${prefs.notifText}|" +
            shown.joinToString { it.key + it.postTime }
        if (!force && sig == lastSig) return
        lastSig = sig
        widgetBox.removeAllViews()

        if (!access && wantsWidgets) {
            widgetBox.addView(small("Touche ici pour autoriser l'accès aux notifications (widgets)", 0.7f).apply {
                setOnClickListener { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
            }, LinearLayout.LayoutParams(MP, WC))
        }

        if (mc != null && !title.isNullOrBlank()) {
            widgetBox.addView(TextView(this).apply {
                text = title; setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f); setTextColor(prefs.textColor)
                typeface = Typeface.create(prefs.fontFamily, Typeface.BOLD)
                maxLines = 1; ellipsize = TextUtils.TruncateAt.END; this.gravity = gravity
            }, LinearLayout.LayoutParams(MP, WC))
            if (!artist.isNullOrBlank()) widgetBox.addView(small(artist, 0.75f), LinearLayout.LayoutParams(MP, WC))
            val ctrl = mc.transportControls
            val buttons = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; this.gravity = gravity }
            fun btn(t: String, f: () -> Unit) = TextView(this).apply {
                text = t; setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f); setTextColor(prefs.textColor)
                setPadding(dp(14), dp(6), dp(14), dp(6)); setOnClickListener { f() }
            }
            buttons.addView(btn("⏮") { ctrl.skipToPrevious() })
            buttons.addView(btn(if (playing) "⏸" else "▶") { if (playing) ctrl.pause() else ctrl.play() })
            buttons.addView(btn("⏭") { ctrl.skipToNext() })
            widgetBox.addView(buttons, LinearLayout.LayoutParams(MP, WC))
        }

        if (notifs.isNotEmpty()) {
            widgetBox.addView(small("${notifs.size} notification(s) · Tout effacer", 0.6f).apply {
                setPadding(0, dp(10), 0, dp(4)); setOnClickListener { NotifService.cancelAll() }
            }, LinearLayout.LayoutParams(MP, WC))
            for (s in shown) {
                val ex = s.notification.extras
                val t = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: ""
                val x = ex.getCharSequence(Notification.EXTRA_TEXT)?.toString() ?: ""
                val app = try { packageManager.getApplicationLabel(packageManager.getApplicationInfo(s.packageName, 0)).toString() }
                          catch (_: Exception) { s.packageName }
                val first = "$app · $t"
                val sb = SpannableStringBuilder(first)
                sb.setSpan(StyleSpan(Typeface.BOLD), 0, first.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                if (prefs.notifText && x.isNotEmpty()) sb.append("\n").append(x)
                widgetBox.addView(TextView(this).apply {
                    text = sb; setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f); setTextColor(prefs.textColor)
                    typeface = face(); alpha = 0.9f; maxLines = 2; ellipsize = TextUtils.TruncateAt.END
                    this.gravity = gravity; setPadding(0, dp(6), 0, dp(6))
                    setOnClickListener { openNotif(s) }
                    setOnLongClickListener { NotifService.cancel(s.key); true }
                }, LinearLayout.LayoutParams(MP, WC))
            }
        }
    }

    private fun small(t: String, a: Float) = TextView(this).apply {
        text = t; setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f); setTextColor(prefs.textColor); alpha = a
        typeface = face(); gravity = if (prefs.alignRight) Gravity.END else Gravity.START
    }

    private fun openNotif(s: StatusBarNotification) {
        try { s.notification.contentIntent?.send() } catch (_: Exception) {}
        if ((s.notification.flags and Notification.FLAG_AUTO_CANCEL) != 0) NotifService.cancel(s.key)
    }

    // ---------- Ligne d'app ----------
    private fun row(tv: TextView, a: AppEntry, sp: Float) {
        val right = prefs.alignRight
        tv.text = a.label
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        tv.setTextColor(prefs.textColor)
        tv.typeface = face()
        tv.setShadowLayer(6f, 0f, 2f, 0x99000000.toInt())
        tv.gravity = Gravity.CENTER_VERTICAL or (if (right) Gravity.END else Gravity.START)
        tv.setPadding(0, dp(8), 0, dp(8))
        tv.compoundDrawablePadding = dp(14)
        tv.setCompoundDrawables(null, null, null, null)
        if (prefs.showIcons) {
            try {
                val d = packageManager.getActivityIcon(ComponentName(a.pkg, a.cls))
                val s = dp(sp.toInt() + 8)
                d.setBounds(0, 0, s, s)
                if (right) tv.setCompoundDrawables(null, null, d, null) else tv.setCompoundDrawables(d, null, null, null)
            } catch (_: Exception) {}
        }
        tv.setOnClickListener { launch(a) }
        tv.setOnLongClickListener { showMenu(a); true }
    }

    private fun launch(a: AppEntry) {
        try {
            startActivity(
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                    .setComponent(ComponentName(a.pkg, a.cls))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            )
        } catch (_: Exception) {
            Toast.makeText(this, "Impossible d'ouvrir ${a.label}", Toast.LENGTH_SHORT).show()
        }
        closeDrawer()
    }

    // ---------- Menu appui long ----------
    private fun showMenu(a: AppEntry) {
        val favs = prefs.favorites
        val labels = mutableListOf<String>()
        val actions = mutableListOf<() -> Unit>()
        fun add(l: String, f: () -> Unit) { labels.add(l); actions.add(f) }

        if (a.pkg in favs) {
            add("Retirer des favoris") { prefs.favorites = favs - a.pkg; reload() }
            if (favs.indexOf(a.pkg) > 0) add("Monter") {
                val m = favs.toMutableList(); val i = m.indexOf(a.pkg)
                m.removeAt(i); m.add(i - 1, a.pkg); prefs.favorites = m; reload()
            }
        } else add("Ajouter aux favoris") { prefs.favorites = favs + a.pkg; reload() }
        add("Renommer") { renameDialog(a) }
        add("Masquer") { prefs.hidden = prefs.hidden + a.pkg; prefs.favorites = favs - a.pkg; reload() }
        add("Infos de l'app") {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${a.pkg}")))
        }
        add("Désinstaller") { startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:${a.pkg}"))) }

        AlertDialog.Builder(this).setTitle(a.label)
            .setItems(labels.toTypedArray()) { _, i -> actions[i]() }
            .show()
    }

    private fun renameDialog(a: AppEntry) {
        val et = EditText(this).apply { setText(a.label); setSelectAllOnFocus(true); setPadding(dp(24), dp(16), dp(24), dp(16)) }
        AlertDialog.Builder(this).setTitle("Renommer")
            .setView(et)
            .setPositiveButton("OK") { _, _ -> prefs.setLabel(a.pkg, et.text.toString()); reload() }
            .setNeutralButton("Nom d'origine") { _, _ -> prefs.setLabel(a.pkg, null); reload() }
            .setNegativeButton("Annuler", null)
            .show()
    }

    // ---------- Tiroir ----------
    private fun openDrawer() {
        if (drawer.visibility == View.VISIBLE) return
        search.setText("")
        root.setBackgroundColor(drawerBg())
        drawer.alpha = 0f
        drawer.translationY = dp(48).toFloat()
        drawer.visibility = View.VISIBLE
        drawer.animate().alpha(1f).translationY(0f).setDuration(180).withEndAction(null).start()
        recycler.scrollToPosition(0)
        backCb.isEnabled = true
        if (prefs.autoKeyboard) {
            search.requestFocus()
            search.post { (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).showSoftInput(search, 0) }
        }
    }

    private fun closeDrawer() {
        if (drawer.visibility != View.VISIBLE) return
        (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager)
            .hideSoftInputFromWindow(search.windowToken, 0)
        backCb.isEnabled = false
        root.setBackgroundColor(scrim())
        drawer.animate().alpha(0f).translationY(dp(48).toFloat()).setDuration(150)
            .withEndAction { drawer.visibility = View.GONE }.start()
    }

    inner class AppAdapter : RecyclerView.Adapter<VH>() {
        var items: List<AppEntry> = emptyList()
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
            VH(TextView(parent.context).apply { layoutParams = RecyclerView.LayoutParams(MP, WC) })
        override fun onBindViewHolder(holder: VH, position: Int) {
            row(holder.tv, items[position], prefs.drawerFont.toFloat())
        }
        override fun getItemCount() = items.size
    }
}
