package de.local.blackiconpack

import android.app.PendingIntent
import android.appwidget.*
import android.content.*
import android.os.Bundle
import android.widget.RemoteViews
import java.util.concurrent.Executors
import kotlin.math.*

class Month : Provider(0)

class DateTile : Provider(1)

class Agenda : Provider(2)

class Week : Provider(3)

class Digital : Provider(4)

class Notes : Provider(5)

class Tasks : Provider(6)

class Focus : Provider(7)

class Countdown : Provider(8)

class Weather : Provider(9)

class Player : Provider(10)

class Battery : Provider(11) {
    override fun onEnabled(c: Context) = c.batteryWatch()

    override fun onDisabled(c: Context) = c.batteryWatch()
}

class Monitor : Provider(12)

class Network : Provider(14)

class Actions : Provider(15)

class Github : Provider(16)

class Apps : Provider(17)

val providers =
    mapOf(
        0 to Month::class.java,
        1 to DateTile::class.java,
        2 to Agenda::class.java,
        3 to Week::class.java,
        4 to Digital::class.java,
        5 to Notes::class.java,
        6 to Tasks::class.java,
        7 to Focus::class.java,
        8 to Countdown::class.java,
        9 to Weather::class.java,
        10 to Player::class.java,
        11 to Battery::class.java,
        12 to Monitor::class.java,
        14 to Network::class.java,
        15 to Actions::class.java,
        16 to Github::class.java,
        17 to Apps::class.java,
    )

fun Context.provider(k: Int) = ComponentName(this, providers.getValue(k))

fun Context.manager() = AppWidgetManager.getInstance(this)

fun Context.kind(id: Int) =
    providers.keys.firstOrNull { provider(it) == manager().getAppWidgetInfo(id)?.provider }

const val ID = AppWidgetManager.EXTRA_APPWIDGET_ID
private val worker = Executors.newSingleThreadExecutor()

fun BroadcastReceiver.background(block: () -> Unit) {
    val result = goAsync()
    worker.execute {
        try {
            block()
        } finally {
            result.finish()
        }
    }
}

fun Context.refresh(id: Int, k: Int) {
    val options = manager().getAppWidgetOptions(id)
    val s = style(id)
    val minW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH).takeIf { it > 0 } ?: 320
    val maxW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH).takeIf { it > 0 } ?: minW
    val minH =
        options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT).takeIf { it > 0 }
            ?: (minW / ratios.getValue(k)).toInt()
    val maxH =
        options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT).takeIf { it > 0 } ?: minH
    val portrait = makeView(id, k, s, minW, maxH)
    val view =
        if (minW == maxW && minH == maxH) portrait
        else RemoteViews(makeView(id, k, s, maxW, minH), portrait)
    manager().updateAppWidget(id, view)
}

fun Style.frameScale() = listOf(.68f, .84f, 1f)[num("frame", 2)]

