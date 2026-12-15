package de.local.blackiconpack

import android.content.*
import android.graphics.*
import android.provider.CalendarContract.*
import android.text.TextPaint
import android.text.TextUtils
import java.time.*
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlin.math.*
import org.json.JSONObject

const val READ = "android.permission.READ_CALENDAR"

fun Context.allowed() = checkSelfPermission(READ) == 0

val titles =
    mapOf(
        0 to "Monatskalender",
        1 to "Kompaktes Datum",
        2 to "Tagesagenda",
        3 to "Wochenkalender",
        4 to "Digitaluhr",
        5 to "Quick Notes",
        6 to "To-do",
        7 to "Pomodoro",
        8 to "Countdown",
        9 to "Wetter",
        10 to "Musikplayer",
        11 to "Akku",
        12 to "System Monitor",
        14 to "Network Monitor",
        15 to "Quick Actions",
        16 to "GitHub",
        17 to "App Launcher",
    )
val ratios = titles.keys.associateWith { listOf(2.08f, 1f, 2.52f, 4.1f).getOrNull(it) ?: 2.06f }

data class Style(
    val alpha: Int = 90,
    val radius: Int = 20,
    val font: Int = 100,
    val border: Int = 0,
    val sunday: Boolean = false,
    val numeric: Boolean = false,
    val lang: Int = 1,
    val calendar: Long = -1,
    val events: Boolean = false,
    val offset: Int = 0,
    val options: Map<String, String> = emptyMap(),
) {
    fun opt(key: String, default: String = "") = options[key] ?: default

    fun num(key: String, default: Int = 0) = opt(key).toIntOrNull() ?: default

    fun yes(key: String, default: Boolean = true) = opt(key, default.toString()) == "true"

    fun set(key: String, value: Any) = copy(options = options + (key to value.toString()))

    val face
        get() = listOf("sans-serif", "sans-serif-medium", "serif", "monospace")[num("face")]

    fun encode() =
        JSONObject()
            .put("options", JSONObject(options))
            .put("a", alpha)
            .put("r", radius)
            .put("f", font)
            .put("border", border)
            .put("s", sunday)
            .put("n", numeric)
            .put("l", lang)
            .put("c", calendar)
            .put("e", events)
            .put("o", offset)
            .toString()

    val locale
        get() =
            when (lang) {
                1 -> Locale.GERMAN
                2 -> Locale.ENGLISH
                else -> Locale.getDefault()
            }
}

fun decode(text: String?): Style {
    val j = JSONObject(text ?: "{}")
    return Style(
        j.optInt("a", 90),
        j.optInt("r", 20),
        j.optInt("f", 100),
        j.optInt("border", 0),
        j.optBoolean("s"),
        j.optBoolean("n"),
        j.optInt("l", 1),
        j.optLong("c", -1),
        j.optBoolean("e"),
        j.optInt("o", 0),
        j.optJSONObject("options")?.let { obj ->
            obj.keys().asSequence().associateWith { obj.getString(it) }
        } ?: emptyMap(),
    )
}

fun Context.calendars() =
    buildList<Pair<Long, String>> {
        if (allowed())
            try {
                contentResolver
                    .query(
                        Calendars.CONTENT_URI,
                        arrayOf("_id", "calendar_displayName"),
                        null,
                        null,
                        "calendar_displayName",
                    )
                    ?.use {
                        while (it.moveToNext()) add(
                            it.getLong(0) to (it.getString(1) ?: "Kalender")
                        )
                    }
            } catch (_: SecurityException) {}
    }

data class Entry(val date: LocalDate, val title: String, val time: String)

fun Context.entries(start: LocalDate, end: LocalDate, s: Style): List<Entry> {
    val zone = ZoneId.systemDefault()
    val uri = Instances.CONTENT_URI.buildUpon()
    ContentUris.appendId(uri, start.minusDays(1).atStartOfDay(zone).toInstant().toEpochMilli())
    ContentUris.appendId(uri, end.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli())
    val filter = if (s.calendar < 0) "visible=1" else "calendar_id=?"
    val args = if (s.calendar < 0) null else arrayOf(s.calendar.toString())
    val german = s.locale.language == "de"
    return buildList {
        contentResolver
            .query(
                uri.build(),
                arrayOf("begin", "end", "title", "allDay"),
                filter,
                args,
                "allDay DESC, begin ASC",
            )
            ?.use { c ->
                while (c.moveToNext()) {
                    val all = c.getInt(3) == 1
                    val z = if (all) ZoneOffset.UTC else zone
                    val a = Instant.ofEpochMilli(c.getLong(0)).atZone(z)
                    val b = Instant.ofEpochMilli(c.getLong(1)).atZone(z)
                    var d = maxOf(start, a.toLocalDate())
                    while (d < end && (d.atStartOfDay(z) < b || d == a.toLocalDate())) {
                        val fmt = DateTimeFormatter.ofPattern("HH:mm")
                        val time =
                            if (all) {
                                if (german) "Ganztägig" else "All day"
                            } else
                                (if (d > a.toLocalDate()) "00:00" else a.format(fmt)) +
                                    " – " +
                                    (if (d < b.toLocalDate()) "24:00" else b.format(fmt))
                        add(
                            Entry(
                                d,
                                c.getString(2)?.takeIf { it.isNotBlank() }
                                    ?: if (german) "Ohne Titel" else "Untitled",
                                time,
                            )
                        )
                        d = d.plusDays(1)
                    }
                }
            } ?: error("Calendar unavailable")
    }
}

