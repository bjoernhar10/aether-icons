package de.local.blackiconpack

import android.app.*
import android.app.usage.*
import android.content.*
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.os.*
import android.provider.Settings
import android.view.*
import android.view.WindowManager.LayoutParams as LP
import android.widget.*
import androidx.core.content.ContextCompat
import androidx.core.view.*
import kotlin.math.*

const val DOCK_KEY = "dockKey"

fun dockKeyTarget(mode: String, homeScreen: Boolean): String =
    when {
        mode == "drawer" -> "hide"
        homeScreen -> "drawer"
        mode == "bar" || mode == "keyboard" -> "hide"
        else -> "keyboard"
    }

class DockService : Service() {
    private val wm by lazy { getSystemService(WindowManager::class.java) }
    private val handler = Handler(Looper.getMainLooper())
    private var window: FrameLayout? = null
    private var mode = "hidden"
    private var apps = emptyList<Logo>()
    private var foreground: ComponentName? = null
    private var atHome = false
    private var home: ComponentName? = null
    private var lastQuery = 0L
    private var muted = false
    private val hide = Runnable { dismiss() }
    private val ops by lazy { getSystemService(AppOpsManager::class.java) }
    private val permission =
        AppOpsManager.OnOpChangedListener { _, pkg ->
            if (pkg == packageName) handler.post { if (!Settings.canDrawOverlays(this)) stopDock() }
        }

    private fun stopDock() {
        dockPrefs().edit().putBoolean("enabled", false).apply()
        remove()
        stopSelf()
    }