fun Context.makeView(id: Int, k: Int, s: Style, outerW: Int, outerH: Int): RemoteViews {
    val dx = (outerW * (1 - s.frameScale()) / 2).roundToInt()
    val dy = (outerH * (1 - s.frameScale()) / 2).roundToInt()
    val w = (outerW - 2 * dx).coerceAtLeast(1)
    val h = (outerH - 2 * dy).coerceAtLeast(1)
    val scale =
        minOf(resources.displayMetrics.density, 1400f / w, 1000f / h, sqrt(850000f / (w * h)))
    val bitmap =
        render(
            k,
            s,
            (w * scale).roundToInt().coerceAtLeast(1),
            (h * scale).roundToInt().coerceAtLeast(1),
            scale,
            widget = true,
        )
    val view = RemoteViews(packageName, R.layout.widget)
    val padX = (dx * resources.displayMetrics.density).roundToInt()
    val padY = (dy * resources.displayMetrics.density).roundToInt()
    view.setViewPadding(R.id.tile, padX, padY, padX, padY)
    for (area in
        listOf(
            R.id.area0,
            R.id.area1,
            R.id.area2,
            R.id.area3,
            R.id.area4,
            R.id.area5,
            R.id.clock,
            R.id.timer,
            R.id.nav,
        )) view.setViewVisibility(area, 8)
    view.setImageViewBitmap(R.id.surface, bitmap)
    view.setContentDescription(R.id.surface, s.title(k) + " " + java.time.LocalDate.now())
    val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    val config =
        PendingIntent.getActivity(
            this,
            id,
            Intent(this, Configure::class.java).putExtra(ID, id),
            flags,
        )
    view.setOnClickPendingIntent(R.id.surface, config)
    view.setOnClickPendingIntent(R.id.edit, config)
    if (k >= 4) attach(view, k, id, s, w, h)
    if (k == 0 || k == 3) {
        view.setViewVisibility(R.id.nav, 0)
        val prev = if (k == 0) .437f else .86f
        val next = if (k == 0) .925f else .936f
        val y = if (k == 0) .13f else .2f
        val span = min(.066f, (next - prev) * .5f)
        for (direction in listOf(-1, 1)) {
            val target = if (direction < 0) R.id.back else R.id.next
            val x = if (direction < 0) prev else next
            val intent =
                Intent().setComponent(provider(k)).setAction("aether.$direction").putExtra(ID, id)
            view.setViewPadding(target, 0, 0, 0, 0)
            val px = resources.displayMetrics.density
            view.setViewPadding(
                if (direction < 0) R.id.prevArea else R.id.nextArea,
                ((x - span) * w * px).toInt(),
                0,
                ((1 - x - span) * w * px).toInt(),
                ((1 - y * 2) * h * px).toInt(),
            )
            view.setOnClickPendingIntent(
                target,
                PendingIntent.getBroadcast(this, id, intent, flags),
            )
        }
    }
    return view
}

open class Provider(val k: Int) : AppWidgetProvider() {
    override fun onReceive(c: Context, i: Intent) {
        val m = c.manager()
        if (i.action?.startsWith("control.") == true) {
            val id = i.getIntExtra(ID, -1)
            if (c.kind(id) == k) background { c.control(k, id, i.action!!.substringAfter(".")) }
            return
        }
        when (i.action) {
            "aether.-1",
            "aether.1" -> {
                val id = i.getIntExtra(ID, -1)
                if (c.kind(id) != k) return
                val s = c.style(id)
                c.save(
                    id,
                    s.copy(
                        offset =
                            (s.offset + i.action!!.substringAfter('.').toInt()).coerceIn(
                                -5200,
                                5200,
                            )
                    ),
                )
                background { c.refresh(id, k) }
            }
            Intent.ACTION_DATE_CHANGED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_LOCALE_CHANGED,
            Intent.ACTION_PROVIDER_CHANGED -> {
                val ids = m.getAppWidgetIds(c.provider(k))
                background {
                    ids.forEach {
                        if (i.action != Intent.ACTION_PROVIDER_CHANGED || c.style(it).events) {
                            if (k == 8) c.timerAlarm(it, c.style(it), k)
                            c.refresh(it, k)
                        }
                    }
                }
            }
            else -> super.onReceive(c, i)
        }
    }

    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) = background {
        ids.forEach {
            if (!c.hasStyle(it)) c.save(it, c.style(-k - 1))
            c.schedule(it, k)
            c.refresh(it, k)
        }
    }

    override fun onAppWidgetOptionsChanged(c: Context, m: AppWidgetManager, id: Int, b: Bundle) =
        background {
            c.refresh(id, k)
        }

    override fun onDeleted(c: Context, ids: IntArray) {
        ids.forEach {
            if (k == 7 || k == 8) c.timerAlarm(it, Style(), k)
            c.removeStyle(it)
        }
    }
}

class PinResult : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val id = i.getIntExtra(ID, -1)
        val k = c.kind(id) ?: return
        val selected = decode(i.getStringExtra("style"))
        c.save(id, selected)
        c.save(-k - 1, if (k == 7) selected.transition("reset") else selected)
        background {
            c.schedule(id, k)
            c.refresh(id, k)
        }
    }
}

fun Context.pin(k: Int, s: Style): Boolean {
    val callback = Intent(this, PinResult::class.java).putExtra("style", s.encode())
    val flags =
        PendingIntent.FLAG_UPDATE_CURRENT or
            PendingIntent.FLAG_ONE_SHOT or
            PendingIntent.FLAG_MUTABLE
    return manager()
        .requestPinAppWidget(
            provider(k),
            null,
            PendingIntent.getBroadcast(this, System.nanoTime().toInt(), callback, flags),
        )
}