fun Context.render(
    k: Int,
    s: Style,
    width: Int,
    height: Int,
    density: Float,
    widget: Boolean = false,
): Bitmap {
    if (k >= 4) return utility(k, s, width, height, density, widget)
    val today = LocalDate.now()
    val locale = s.locale
    val de = locale.language == "de"
    fun LocalDate.str(pattern: String) = format(DateTimeFormatter.ofPattern(pattern, locale))
    fun LocalDate.monthText() = str(if (s.numeric) "MM/yyyy" else "MMMM yyyy")
    fun LocalDate.shortDay() = str("EEE").take(2)
    fun LocalDate.week() =
        with(TemporalAdjusters.previousOrSame(if (s.sunday) DayOfWeek.SUNDAY else DayOfWeek.MONDAY))
    val month = today.withDayOfMonth(1).plusMonths(if (k == 0) s.offset.toLong() else 0)
    val first =
        when (k) {
            0 -> month.week()
            3 -> today.week().plusWeeks(s.offset.toLong())
            else -> today
        }
    val end =
        first.plusDays(
            when (k) {
                0 -> 42L
                3 -> 7L
                else -> 1L
            }
        )
    val enabled = s.events && allowed()
    val query = runCatching { if (enabled) entries(first, end, s) else emptyList() }
    val items = query.getOrDefault(emptyList())
    val marks = items.map { it.date }.toSet()
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val w = width.toFloat()
    val h = height.toFloat()
    val u = min(w / ratios.getValue(k), h)
    val p = TextPaint(Paint.ANTI_ALIAS_FLAG)
    fun box(x: Float, y: Float, r: Float, b: Float, round: Float, color: Int, stroke: Float = 0f) {
        p.style = if (stroke > 0) Paint.Style.STROKE else Paint.Style.FILL
        p.strokeWidth = stroke
        p.color = color
        canvas.drawRoundRect(x, y, r, b, round, round, p)
    }
    val white = Color.WHITE

    val sw = s.border * density
    val radius = min(s.radius * density, min(w, h) / 2)
    box(sw / 2, sw / 2, w - sw / 2, h - sw / 2, radius, s.background())
    if (sw > 0) box(sw / 2, sw / 2, w - sw / 2, h - sw / 2, radius, s.strokeColor(), sw)
    val inset = s.num("padding") * density
    canvas.scale(1 - min(.4f, 2 * inset / w), 1 - min(.4f, 2 * inset / h), w / 2, h / 2)
    fun text(
        str: String,
        x: Float,
        y: Float,
        size: Float,
        maxW: Float,
        bold: Boolean = false,
        left: Boolean = false,
        clip: Boolean = false,
    ) {
        p.style = Paint.Style.FILL
        p.color = white
        p.typeface = Typeface.create(s.face, if (bold) Typeface.BOLD else Typeface.NORMAL)
        p.textSize = size * s.font / 100
        if (!clip) p.textSize *= min(1f, maxW / p.measureText(str).coerceAtLeast(1f))
        p.textAlign = if (left) Paint.Align.LEFT else Paint.Align.CENTER
        canvas.drawText(
            if (clip) TextUtils.ellipsize(str, p, maxW, TextUtils.TruncateAt.END).toString()
            else str,
            x,
            y - (p.descent() + p.ascent()) / 2,
            p,
        )
    }
    fun rule(x: Float, y: Float, x2: Float, y2: Float) {
        p.strokeWidth = max(1f, density * .7f)
        p.color = 0x99585858.toInt()
        canvas.drawLine(x, y, x2, y2, p)
    }
    fun mark(d: LocalDate, x: Float, y: Float) {
        if (d in marks) {
            p.color = white
            p.style = Paint.Style.FILL
            canvas.drawCircle(x, y, u * .012f, p)
        }
    }
    fun arrows(x: Float, right: Float, y: Float) {
        for ((a, dir) in listOf(x to -1, right to 1)) {
            val l = .035f * u
            p.color = white
            p.strokeWidth = .009f * u
            for (sign in listOf(-1, 1)) canvas.drawLine(
                a - dir * l / 2,
                y + sign * l,
                a + dir * l / 2,
                y,
                p,
            )
        }
    }
    when (k) {
        0 -> {
            text(today.str("EEEE"), .19f * w, .24f * h, .091f * u, .32f * w)
            text(today.str("d"), .19f * w, .51f * h, .39f * u, .31f * w, true)
            text(today.monthText(), .19f * w, .78f * h, .081f * u, .33f * w)
            rule(.371f * w, .10f * h, .371f * w, .90f * h)
            arrows(.437f * w, .925f * w, .13f * h)
            text(month.monthText(), .681f * w, .13f * h, .075f * u, .405f * w, true)
            val rows = (month.lengthOfMonth() + month.toEpochDay() - first.toEpochDay() + 6) / 7
            val dy = .64f * h / rows
            for (i in 0..6) {
                val x = w * (.437f + i * .081f)
                text(first.plusDays(i.toLong()).shortDay(), x, .26f * h, .059f * u, .073f * w)
                for (j in 0 until rows.toInt()) {
                    val d = first.plusDays(i + 7L * j)
                    if (d.month != month.month) continue
                    val y = h * .317f + dy * (j + .5f)
                    val r = min(dy * .46f, .036f * w)
                    if (d == today)
                        box(x - r * 1.14f, y - r, x + r * 1.14f, y + r, r * .65f, white, u * .006f)
                    text(d.str("d"), x, y, min(.066f * u, dy * .54f), .065f * w)
                    mark(d, x, y + dy * .35f)
                }
            }
        }
        1 -> {
            text(today.shortDay(), w / 2, h * .19f, u * .17f, w * .76f)
            text(today.str("d"), w / 2, h * .50f, u * .46f, w * .83f, true)
            text(
                today.str(if (s.numeric) "MM" else "MMM").trimEnd('.'),
                w / 2,
                h * .81f,
                u * .16f,
                w * .76f,
            )
            mark(today, w / 2, h * .94f)
        }
        2 -> {
            val size = min(.132f * u, 24 * density)
            val head = min(.34f * h, 70 * density)
            val x = .085f * w
            val r = size * .5f
            box(x - r, head * .53f - r, x + r, head * .53f + r, r * .2f, white, r * .14f)
            rule(x - r, head * .53f - r * .4f, x + r, head * .53f - r * .4f)
            for (a in listOf(-1, 1)) rule(
                x + a * r * .5f,
                head * .53f - r * 1.35f,
                x + a * r * .5f,
                head * .53f - r * .7f,
            )
            text(
                if (s.numeric) today.str("dd.MM.yyyy") else if (de) "Heute" else "Today",
                x + r * 2,
                head * .53f,
                size,
                w * .7f,
                true,
                true,
            )
            rule(.05f * w, head, .95f * w, head)
            if (items.isEmpty()) {
                val msg =
                    when {
                        !s.events -> if (de) "Termine ausgeblendet" else "Events hidden"
                        !enabled -> if (de) "Kalenderzugriff erlauben" else "Allow calendar access"
                        query.isFailure ->
                            if (de) "Kalender nicht verfügbar" else "Calendar unavailable"
                        else -> if (de) "Keine Termine heute" else "No events today"
                    }
                text(msg, w / 2, (h + head) / 2, size * .9f, w * .86f)
            } else {
                val rows = max(1, ((h - head) * .91f / (size * 1.65f * s.font / 100)).toInt())
                val count = min(items.size, rows)
                val step = min((h - head) * .9f / count, size * 2.15f)
                items.take(count).forEachIndexed { i, e ->
                    val y = head + step * (i + .54f)
                    p.style = Paint.Style.FILL
                    p.color = white
                    canvas.drawCircle(w * .075f, y, size * .22f, p)
                    val more =
                        if (i == count - 1 && items.size > count) "+${items.size-count}  " else ""
                    text(
                        more + e.title,
                        w * .112f,
                        y,
                        size * .91f,
                        w * .50f,
                        left = true,
                        clip = true,
                    )
                    text(e.time, w * .79f, y, size * .82f, w * .32f)
                }
            }
        }
        3 -> {
            val last = first.plusDays(6)
            val heading =
                if (first.month == last.month) first.monthText()
                else first.str(if (s.numeric) "MM" else "MMM") + " – " + last.monthText()
            text(heading, w * .045f, h * .20f, u * .145f, w * .68f, left = true)
            arrows(.86f * w, .936f * w, .20f * h)
            for (i in 0..6) {
                val x = w * (.083f + i * .139f)
                val d = first.plusDays(i.toLong())
                if (i > 0) rule(x - .0695f * w, h * .41f, x - .0695f * w, h * .86f)
                if (d == today)
                    box(
                        x - w * .061f,
                        h * .37f,
                        x + w * .061f,
                        h * .90f,
                        u * .105f,
                        white,
                        u * .012f,
                    )
                text(d.shortDay(), x, h * .51f, u * .13f, w * .11f)
                text(d.str("d"), x, h * .735f, u * .145f, w * .11f, d == today)
                mark(d, x, h * .85f)
            }
        }
    }
    return bitmap
}