    private val changes =
        object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                when (i.action) {
                    Intent.ACTION_SCREEN_OFF -> {
                        mode = "hidden"
                        remove()
                        handler.removeCallbacks(monitor)
                    }
                    Intent.ACTION_USER_PRESENT,
                    Intent.ACTION_SCREEN_ON -> {
                        home = homeActivity()
                        watch()
                        render("hidden")
                    }
                    else -> {
                        if (
                            i.action == Intent.ACTION_PACKAGE_REMOVED &&
                                !i.getBooleanExtra(Intent.EXTRA_REPLACING, false)
                        ) {
                            val d = DockConfig(c)
                            for (key in listOf("pins", "exclude")) d.save(
                                key,
                                d.list(key).filterNot {
                                    it.substringBefore('/') == i.data?.schemeSpecificPart
                                },
                            )
                        }
                        home = homeActivity()
                        apps = dockApps()
                        render(mode)
                    }
                }
            }
        }

    override fun onCreate() {
        super.onCreate()
        ContextCompat.registerReceiver(
            this,
            changes,
            IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_USER_PRESENT)
            },
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        ContextCompat.registerReceiver(
            this,
            changes,
            IntentFilter().apply {
                addAction(Intent.ACTION_PACKAGE_ADDED)
                addAction(Intent.ACTION_PACKAGE_REMOVED)
                addAction(Intent.ACTION_PACKAGE_CHANGED)
                addDataScheme("package")
            },
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        ops.startWatchingMode(AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW, packageName, permission)
    }

    private fun notification(d: DockConfig): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel("dock", "Aether Dock", NotificationManager.IMPORTANCE_LOW)
        )
        fun action(cmd: String) =
            PendingIntent.getService(
                this,
                cmd.hashCode(),
                Intent(this, DockService::class.java).setAction(cmd),
                PendingIntent.FLAG_IMMUTABLE,
            )
        return Notification.Builder(this, "dock")
            .setSmallIcon(R.drawable.dock_tile)
            .setContentTitle("Aether Dock")
            .setContentText(d.t("Dock ein- oder ausblenden"))
            .setContentIntent(action("toggle"))
            .setOngoing(true)
            .addAction(Notification.Action.Builder(null, d.t("Beenden"), action("stop")).build())
            .build()
    }

    override fun onStartCommand(i: Intent?, flags: Int, id: Int): Int {
        val d = DockConfig(this)
        if (i?.action == "stop" || !d.enabled()) {
            stopDock()
            return START_NOT_STICKY
        }
        try {
            startForeground(417, notification(d))
        } catch (e: RuntimeException) {
            stopDock()
            return START_NOT_STICKY
        }
        if (apps.isEmpty()) apps = dockApps()
        if (i?.action == "refresh" || home == null) home = homeActivity()
        checkKeyHome = i?.action == DOCK_KEY
        watch()
        val keyAtHome = checkKeyHome && home != null && foreground == home
        checkKeyHome = false
        val target =
            when (i?.action) {
                DOCK_KEY -> dockKeyTarget(mode, keyAtHome)
                "toggle" ->
                    if ((mode == "bar" && !atHome) || mode == "drawer" || mode == "keyboard") "hide"
                    else "keyboard"
                "show" -> "bar"
                "drawer" -> "drawer"
                "refresh" -> if (mode == "keyboard" || mode == "drawer") mode else "hidden"
                else -> mode
            }
        if (target == "hide") dismiss() else render(target)
        return START_STICKY
    }

    private fun locked() =
        getSystemService(KeyguardManager::class.java).isKeyguardLocked ||
            !getSystemService(PowerManager::class.java).isInteractive

    private var checkKeyHome = false
    private val monitor =
        object : Runnable {
            override fun run() {
                val d = DockConfig(this@DockService)
                if (locked()) {
                    remove()
                    return
                }
                val excluded = d.list("exclude")
                val trackHome = d.b("homeOnly")
                val periodic = trackHome || excluded.isNotEmpty()
                val active = (periodic || checkKeyHome) && usageAllowed()
                if (active) {
                    val now = System.currentTimeMillis()
                    val events =
                        runCatching {
                                getSystemService(UsageStatsManager::class.java)
                                    .queryEvents(
                                        if (lastQuery == 0L || lastQuery > now) now - 600000
                                        else lastQuery,
                                        now,
                                    )
                            }
                            .getOrNull()
                    lastQuery = now
                    val e = UsageEvents.Event()
                    while (events != null && events.hasNextEvent()) {
                        events.getNextEvent(e)
                        val name = e.className ?: continue
                        if (name == DockShortcut::class.java.name) continue
                        val component = ComponentName(e.packageName, name)
                        when (e.eventType) {
                            UsageEvents.Event.MOVE_TO_FOREGROUND -> foreground = component
                            UsageEvents.Event.MOVE_TO_BACKGROUND ->
                                if (foreground == component) foreground = null
                        }
                    }
                } else {
                    foreground = null
                    lastQuery = 0
                }
                val onHome = active && trackHome && foreground != null && foreground == home
                val blocked =
                    active && excluded.any { it.substringBefore('/') == foreground?.packageName }
                if (muted != blocked || atHome != onHome) {
                    atHome = onHome
                    muted = blocked
                    render("hidden")
                }
                if (active && periodic) handler.postDelayed(this, if (trackHome) 650L else 1600L)
            }
        }

    private fun watch() {
        handler.removeCallbacks(monitor)
        monitor.run()
    }

    private fun remove() {
        handler.removeCallbacks(hide)
        window?.let {
            it.animate().cancel()
            runCatching { wm.removeViewImmediate(it) }
        }
        window = null
    }

    private fun dismiss() {
        val v = window ?: return
        val d = DockConfig(this)
        val next = "hidden"
        v.animate()
            .alpha(0f)
            .setDuration(d.n("speed", 160).toLong())
            .withEndAction { if (window === v) render(next) }
            .start()
    }

    private fun timeout(d: DockConfig) {
        handler.removeCallbacks(hide)
        if (!d.b("homeOnly") && d.n("mode", 1) == 1 && mode == "bar")
            handler.postDelayed(hide, d.n("delay", 5) * 1000L)
    }

    private fun render(request: String, initial: String = "") {
        remove()
        val d = DockConfig(this)
        if (!d.enabled()) {
            stopDock()
            return
        }
        if (muted || locked()) {
            mode = "hidden"
            return
        }
        val edge = d.n("edge")
        val activation = d.n("trigger")
        mode =
            when {
                request == "hidden" -> d.restingWindow(atHome)
                else -> request
            }
        if (mode == "hidden") return
        val handle = mode == "handle"
        val drawer = mode == "drawer"
        val keyboard = mode == "keyboard"
        val side = if (handle) d.n("gestureEdge", edge) else edge
        val vertical = side >= 2
        val offset = dp(if (handle) d.n("inset", 4) else d.n("margin", 12))
        val dm = resources.displayMetrics
        var w = dm.widthPixels
        var h = dm.heightPixels
        if (Build.VERSION.SDK_INT >= 30) {
            val metrics = wm.currentWindowMetrics
            val ins =
                metrics.windowInsets.getInsetsIgnoringVisibility(
                    WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()
                )
            w = metrics.bounds.width() - ins.left - ins.right
            h = metrics.bounds.height() - ins.top - ins.bottom
        }
        val length = if (vertical) h else w
        val alignment = d.n(if (handle) "gestureAlign" else "align", 1)
        val gravity =
            listOf(Gravity.BOTTOM, Gravity.TOP, Gravity.LEFT, Gravity.RIGHT)[side] or
                (if (vertical) listOf(Gravity.TOP, Gravity.CENTER_VERTICAL, Gravity.BOTTOM)
                else listOf(Gravity.LEFT, Gravity.CENTER_HORIZONTAL, Gravity.RIGHT))[alignment]
        val limit =
            ((length - 2 * offset).coerceAtLeast(dp(70)) * d.n("length", 86) / 100).coerceAtLeast(
                dp(90)
            )
        val width =
            when {
                drawer -> min(dp(660), w - 2 * offset)
                handle -> dp(if (vertical) 8 else d.n("handle", 84))
                vertical -> dp(d.thickness)
                else -> limit
            }
        val height =
            when {
                drawer -> min(dp(520), h - 2 * offset)
                handle -> dp(if (vertical) d.n("handle", 84) else 8)
                vertical -> limit
                else -> dp(d.thickness)
            }
        val lp =
            LP(
                width,
                height,
                LP.TYPE_APPLICATION_OVERLAY,
                LP.FLAG_NOT_TOUCH_MODAL or
                    LP.FLAG_WATCH_OUTSIDE_TOUCH or
                    (if (!drawer && !keyboard) LP.FLAG_NOT_FOCUSABLE else 0),
                PixelFormat.TRANSLUCENT,
            )
        lp.gravity = gravity
        lp.x = if (vertical || alignment != 1) offset else 0
        lp.y = if (!vertical || alignment != 1) offset else 0
        lp.softInputMode = LP.SOFT_INPUT_ADJUST_RESIZE
        lp.title = "Aether Dock"
        if (!drawer && !keyboard && d.b("ime")) lp.flags = lp.flags or LP.FLAG_ALT_FOCUSABLE_IM
        val root =
            object : FrameLayout(this) {
                override fun dispatchTouchEvent(e: MotionEvent): Boolean {
                    if (e.action == MotionEvent.ACTION_OUTSIDE) {
                        if (
                            !handle &&
                                (drawer ||
                                    keyboard ||
                                    !d.b("homeOnly") && d.b("outside", true) && d.n("mode", 1) != 0)
                        )
                            dismiss()
                        return false
                    }
                    if (!handle) {
                        if (e.action == MotionEvent.ACTION_DOWN) handler.removeCallbacks(hide)
                        else if (
                            e.action == MotionEvent.ACTION_UP ||
                                e.action == MotionEvent.ACTION_CANCEL
                        )
                            timeout(d)
                    }
                    return super.dispatchTouchEvent(e)
                }

                var directSearch: EditText? = null

                override fun dispatchKeyEventPreIme(e: KeyEvent): Boolean {
                    if (
                        keyboard &&
                            e.action == KeyEvent.ACTION_DOWN &&
                            !e.isAltPressed &&
                            !e.isCtrlPressed &&
                            e.isPrintingKey &&
                            e.unicodeChar > 0
                    ) {
                        if (mode == "keyboard") return dispatchKeyEvent(e)
                        directSearch?.let { field ->
                            if (!field.isFocused && findFocus() != null)
                                return super.dispatchKeyEventPreIme(e)
                            val a = field.selectionStart.coerceAtLeast(0)
                            val b = field.selectionEnd.coerceAtLeast(0)
                            field.text.replace(
                                min(a, b),
                                max(a, b),
                                String(Character.toChars(e.unicodeChar)),
                            )
                            return true
                        }
                    }
                    return super.dispatchKeyEventPreIme(e)
                }

                override fun dispatchKeyEvent(e: KeyEvent): Boolean {
                    if (e.action == KeyEvent.ACTION_DOWN) {
                        if (
                            e.keyCode == KeyEvent.KEYCODE_ESCAPE ||
                                e.keyCode == KeyEvent.KEYCODE_BACK
                        ) {
                            dismiss()
                            return true
                        }
                        if (
                            mode == "keyboard" &&
                                e.isPrintingKey &&
                                !e.isAltPressed &&
                                !e.isCtrlPressed
                        ) {
                            // Keep the focused window when opening search so fast typing never
                            // crosses apps.
                            mode = "drawer"
                            ViewCompat.setOnApplyWindowInsetsListener(this, null)
                            lp.width = min(dp(660), w - 2 * offset)
                            lp.height = min(dp(520), h - 2 * offset)
                            removeAllViews()
                            val search =
                                drawerView(
                                    d,
                                    apps,
                                    lp.width,
                                    e.unicodeChar.toChar().toString(),
                                    { if (openDockApp(it)) dismiss() },
                                ) {
                                    dismiss()
                                }
                            addView(search, -1, -1)
                            wm.updateViewLayout(this, lp)
                            directSearch =
                                (search.getChildAt(0) as LinearLayout).getChildAt(0) as EditText
                            directSearch?.requestFocus()
                            return true
                        }
                    }
                    return super.dispatchKeyEvent(e)
                }
            }
        val launch: (Logo) -> Unit = { app ->
            if (app.component == "drawer") render("drawer")
            else if (openDockApp(app) && (drawer || keyboard || d.b("launch", true))) dismiss()
        }
        val body =
            when {
                handle ->
                    View(this).apply {
                        background =
                            android.graphics.drawable.GradientDrawable().apply {
                                cornerRadius = dp(6).toFloat()
                                setColor(0x77999999)
                            }
                        contentDescription = d.t("Dock öffnen")
                        var x = 0f
                        var y = 0f
                        setOnTouchListener { _, e ->
                            when (e.action) {
                                MotionEvent.ACTION_DOWN -> {
                                    x = e.rawX
                                    y = e.rawY
                                }
                                MotionEvent.ACTION_MOVE -> {
                                    val distance =
                                        when (side) {
                                            0 -> y - e.rawY
                                            1 -> e.rawY - y
                                            2 -> e.rawX - x
                                            else -> x - e.rawX
                                        }
                                    if (activation == 0 && distance >= dp(d.n("threshold", 24)))
                                        render("bar")
                                }
                                MotionEvent.ACTION_UP -> if (activation == 1) render("bar")
                            }
                            true
                        }
                    }
                drawer -> drawerView(d, apps, width, initial, launch) { dismiss() }
                else -> dockBar(d, apps, d.recent(apps), limit, launch)
            }
        root.addView(body, -1, -1)
        if (!drawer && (d.b("ime") || d.b("full"))) {
            ViewCompat.setOnApplyWindowInsetsListener(root) { _, ins ->
                val hideIme =
                    d.b("ime") && !keyboard && ins.isVisible(WindowInsetsCompat.Type.ime())
                val full =
                    !atHome && d.b("full") && !ins.isVisible(WindowInsetsCompat.Type.statusBars())
                if ((hideIme || full) && keyboard) {
                    root.post { if (root === window) dismiss() }
                }
                body.visibility = if (hideIme || full) View.INVISIBLE else View.VISIBLE
                val flags =
                    if (hideIme || full) lp.flags or LP.FLAG_NOT_TOUCHABLE
                    else lp.flags and LP.FLAG_NOT_TOUCHABLE.inv()
                if (flags != lp.flags) {
                    lp.flags = flags
                    root.post { if (root === window) wm.updateViewLayout(root, lp) }
                }
                ins
            }
        }
        window = root
        try {
            wm.addView(root, lp)
        } catch (e: RuntimeException) {
            stopDock()
            return
        }
        if (!handle) {
            root.alpha = 0f
            root.animate().alpha(1f).setDuration(d.n("speed", 160).toLong()).start()
            timeout(d)
        }
        if (drawer || keyboard)
            root.post {
                if (drawer)
                    (body as ViewGroup).findFocus()
                        ?: body
                            .getFocusables(View.FOCUS_FORWARD)
                            .firstOrNull { it is EditText }
                            ?.requestFocus()
                else
                    body
                        .getFocusables(View.FOCUS_FORWARD)
                        .firstOrNull { it.contentDescription != null }
                        ?.requestFocus()
                if (Build.VERSION.SDK_INT >= 33)
                    root.findOnBackInvokedDispatcher()?.registerOnBackInvokedCallback(
                        android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT
                    ) {
                        if (root === window) dismiss()
                    }
            }
    }

    override fun onConfigurationChanged(c: Configuration) {
        super.onConfigurationChanged(c)
        render(mode)
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        remove()
        ops.stopWatchingMode(permission)
        unregisterReceiver(changes)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?) = null
}
