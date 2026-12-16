package de.local.blackiconpack

import android.content.*
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.*
import android.widget.*
import androidx.core.widget.doAfterTextChanged
import kotlin.math.*

fun Context.dp(v: Int) = (v * resources.displayMetrics.density).roundToInt()

fun DockConfig.frame() =
    GradientDrawable().apply {
        val g = n("gray")
        setColor(Color.argb(n("opacity", 96) * 255 / 100, g, g, g))
        cornerRadius = c.dp(n("radius", 18)).toFloat()
        setStroke(c.dp(n("stroke", 1)), 0xff666666.toInt())
    }

fun Context.dockCell(d: DockConfig, app: Logo, size: Int, names: Boolean, click: () -> Unit): View {
    val cell = LinearLayout(this)
    cell.orientation = LinearLayout.VERTICAL
    cell.gravity = Gravity.CENTER
    cell.contentDescription = app.name
    cell.isFocusable = true
    cell.setOnClickListener { click() }
    cell.setOnFocusChangeListener { v, f ->
        v.background =
            if (f)
                GradientDrawable().apply {
                    setStroke(dp(1), Color.WHITE)
                    cornerRadius = dp(10).toFloat()
                }
            else null
    }
    val icon =
        if (app.id != 0) ImageView(this).apply { setImageResource(app.id) }
        else
            TextView(this).apply {
                setTextColor(Color.WHITE)
                text = if (app.component == "drawer") "⠿" else app.name.take(1).uppercase()
                gravity = Gravity.CENTER
                textSize = size * .48f
                background =
                    GradientDrawable().apply {
                        setColor(Color.BLACK)
                        cornerRadius = dp(size / 7).toFloat()
                    }
            }
    val pad = dp(d.n("gap", 8)) / 2
    cell.setPadding(pad, pad, pad, pad)
    cell.addView(icon, dp(size), dp(size))
    if (names)
        cell.addView(
            TextView(this).apply {
                text = app.name
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER
                textSize = 11f
                isSingleLine = true
                ellipsize = TextUtils.TruncateAt.END
            },
            dp(size + 12),
            -2,
        )
    return cell
}

fun Context.dockBar(
    d: DockConfig,
    apps: List<Logo>,
    recent: List<Logo>,
    maxLength: Int,
    click: (Logo) -> Unit,
): View {
    val vertical = d.vertical
    val size = d.n("size", 48)
    val pad = dp(d.n("pad", 8))
    val row =
        LinearLayout(this).apply {
            orientation = if (vertical) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
    val drawer = Logo("drawer", d.t("Alle Apps"), 0)
    val map = apps.associateBy { it.component }
    val pins = d.pins.mapNotNull { map[it] }
    val groups =
        listOf(
                if (d.b("drawer", true) || pins.isEmpty()) listOf(drawer) else emptyList(),
                pins,
                recent,
            )
            .filter { it.isNotEmpty() }
    val capacity =
        ((maxLength - 2 * pad - 2) /
                dp(size + d.n("gap", 8) + (if (d.b("names")) if (vertical) 20 else 12 else 0)))
            .coerceAtLeast(1)
    var count = 0
    groups.forEachIndexed { i, group ->
        if (i > 0 && d.b("divider", true) && (d.b("scroll", true) || count < capacity))
            row.addView(
                View(this).apply { setBackgroundColor(Color.DKGRAY) },
                if (vertical) dp(size / 2) else 1,
                if (vertical) 1 else dp(size / 2),
            )
        group.forEach { app ->
            if (d.b("scroll", true) || count++ < capacity)
                row.addView(dockCell(d, app, size, d.b("names")) { click(app) }, -2, -2)
        }
    }
    val scroll: FrameLayout =
        if (vertical) ScrollView(this).apply { isFillViewport = true }
        else HorizontalScrollView(this).apply { isFillViewport = true }
    scroll.isHorizontalScrollBarEnabled = false
    scroll.isVerticalScrollBarEnabled = false
    scroll.setPadding(pad, pad, pad, pad)
    scroll.addView(row, if (vertical) -1 else -2, if (vertical) -2 else -1)
    scroll.background = d.frame()
    return scroll
}

fun Context.drawerView(
    d: DockConfig,
    apps: List<Logo>,
    width: Int,
    initial: String,
    click: (Logo) -> Unit,
    close: () -> Unit,
): LinearLayout {
    val root =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = d.frame()
        }
    val line = LinearLayout(this)
    val field =
        EditText(this).apply {
            hint = d.t("Apps suchen")
            setSingleLine()
            setTextColor(Color.WHITE)
            setHintTextColor(Color.LTGRAY)
            background = null
            setText(initial)
            setSelection(initial.length)
        }
    line.addView(field, LinearLayout.LayoutParams(0, dp(48), 1f))
    line.addView(
        TextView(this).apply {
            text = "×"
            contentDescription = d.t("Schließen")
            gravity = Gravity.CENTER
            textSize = 26f
            setTextColor(Color.WHITE)
            isFocusable = true
            setOnClickListener { close() }
        },
        dp(48),
        dp(48),
    )
    root.addView(line)
    val grid =
        GridView(this).apply {
            numColumns = min(d.n("columns", 6), max(1, (width - dp(24)) / dp(72)))
            gravity = Gravity.CENTER
            setSelector(android.R.color.darker_gray)
        }
    var shown = apps
    val adapter =
        object : BaseAdapter() {
            override fun getCount() = shown.size

            override fun getItem(i: Int) = shown[i]

            override fun getItemId(i: Int) = i.toLong()

            override fun getView(i: Int, v: View?, parent: ViewGroup): View {
                val app = shown[i]
                return dockCell(
                        d,
                        app,
                        min(
                                46,
                                ((width - dp(24)) /
                                        grid.numColumns.coerceAtLeast(1) /
                                        resources.displayMetrics.density)
                                    .toInt() - d.n("gap", 8) - 12,
                            )
                            .coerceAtLeast(24),
                        d.b("labels", true),
                    ) {
                        click(app)
                    }
                    .apply {
                        isFocusable = false
                        isClickable = false
                    }
            }
        }
    grid.adapter = adapter
    grid.setOnItemClickListener { _, _, i, _ -> shown.getOrNull(i)?.let(click) }
    root.addView(grid, LinearLayout.LayoutParams(-1, 0, 1f))
    val empty =
        TextView(this).apply {
            text = d.t("Keine Treffer")
            setTextColor(Color.WHITE)
        }
    root.addView(empty)
    grid.emptyView = empty
    fun filter(text: String) {
        shown =
            apps.filter {
                it.name.contains(text, true) ||
                    it.component.substringBefore('/').contains(text, true)
            }
        adapter.notifyDataSetChanged()
        grid.setSelection(0)
    }
    filter(initial)
    field.doAfterTextChanged { filter(it.toString()) }
    field.setOnEditorActionListener { _, _, _ ->
        shown.firstOrNull()?.let(click)
        true
    }
    field.setOnKeyListener { _, k, e ->
        if (k == KeyEvent.KEYCODE_DPAD_DOWN && e.action == 0) grid.requestFocus() else false
    }
    return root
}
