package de.local.blackiconpack

import android.app.PendingIntent
import android.content.*
import android.graphics.*
import android.media.session.PlaybackState
import android.os.SystemClock
import android.text.TextPaint
import android.text.TextUtils
import android.util.TypedValue
import android.widget.RemoteViews
import kotlin.math.*

fun Style.background() = Color.argb(alpha * 255 / 100, num("bg"), num("bg"), num("bg"))

fun Style.strokeColor() = num("stroke", 116).let { Color.rgb(it, it, it) }

fun Style.indent(w: Float, h: Float, d: Float) =
    min(.20f * min(w, h), h * .096f + num("padding") * d)

fun Style.secondsToTarget(): Long =
    target()?.let {
        java.time.Duration.between(
                java.time.ZonedDateTime.now(),
                it.atZone(java.time.ZoneId.systemDefault()),
            )
            .seconds
    } ?: -1L

fun Style.ticking(k: Int) =
    k == 7 && deadline() > 0 ||
        k == 8 &&
            secondsToTarget() in 1..86399 &&
            target()?.toLocalDate() == java.time.LocalDate.now()

fun Context.utility(k: Int, s: Style, width: Int, height: Int, d: Float, widget: Boolean): Bitmap {
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val w = width.toFloat()
    val h = height.toFloat()
    val unit = min(h, w / 1.94f)
    val inset = s.indent(w, h, d)
    val p = TextPaint(Paint.ANTI_ALIAS_FLAG)
    val line = s.border * d
    val bounds = RectF(line / 2, line / 2, w - line / 2, h - line / 2)
    val round = s.radius * d
    p.color = s.background()
    canvas.drawRoundRect(bounds, round, round, p)
    if (line > 0) {
        p.style = Paint.Style.STROKE
        p.strokeWidth = line
        p.color = s.strokeColor()
        canvas.drawRoundRect(bounds, round, round, p)
        p.style = Paint.Style.FILL
    }
    val sub = 0xffbebebe.toInt()
    fun text(
        str: String,
        y: Float,
        size: Float,
        x: Float = inset,
        limit: Float = w - 2 * inset,
        center: Boolean = false,
        color: Int = Color.WHITE,
    ) {
        p.color = color
        p.typeface = Typeface.create(s.face, Typeface.NORMAL)
        p.textAlign = if (center) Paint.Align.CENTER else Paint.Align.LEFT
        p.textSize = unit * size * s.font / 100
        if (k == 9) p.textSize *= min(1f, limit * .99f / p.measureText(str).coerceAtLeast(1f))
        else if (size > .15f && str.length < 22)
            p.textSize *= min(1f, limit / p.measureText(str).coerceAtLeast(1f)).coerceAtLeast(.58f)
        val value = TextUtils.ellipsize(str, p, max(1f, limit), TextUtils.TruncateAt.END)
        canvas.drawText(value.toString(), x, h * y - (p.ascent() + p.descent()) / 2, p)
    }
    val info = live(k, s)
    if (s.yes("header")) {
        if (k == 9) {
            val available = w - 2 * inset
            fun fit(label: String, y: Float, size: Float) {
                p.typeface = Typeface.create(s.face, Typeface.NORMAL)
                p.textSize = unit * size * s.font / 100
                text(
                    label,
                    y,
                    size * min(1f, available * .99f / p.measureText(label).coerceAtLeast(1f)),
                    color = sub,
                )
            }
            p.typeface = Typeface.create(s.face, Typeface.NORMAL)
            p.textSize = unit * .114f * s.font / 100
            if (p.measureText(info.top) > available * 1.07f && " · " in info.top) {
                fit(info.top.substringBeforeLast(" · "), .088f, .094f)
                fit(info.top.substringAfterLast(" · "), .213f, .089f)
            } else fit(info.top, .156f, .114f)
        } else text(info.top, .16f, .093f, color = sub)
    }
    if (k == 15 || k == 17) {
        val icons = logos().associateBy { it.component }
        val step = (w - inset * 2) / 3
        val apps = s.slots()
        if (apps.all { it.isBlank() }) text(s.tr("Verknüpfungen wählen"), .52f, .125f)
        apps.forEachIndexed { i, v ->
            if (v.isBlank()) return@forEachIndexed
            val x = inset + step * (i % 3)
            val y = if (i < 3) .43f else .77f
            val logo = icons[v]
            val sz = unit * .24f
            if (logo != null)
                getDrawable(logo.id)?.apply {
                    setBounds(
                        x.toInt(),
                        (y * h - sz / 2).toInt(),
                        (x + sz).toInt(),
                        (y * h + sz / 2).toInt(),
                    )
                    draw(canvas)
                }
            val margin = if (logo == null) 0f else sz
            val label =
                logo?.name
                    ?: actions.entries.find { it.value == v }?.key?.let { s.tr(it) }
                    ?: android.net.Uri.parse(v).host
                    ?: v
            text(
                s.opt("label$i").ifBlank { label },
                y,
                .085f,
                x + margin,
                step - margin - .03f * unit,
            )
        }
        return bitmap
    }
    val symbol =
        s.yes("symbol") &&
            ((k == 9 && info.condition != null) || (k == 11 && info.progress != null))
    val side = if (symbol) unit * (if (k == 9) .49f else .39f) else 0f
    if (symbol) {
        canvas.save()
        canvas.translate(w - inset - side, h * .47f - side / 2)
        canvas.scale(side / 100, side / 100)
        if (k == 9) canvas.weatherSymbol(requireNotNull(info.condition), info.daylight)
        else canvas.batterySymbol(requireNotNull(info.progress), info.charging)
        canvas.restore()
    }
    var start = inset
    if (k == 10 && s.yes("art")) {
        val art = controllers().firstOrNull()?.metadata?.description?.iconBitmap
        if (art != null && !art.isRecycled) {
            val sz = unit * .31f
            canvas.drawBitmap(
                art,
                null,
                RectF(inset, .48f * h - sz / 2, inset + sz, .48f * h + sz / 2),
                p,
            )
            start += sz + unit * .06f
        }
    }
    if (!widget || (k != 4 && !s.ticking(k)))
        text(
            info.main,
            .47f,
            if (k == 9 && info.condition != null) .27f
            else if (k in listOf(5, 6, 10, 14)) .135f else .245f,
            start,
            w - inset - start - side,
        )
    if (k == 10 && controllers().isEmpty()) {
        text(s.tr("Medien-App starten oder Zugriff prüfen"), .79f, .075f, color = sub)
    } else if (k == 7 || k == 10) {
        if (k == 10) text(info.bottom, .79f, .088f, limit = .43f * w - inset, color = sub)
        val playing =
            k == 10 &&
                controllers().firstOrNull()?.playbackState?.state == PlaybackState.STATE_PLAYING
        val labels =
            if (k == 7) listOf(info.bottom, s.tr("Weiter"), "Reset")
            else listOf("◀◀", if (playing) "Ⅱ" else "▶", "▶▶")
        labels.forEachIndexed { i, t ->
            text(
                t,
                .79f,
                .10f,
                w * if (k == 7) (i + .5f) / 3 else (.5f + i * .183f),
                w * if (k == 7) .28f else .15f,
                true,
            )
        }
    } else if (s.yes("detail")) {
        if (info.progress != null) {
            val r = .018f * unit
            for ((pct, col) in listOf(1f to 0xff333333.toInt(), info.progress to Color.WHITE)) {
                p.color = col
                canvas.drawRoundRect(
                    inset,
                    h * .79f - r,
                    inset + (w - inset * 2) * pct,
                    h * .79f + r,
                    r,
                    r,
                    p,
                )
            }
        } else
            text(
                info.bottom,
                .79f,
                if (k == 6) .12f else .09f,
                color = if (k == 6) Color.WHITE else sub,
            )
    }
    return bitmap
}

