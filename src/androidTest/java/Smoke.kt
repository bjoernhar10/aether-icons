package de.local.blackiconpack.test

import android.app.*
import android.content.*
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Bundle
import android.view.View
import android.widget.*
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import de.local.blackiconpack.*
import de.local.blackiconpack.R
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

class Smoke : Instrumentation() {
    private var exerciseDock = false

    override fun onCreate(arguments: Bundle?) {
        exerciseDock = arguments?.getString("dockKey") == "true"
        super.onCreate(arguments)
        start()
    }

    override fun onStart() {
        val report = Bundle()
        try {
            val c = targetContext
            check(dockKeyTarget("bar", true) == "drawer")
            check(dockKeyTarget("drawer", true) == "hide")
            check(dockKeyTarget("hidden", false) == "keyboard")
            check(dockKeyTarget("keyboard", false) == "hide")
            if (exerciseDock) {
                check(DockConfig(c).enabled() && c.usageAllowed())
                repeat(2) {
                    c.commandDock(DOCK_KEY)
                    Thread.sleep(1100)
                    sendStatus(2, Bundle().apply { putInt("press", it + 1) })
                    Thread.sleep(1400)
                }
                finish(Activity.RESULT_OK, report)
                return
            }
            check(isNewer("3.10", "3.9") && isNewer("3.4.1", "3.4"))
            check(!isNewer("3.4", "3.4.0") && !isNewer("3.4-beta", "3.3"))
            val symbols =
                listOf(0, 0, 1, 2, 3, 45, 51, 61, 71, 95).mapIndexed { i, code ->
                    val bitmap =
                        android.graphics.Bitmap.createBitmap(
                            100,
                            100,
                            android.graphics.Bitmap.Config.ARGB_8888,
                        )
                    android.graphics.Canvas(bitmap).weatherSymbol(code, i != 1 && i != 3)
                    bitmap
                }
            symbols.forEachIndexed { index, bitmap ->
                check(symbols.take(index).none { it.sameAs(bitmap) })
            }
            report.putString("symbols", "10 distinct day/night and weather symbols")
            val live = githubRelease()
            val localVersion =
                c.packageManager.getPackageInfo(c.packageName, 0).versionName.orEmpty()
            val apkFile = kotlinx.coroutines.runBlocking { c.downloadRelease(live) }
            try {
                val verified = c.verifyPackage(apkFile, live)
                check(c.isUpgrade(verified) == isNewer(live.version, localVersion))
                check(c.installIntent(apkFile).data?.scheme == "content")
                check(
                    runCatching { c.verifyPackage(apkFile, live.copy(version = "0.0")) }.isFailure
                )
                report.putString(
                    "updater",
                    "Verified release ${live.version}, installed $localVersion, upgrade: ${c.isUpgrade(verified)}",
                )
            } finally {
                apkFile.delete()
            }
            val all = c.logos()
            val installed =
                c.packageManager.queryIntentActivities(
                    Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),
                    0,
                )
            check(installed.isNotEmpty())
            check(
                installed.all { r ->
                    all.any {
                        it.component ==
                            ComponentName(r.activityInfo.packageName, r.activityInfo.name)
                                .flattenToString()
                    }
                }
            )
            check(decode("""{"b":1}""").border == 0)
            for (id in c.manager().getAppWidgetIds(c.provider(0))) {
                c.refresh(id, 0)
            }
            if (c.allowed()) {
                val today = java.time.LocalDate.now()
                val agenda = c.style(-3).copy(events = true)
                val entries = c.entries(today, today.plusDays(1), agenda)
                check(
                    entries.all {
                        it.date == today && it.title.isNotBlank() && it.time.isNotBlank()
                    }
                )
                val image = c.render(2, agenda, 720, 286, 2f)
                check(!image.sameAs(c.render(2, agenda.copy(events = false), 720, 286, 2f)))
                report.putString("calendar", "Read OK, today has events: ${entries.isNotEmpty()}")
            }
            val en = Style(lang = 2)
            val de = Style(lang = 1)
            check(en.weatherTitle("Zell am Harmersbach · Nebel") == "Zell am Harmersbach · Fog")
            check(de.weatherTitle("Zell am Harmersbach · Nebel") == "Zell am Harmersbach · Nebel")
            check(Style(lang = 0).locale == java.util.Locale.getDefault())
            val before = Language.global
            try {
                for (global in listOf(1, 2, 0)) {
                    Language.global = global
                    check(Style().locale == Language.locale(global))
                    check(en.locale.language == "en" && de.locale.language == "de")
                }
                for (k in providers.keys) for (code in -1..2) {
                    val style = Style(lang = code)
                    check(decode(style.encode()).lang == code)
                    check(c.render(k, style, 410, 200, 1f).width == 410)
                }
            } finally {
                Language.global = before
            }
            report.putString("languages", "68 widget renders, inherited/system/de/en, fog OK")
            val battery = c.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val charging =
                battery?.getIntExtra("status", -1) ==
                    android.os.BatteryManager.BATTERY_STATUS_CHARGING
            check(c.live(11, en).charging == charging)
            fun batteryImage(on: Boolean) =
                android.graphics.Bitmap.createBitmap(
                        100,
                        100,
                        android.graphics.Bitmap.Config.ARGB_8888,
                    )
                    .apply { android.graphics.Canvas(this).batterySymbol(.5f, on) }
            check(!batteryImage(true).sameAs(batteryImage(false)))
            report.putString("charging", "Live charging=$charging, distinct symbol states")
            val apps = c.dockApps()
            check(apps.isNotEmpty() && apps.all { it.id != 0 })
            val tap = AmazonDockTap()
            fun meta(action: Int, repeat: Int = 0) =
                android.view.KeyEvent(
                    100L,
                    150L,
                    action,
                    117,
                    repeat,
                    android.view.KeyEvent.META_META_ON,
                    66,
                    125,
                )
            check(tap.accept(meta(0), false) == AmazonDockTap.Result.PASS)
            check(tap.accept(meta(0), true) == AmazonDockTap.Result.CONSUME)
            check(tap.accept(meta(1), true) == AmazonDockTap.Result.TOGGLE)
            check(tap.accept(meta(1), true) == AmazonDockTap.Result.PASS)
            tap.accept(meta(0), true)
            tap.accept(android.view.KeyEvent(0, android.view.KeyEvent.KEYCODE_D), false)
            check(tap.accept(meta(1), true) == AmazonDockTap.Result.CONSUME)
            tap.accept(meta(0), true)
            tap.accept(meta(0, 1), true)
            check(tap.accept(meta(1), true) == AmazonDockTap.Result.CONSUME)
            report.putString("amazon", "Synthetic left Meta tap, other device, chord and repeat OK")
            val home = c.homeActivity()
            check(home != null)
            for (m in 0..2) for (trigger in 0..2) {
                val data = mapOf("mode" to m, "trigger" to trigger)
                val onlyHome = DockConfig(c, data + ("homeOnly" to true))
                check(
                    onlyHome.restingWindow(true) == "bar" &&
                        onlyHome.restingWindow(false) == "hidden"
                )
                val original = DockConfig(c, data)
                check(
                    original.restingWindow(false) ==
                        when {
                            m == 0 -> "bar"
                            trigger != 2 -> "handle"
                            else -> "hidden"
                        }
                )
            }
            report.putString(
                "home",
                "All 9 combinations OK, launcher " + home.flattenToShortString(),
            )
            val model = DockConfig(c, mapOf("keys" to true))
            check(
                model.matches(
                    android.view.KeyEvent(
                        1L,
                        1L,
                        0,
                        android.view.KeyEvent.KEYCODE_D,
                        0,
                        android.view.KeyEvent.META_ALT_ON or android.view.KeyEvent.META_CTRL_ON,
                    )
                )
            )
            check(!model.matches(android.view.KeyEvent(0, android.view.KeyEvent.KEYCODE_SPACE)))
            var dockFailure: Throwable? = null
            runOnMainSync {
                try {
                    for (edge in 0..3) for (long in listOf(520, 1150)) {
                        val d =
                            DockConfig(
                                c,
                                mapOf(
                                    "pins" to apps.take(16).joinToString("|") { it.component },
                                    "edge" to edge,
                                    "names" to true,
                                    "size" to 56,
                                    "pad" to 6,
                                    "stroke" to 2,
                                    "gap" to 10,
                                    "gray" to 25,
                                    "opacity" to 70,
                                    "radius" to 20,
                                ),
                            )
                        val v = c.dockBar(d, apps, emptyList(), long) {}
                        val w = if (d.vertical) c.dp(d.thickness) else long
                        val h = if (d.vertical) long else c.dp(d.thickness)
                        fun exact(x: Int) =
                            View.MeasureSpec.makeMeasureSpec(x, View.MeasureSpec.EXACTLY)
                        v.measure(exact(w), exact(h))
                        v.layout(0, 0, w, h)
                        val icon =
                            (((v as FrameLayout).getChildAt(0) as LinearLayout).getChildAt(2)
                                    as LinearLayout)
                                .getChildAt(0)
                        check(icon.width == c.dp(56) && icon.height == c.dp(56))
                        check(icon.left >= 0 && icon.right <= (icon.parent as View).width)
                        val target =
                            android.graphics.Bitmap.createBitmap(
                                w,
                                h,
                                android.graphics.Bitmap.Config.ARGB_8888,
                            )
                        v.draw(android.graphics.Canvas(target))
                        check(target.getPixel(w / 2, h / 2) != 0)
                    }
                    val root = c.drawerView(model, apps, 800, "Aether", {}, {})
                    val grid = root.getChildAt(1) as GridView
                    check(grid.count in 1 until apps.size)
                    ((root.getChildAt(0) as LinearLayout).getChildAt(0) as EditText).setText("")
                    check(grid.count == apps.size)
                } catch (t: Throwable) {
                    dockFailure = t
                }
            }
            dockFailure?.let { throw it }
            report.putString(
                "dock",
                "8 dock layouts, mapped apps, drawer filter, shortcut matching OK",
            )
            val configs =
                listOf(
                    Style(),
                    Style(alpha = 0, border = 0, lang = 2, font = 125, sunday = true, offset = 1)
                        .set("frame", 1),
                    Style().set("frame", 0).set("padding", 8),
                    Style().set("frame", 2).set("face", 3),
                    Style(
                        radius = 0,
                        border = 5,
                        font = 75,
                        numeric = true,
                        events = true,
                        offset = -1,
                    ),
                )
            check(titles.keys == providers.keys && order.toSet() == titles.keys && order.size == 17)
            check(
                c.manager()
                    .installedProviders
                    .filter { it.provider.packageName == c.packageName }
                    .map { it.provider }
                    .toSet() == providers.keys.map { c.provider(it) }.toSet()
            )
            for (k in titles.keys) {
                check(c.manager().installedProviders.any { it.provider == c.provider(k) })
                for ((n, s) in configs.withIndex()) {
                    check(s == decode(s.encode()))
                    val w = listOf(320, 148, 180, 445, 665)[n]
                    val h =
                        when (n) {
                            2 -> 255
                            3 -> 104
                            else -> (w / ratios.getValue(k)).toInt()
                        }
                    if (n == 0) {
                        val image = c.render(k, s, w, h, 1f)
                        check((image.getPixel(w / 2, 0) and 0xffffff) == 0)
                    }
                    val views = c.makeView(100000 + k, k, s, w, h)
                    var problem: Throwable? = null
                    runOnMainSync {
                        try {
                            val root = views.apply(c, FrameLayout(c))
                            val d = c.resources.displayMetrics.density
                            fun exact(size: Int) =
                                View.MeasureSpec.makeMeasureSpec(
                                    (size * d).toInt(),
                                    View.MeasureSpec.EXACTLY,
                                )
                            root.measure(exact(w), exact(h))
                            root.layout(0, 0, root.measuredWidth, root.measuredHeight)
                            check(root.findViewById<ImageView>(R.id.surface).drawable != null)
                            check(root.findViewById<View>(R.id.edit).isClickable)
                            if (k == 0 || k == 3)
                                for (i in listOf(R.id.next, R.id.back)) {
                                    val button = root.findViewById<View>(i)
                                    check(
                                        button.isClickable && button.width > 0 && button.height > 0
                                    )
                                }
                        } catch (t: Throwable) {
                            problem = t
                        }
                    }
                    problem?.let { throw it }
                }
            }
            val db = c.memos()
            val testGroup = java.util.UUID.randomUUID().toString()
            for (kind in listOf(5, 6)) {
                val memo = Memo(kind = kind, groupName = testGroup, body = testGroup)
                val saved = memo.copy(uid = db.put(memo))
                try {
                    check(db.top(kind, testGroup).single() == saved)
                    db.put(saved.copy(completed = true, body = testGroup.reversed()))
                    check(db.top(kind, testGroup).single().completed)
                } finally {
                    db.delete(saved)
                }
                check(db.top(kind, testGroup).isEmpty())
            }
            val timer = Style().transition("toggle")
            check(timer.left() in 1490000L..1500000L)
            check(timer.transition("toggle").deadline() == 0L)
            check(timer.transition("next").duration() == 300000L)
            check(timer.transition("reset").left() == 1500000L)
            check(c.action("https://open-meteo.com/") != null)
            val clock = c.makeView(100500, 4, Style(), 300, 150)
            val seconds = c.makeView(100501, 7, timer, 300, 150)
            runOnMainSync {
                check(
                    clock.apply(c, FrameLayout(c)).findViewById<TextClock>(R.id.clock).visibility ==
                        View.VISIBLE
                )
                check(
                    seconds
                        .apply(c, FrameLayout(c))
                        .findViewById<Chronometer>(R.id.timer)
                        .isCountDown
                )
            }
            report.putString("local", "Room CRUD + timer + TextClock OK")
            for ((kind, source) in listOf(9 to "Berlin", 16 to "JetBrains/kotlin")) {
                val result = c.download(kind, Style().set("source", source))
                if (kind == 9 && result.condition != null) {
                    val weatherStyle = Style(lang = 2, font = 125).set("source", source)
                    for ((w, h) in listOf(240 to 125, 320 to 190, 610 to 210)) {
                        check(c.render(9, weatherStyle, w, h, 1f).height == h)
                    }
                }
                report.putString("source$kind", result.main)
            }
            val example = c.logos().first { it.name == "Aether" }
            for (kind in listOf(15, 17)) {
                val view =
                    c.makeView(
                        100600 + kind,
                        kind,
                        Style().set("slot0", example.component),
                        310,
                        150,
                    )
                var valid = false
                runOnMainSync {
                    val root = view.apply(c, FrameLayout(c))
                    valid =
                        root.findViewById<View>(R.id.hit0).isClickable &&
                            root.findViewById<View>(R.id.area0).visibility == View.VISIBLE
                }
                check(valid)
            }
            val due = java.time.LocalDateTime.now().plusHours(2)
            val until =
                Style()
                    .set(
                        "date",
                        due.format(java.time.format.DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm")),
                    )
            check(until.secondsToTarget() in 7000L..7300L)
            val testId = -100001
            check(!c.hasStyle(testId))
            try {
                c.save(testId, until)
                check(c.style(testId) == until)
            } finally {
                c.removeStyle(testId)
            }
            report.putString("config", "shortcuts, countdown, DataStore OK")
            val session = MediaSession(c, "Aether check")
            try {
                val received = LinkedBlockingQueue<String>()
                session.setCallback(
                    object : MediaSession.Callback() {
                        override fun onPlay() {
                            received.offer("play")
                        }

                        override fun onPause() {
                            received.offer("pause")
                        }

                        override fun onSkipToPrevious() {
                            received.offer("prev")
                        }

                        override fun onSkipToNext() {
                            received.offer("next")
                        }
                    },
                    android.os.Handler(android.os.Looper.getMainLooper()),
                )
                for (action in listOf("play", "pause", "prev", "next")) {
                    session.setPlaybackState(
                        PlaybackState.Builder()
                            .setState(
                                if (action == "pause") PlaybackState.STATE_PLAYING
                                else PlaybackState.STATE_PAUSED,
                                0,
                                1f,
                            )
                            .build()
                    )
                    sendTransport(
                        session.controller,
                        if (action == "play" || action == "pause") "toggle" else action,
                    )
                    check(received.poll(3, TimeUnit.SECONDS) == action) {
                        "Missing media callback: $action"
                    }
                }
                report.putString("media", "MediaSession play, pause, skip next/previous OK")
            } finally {
                session.release()
            }
            val activity =
                startActivitySync(
                    Intent(c, Main::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
                    as Main
            for ((w, h) in listOf(360 to 760, 740 to 360)) {
                runOnMainSync {
                    activity.setContent {
                        Box(
                            Modifier.fillMaxSize().background(Color.DarkGray),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(Modifier.size(w.dp, h.dp)) { Theme { Browser(0, {}) } }
                        }
                    }
                }
                waitForIdleSync()
                sendStatus(2, Bundle().apply { putString("viewport", "$w") })
                Thread.sleep(2400)
            }
            runOnMainSync { activity.finish() }
            report.putString(
                "result",
                "${installed.size} launchers, ${all.size} icons, 85 RemoteViews layouts OK",
            )
            finish(Activity.RESULT_OK, report)
        } catch (t: Throwable) {
            report.putString("error", t.stackTraceToString())
            finish(Activity.RESULT_CANCELED, report)
        }
    }
}