private val areas = listOf(R.id.area0, R.id.area1, R.id.area2, R.id.area3, R.id.area4, R.id.area5)
private val hits = listOf(R.id.hit0, R.id.hit1, R.id.hit2, R.id.hit3, R.id.hit4, R.id.hit5)

fun Context.attach(v: RemoteViews, k: Int, id: Int, s: Style, w: Int, h: Int) {
    val density = resources.displayMetrics.density
    val inset = s.indent(w.toFloat(), h.toFloat(), 1f)
    fun hit(i: Int, l: Float, t: Float, r: Float, b: Float, intent: PendingIntent, name: String) {
        v.setViewVisibility(areas[i], 0)
        v.setViewPadding(
            areas[i],
            (l * w * density).toInt(),
            (t * h * density).toInt(),
            ((1 - r) * w * density).roundToInt(),
            ((1 - b) * h * density).roundToInt(),
        )
        v.setContentDescription(hits[i], name)
        v.setOnClickPendingIntent(hits[i], intent)
    }
    if (k == 4 || s.ticking(k)) {
        val target = if (k == 4) R.id.clock else R.id.timer
        v.setViewVisibility(target, 0)
        v.setViewPadding(target, (inset * density).toInt(), 0, 0, (.06f * h * density).toInt())
        v.setTextViewTextSize(
            target,
            TypedValue.COMPLEX_UNIT_DIP,
            min(w / 1.94f, h.toFloat()) * (if (k == 8) .185f else .245f) * s.font / 100,
        )
        if (k == 4) {
            v.setCharSequence(target, "setFormat12Hour", "HH:mm")
            v.setCharSequence(target, "setFormat24Hour", "HH:mm")
        } else {
            val left = if (k == 7) s.left() else s.secondsToTarget() * 1000
            v.setChronometerCountDown(target, true)
            v.setChronometer(target, SystemClock.elapsedRealtime() + left, null, true)
        }
    }
    when (k) {
        7,
        10 -> {
            if (k == 10 && controllers().isEmpty()) return
            val controls =
                if (k == 7) listOf("toggle", "next", "reset") else listOf("prev", "toggle", "next")
            val step = if (k == 7) 1f / 3 else .183f
            val x = if (k == 7) 0f else .41f
            controls.forEachIndexed { i, cmd ->
                hit(
                    i,
                    x + i * step,
                    .64f,
                    x + (i + 1) * step,
                    1f,
                    controlIntent(k, id, cmd),
                    if (s.locale.language == "de")
                        mapOf(
                                "toggle" to "Start oder Pause",
                                "next" to "Weiter",
                                "prev" to "Zurück",
                                "reset" to "Zurücksetzen",
                            )
                            .getValue(cmd)
                    else s.tr(cmd),
                )
            }
        }
        6 ->
            memos().top(k, s.opt("group")).take(if (s.yes("detail")) 2 else 1).forEachIndexed { i, m
                ->
                hit(
                    i,
                    0f,
                    .31f + i * .32f,
                    1f,
                    .63f + i * .32f,
                    controlIntent(k, id, m.uid.toString()),
                    s.tr("Aufgabe umschalten"),
                )
            }
        15,
        17 ->
            s.slots().forEachIndexed { i, value ->
                val a = action(value) ?: return@forEachIndexed
                val intent =
                    PendingIntent.getActivity(
                        this,
                        id * 10 + i,
                        a,
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                    )
                val step = (1 - 2 * inset / w) / 3
                val x = inset / w + (i % 3) * step
                val y = if (i < 3) .26f else .60f
                hit(
                    i,
                    x,
                    y,
                    x + step,
                    y + .34f,
                    intent,
                    s.opt("label$i").ifBlank { value.substringBefore("/") },
                )
            }
    }
}
