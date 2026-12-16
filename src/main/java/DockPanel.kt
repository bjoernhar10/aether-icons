package de.local.blackiconpack

import android.content.*
import android.net.Uri
import android.provider.Settings
import android.view.KeyEvent
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.*
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import kotlin.math.*
import kotlinx.coroutines.*

@Composable
fun DockPanel(resume: Int) {
    val c = LocalContext.current
    var revision by remember { mutableIntStateOf(0) }
    var changed by remember { mutableIntStateOf(0) }
    val d = remember(revision, resume, changed) { DockConfig(c) }
    var section by rememberSaveable { mutableIntStateOf(0) }
    var query by rememberSaveable { mutableStateOf("") }
    var waiting by rememberSaveable { mutableStateOf(false) }
    var reset by remember { mutableStateOf(false) }
    var capture by remember { mutableStateOf(false) }
    var special by remember { mutableStateOf(false) }
    var measured by remember { mutableStateOf("") }
    var previewDrawer by remember { mutableStateOf(false) }
    val t = d::t
    val overlay = Settings.canDrawOverlays(c)
    val usage = c.usageAllowed()
    val homeOnly = d.b("homeOnly") && usage
    var requestingHome by rememberSaveable { mutableStateOf(false) }
    val keys = c.keyAccess()
    val apps by
        produceState<List<Logo>>(emptyList(), resume, changed) {
            value = withContext(Dispatchers.IO) { c.dockApps() }
        }
    val recent by
        produceState<List<Logo>>(emptyList(), apps, d.b("recent"), usage, d.pins) {
            value = withContext(Dispatchers.IO) { d.recent(apps) }
        }
    DisposableEffect(c) {
        val r =
            object : BroadcastReceiver() {
                override fun onReceive(c: Context, i: Intent) {
                    changed++
                }
            }
        ContextCompat.registerReceiver(
            c,
            r,
            IntentFilter().apply {
                addAction(Intent.ACTION_PACKAGE_ADDED)
                addAction(Intent.ACTION_PACKAGE_REMOVED)
                addDataScheme("package")
            },
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> revision++ }
        d.prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose {
            c.unregisterReceiver(r)
            d.prefs.unregisterOnSharedPreferenceChangeListener(listener)
        }
    }
    fun save(k: String, v: Any) {
        d.save(k, v)
        revision++
    }
    fun settings(action: String, pkg: Boolean = false) {
        runCatching {
                c.startActivity(
                    Intent(action).apply { if (pkg) data = Uri.parse("package:" + c.packageName) }
                )
            }
            .onFailure { c.note(t("Einstellung nicht verfügbar")) }
    }
    LaunchedEffect(resume) {
        if (requestingHome) {
            requestingHome = false
            save("homeOnly", usage)
        }
        if (waiting) {
            waiting = false
            save("enabled", overlay)
        }
        if (d.b("keys") && !keys) save("keys", false)
        if (d.b("amazonMeta") && !keys) save("amazonMeta", false)
        if (!overlay && d.b("enabled")) save("enabled", false)
    }
    LaunchedEffect(revision, resume, changed) {
        if (d.enabled()) {
            delay(120)
            c.commandDock("refresh")
        } else c.stopService(Intent(c, DockService::class.java))
    }
    val names =
        listOf(t("Favoriten"), t("Aussehen"), t("Verhalten"), t("Gesten & Tasten"), t("Erweitert"))
    val edges = listOf("Unten", "Oben", "Links", "Rechts").map(t)
    fun align(v: Boolean) = listOf(edges[if (v) 1 else 2], t("Mitte"), edges[if (v) 0 else 3])
    @Composable
    fun flag(key: String, de: String, default: Boolean = false) {
        Setting(t(de), d.b(key, default)) { save(key, it) }
    }
    @Composable
    fun range(key: String, de: String, default: Int, limits: IntRange, suffix: String = " dp") {
        Range(t(de), d.n(key, default), limits, suffix) { save(key, it) }
    }
    @Composable
    fun choose(key: String, de: String, options: List<String>, default: Int = 0) {
        Choices(t(de), options, d.n(key, default)) { save(key, it) }
    }
    val map = remember(apps) { apps.associateBy { it.component } }
    val pins = d.pins.filter { it in map }
    val list = rememberLazyListState()
    LaunchedEffect(section) { list.scrollToItem(0) }
    LazyColumn(
        state = list,
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(vertical = 14.dp),
    ) {
        item {
            Setting("Aether Dock", d.enabled()) {
                if (it && !overlay) {
                    waiting = true
                    settings(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, true)
                } else save("enabled", it)
            }
            Text(
                if (overlay) t("Über anderen Apps erlaubt")
                else
                    t(
                        "Beim Einschalten benötigt das Dock die Freigabe „Über anderen Apps einblenden“."
                    ),
                color = gray,
            )
            val v = d.vertical && !previewDrawer
            BoxWithConstraints(
                Modifier.fillMaxWidth()
                    .height(
                        if (v || previewDrawer) 340.dp
                        else maxOf(172, d.thickness + d.n("margin", 12) * 2).dp
                    )
                    .background(Color(0xff191919), rounded)
            ) {
                val pos =
                    when (d.n("edge")) {
                        0 ->
                            listOf(
                                Alignment.BottomStart,
                                Alignment.BottomCenter,
                                Alignment.BottomEnd,
                            )
                        1 -> listOf(Alignment.TopStart, Alignment.TopCenter, Alignment.TopEnd)
                        2 ->
                            listOf(Alignment.TopStart, Alignment.CenterStart, Alignment.BottomStart)
                        else -> listOf(Alignment.TopEnd, Alignment.CenterEnd, Alignment.BottomEnd)
                    }[d.n("align", 1)]
                val margin = d.n("margin", 12).dp
                val length =
                    ((if (v) maxHeight else maxWidth) - margin * 2) * d.n("length", 86) / 100
                val available =
                    with(androidx.compose.ui.platform.LocalDensity.current) { length.roundToPx() }
                key(revision, apps, previewDrawer, recent) {
                    AndroidView(
                        factory = { ctx ->
                            if (previewDrawer)
                                ctx.drawerView(d, apps, available, "", { ctx.openDockApp(it) }) {
                                    previewDrawer = false
                                }
                            else
                                ctx.dockBar(d, apps, recent, available) {
                                    if (it.component == "drawer") previewDrawer = true
                                    else ctx.openDockApp(it)
                                }
                        },
                        modifier =
                            Modifier.align(pos)
                                .padding(margin)
                                .then(
                                    if (previewDrawer) Modifier.fillMaxSize()
                                    else if (v) Modifier.size(d.thickness.dp, length)
                                    else Modifier.size(length, d.thickness.dp)
                                ),
                    )
                }
            }
            if (d.enabled())
                OutlinedButton({ c.commandDock("toggle") }) { Text(t("Dock umschalten")) }
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 10.dp)) {
                names.forEachIndexed { i, name ->
                    Pill(name, i == section) {
                        section = i
                        query = ""
                    }
                }
            }
            DividerLine()
        }
        if (section == 0) {
            item { Text(t("Lange drücken und ziehen, um Favoriten zu sortieren."), color = gray) }
            itemsIndexed(pins, key = { _, v -> "pin$v" }) { index, id ->
                val app = map.getValue(id)
                var shift by remember { mutableFloatStateOf(0f) }
                fun move(target: Int) {
                    if (target in pins.indices && target != index)
                        save(
                            "pins",
                            pins.toMutableList().apply {
                                removeAt(index)
                                add(target, id)
                            },
                        )
                }
                Row(
                    Modifier.fillMaxWidth().height(50.dp).offset(y = shift.dp).pointerInput(pins) {
                        detectDragGesturesAfterLongPress(
                            onDragEnd = {
                                move((index + shift / 60).roundToInt().coerceIn(pins.indices))
                                shift = 0f
                            },
                            onDragCancel = { shift = 0f },
                        ) { event, delta ->
                            event.consume()
                            shift += delta.y / density
                        }
                    },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("☰   " + app.name, Modifier.weight(1f), maxLines = 1)
                    TextButton({ move(index - 1) }, enabled = index > 0) { Text("↑") }
                    TextButton({ move(index + 1) }, enabled = index < pins.lastIndex) { Text("↓") }
                    TextButton({ save("pins", pins - id) }) { Text("−") }
                }
            }
        }
        if (section == 1)
            item {
                choose("edge", "Position", edges)
                choose("align", "Ausrichtung", align(d.vertical), 1)
                range("size", "Icon-Größe", 48, 28..80)
                range("gap", "Icon-Abstand", 8, 0..24)
                range("pad", "Innenabstand", 8, 0..24)
                range("length", "Länge", 86, 35..100, " %")
                range("margin", "Randabstand", 12, 0..40)
                range("gray", "Grauwert", 0, 0..75, "")
                range("opacity", "Deckkraft", 96, 0..100, " %")
                range("radius", "Eckenradius", 18, 0..42)
                range("stroke", "Rahmen", 1, 0..4)
                range("speed", "Animation", 160, 0..400, " ms")
                flag("names", "App-Namen")
                flag("divider", "Trennlinien", true)
                flag("scroll", "Scrollen bei Überlauf", true)
                if (pins.isEmpty())
                    Text(t("Ohne Favoriten bleibt der Drawer verfügbar."), color = gray)
                else flag("drawer", "App-Drawer", true)
                range("columns", "Drawer-Spalten", 6, 2..10, "")
                flag("labels", "Namen im Drawer", true)
            }
        if (section == 2)
            item {
                Setting(t("Nur auf dem Homescreen dauerhaft anzeigen"), homeOnly) {
                    if (it && !usage) {
                        requestingHome = true
                        settings(Settings.ACTION_USAGE_ACCESS_SETTINGS)
                    } else save("homeOnly", it)
                }
                Text(
                    t(
                        "Benötigt Nutzungszugriff zur lokalen Erkennung des Homescreens. In Apps bleibt das Dock verborgen, bis du es per Taste oder Shortcut öffnest."
                    ),
                    color = gray,
                )
                if (!homeOnly)
                    choose(
                        "mode",
                        "Modus",
                        listOf(t("Immer sichtbar"), t("Automatisch"), t("Manuell")),
                        1,
                    )
                if (!homeOnly && d.n("mode", 1) == 1)
                    range("delay", "Ausblenden nach", 5, 2..60, " s")
                if (!homeOnly && d.n("mode", 1) != 0) {
                    flag("launch", "Nach App-Start ausblenden", true)
                    flag("outside", "Bei Tippen außerhalb ausblenden", true)
                }
                flag("ime", "Bei Bildschirmtastatur ausblenden")
                flag("full", "Bei Vollbild ausblenden")
                Text(
                    t("Abhängig von den sichtbaren Systemleisten, die Android meldet."),
                    color = gray,
                )
                flag("boot", "Nach Neustart starten")
                Setting(t("Zuletzt verwendet"), d.b("recent") && usage) {
                    save("recent", it)
                    if (it && !usage) settings(Settings.ACTION_USAGE_ACCESS_SETTINGS)
                }
                Text(
                    t("Für letzte Apps und Ausnahmen wird lokaler Nutzungszugriff benötigt."),
                    color = gray,
                )
                if (!usage)
                    OutlinedButton({ settings(Settings.ACTION_USAGE_ACCESS_SETTINGS) }) {
                        Text(t("Nutzungszugriff für App-Ausnahmen"))
                    }
            }
        if (section == 3)
            item {
                if (!homeOnly && d.n("mode", 1) != 0) {
                    choose(
                        "trigger",
                        "Aktivierung",
                        listOf(t("Wischen"), t("Tippen"), t("Nur Shortcut")),
                    )
                    if (d.n("trigger") != 2) {
                        choose("gestureEdge", "Aktivierungsrand", edges, d.n("edge"))
                        choose(
                            "gestureAlign",
                            "Position",
                            align(d.n("gestureEdge", d.n("edge")) >= 2),
                            1,
                        )
                        range("handle", "Länge", 84, 40..240)
                        range("inset", "Randabstand", 4, 0..48)
                        if (d.n("trigger") == 0) range("threshold", "Wischdistanz", 24, 8..80)
                    }
                }
                Text(
                    t(
                        "Aether lange drücken → Aether Dock. Mit Pfeilen oder Tab navigieren, Enter öffnet, Escape schließt. Tippen startet die Suche."
                    )
                )
                Text(
                    t(
                        "Für globale Kürzel ist der optionale Bedienungshilfedienst erforderlich. Keine Tasten werden gespeichert außer dem gewählten Kürzel. Systemtasten können reserviert sein."
                    ),
                    color = gray,
                )
                if (android.os.Build.DEVICE == "spinel" || android.os.Build.MODEL == "ATSPWI") {
                    Setting(t("Amazon-Dock-Taste · Meta links"), d.b("amazonMeta") && keys) {
                        save("amazonMeta", it)
                        if (it && !keys) settings(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                    }
                    Text(
                        t(
                            "Nur für die Alexa Tablet Pro Keyboard. Kurz drücken und loslassen. USB-Datenkabel vorher trennen. Android kann die Taste reservieren. Andere Meta-Kürzel können beeinträchtigt werden."
                        ),
                        color = gray,
                    )
                }
                Setting(t("Globales Tastenkürzel"), d.b("keys") && keys) {
                    save("keys", it)
                    if (it && !keys) settings(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                }
                val mods = d.n("mods", KeyEvent.META_ALT_ON or KeyEvent.META_CTRL_ON)
                val combo =
                    listOf(
                            KeyEvent.META_CTRL_ON to "Ctrl",
                            KeyEvent.META_ALT_ON to "Alt",
                            KeyEvent.META_SHIFT_ON to "Shift",
                            KeyEvent.META_META_ON to "Meta",
                        )
                        .filter { mods and it.first != 0 }
                        .joinToString(" + ") { it.second }
                OutlinedButton({
                    special = false
                    capture = true
                }) {
                    Text(
                        t("Kürzel ändern") +
                            " · " +
                            combo +
                            " + " +
                            KeyEvent.keyCodeToString(d.n("key", KeyEvent.KEYCODE_D))
                                .removePrefix("KEYCODE_")
                    )
                }
                OutlinedButton({
                    special = true
                    capture = true
                }) {
                    Text(t("Dock-Taste erkennen"))
                }
                if (measured.isNotEmpty()) Text(measured)
                if (d.n("scan") > 0) {
                    Text(KeyEvent.keyCodeToString(d.n("special")) + " · Scan " + d.n("scan"))
                    TextButton({
                        save("special", 0)
                        save("scan", 0)
                    }) {
                        Text(t("Zuordnung entfernen"))
                    }
                }
            }
        if (section == 4)
            item {
                choose("language", "Dock-Sprache", listOf("System", "Deutsch", "English"))
                Text(t("Berechtigungen"))
                listOf(
                        t("Overlay") to overlay,
                        t("Nutzungszugriff") to usage,
                        t("Tastendienst") to keys,
                    )
                    .forEach { (label, on) ->
                        Text(label + " · " + if (on) t("erlaubt") else t("aus"), color = gray)
                    }
                if (overlay)
                    TextButton({ settings(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, true) }) {
                        Text(t("Overlay verwalten"))
                    }
                if (usage)
                    TextButton({ settings(Settings.ACTION_USAGE_ACCESS_SETTINGS) }) {
                        Text(t("Nutzungszugriff verwalten"))
                    }
                if (keys)
                    TextButton({ settings(Settings.ACTION_ACCESSIBILITY_SETTINGS) }) {
                        Text(t("Bedienungshilfen verwalten"))
                    }
                OutlinedButton({ reset = true }) { Text(t("Dock zurücksetzen")) }
            }
        if (section == 0 || section == 2 && usage) {
            val field = if (section == 0) "pins" else "exclude"
            val selection = d.list(field)
            item {
                Field(
                    if (section == 0) t("Apps hinzufügen") else t("Dock in Apps ausblenden"),
                    query,
                ) {
                    query = it
                }
            }
            items(
                apps.filter { it.name.contains(query, true) || it.component.contains(query, true) },
                key = { it.component },
            ) { app ->
                val selected = app.component in selection
                Row(
                    Modifier.fillMaxWidth()
                        .clickable {
                            save(
                                field,
                                if (selected) selection - app.component
                                else selection + app.component,
                            )
                        }
                        .padding(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (app.id != 0) Image(painterResource(app.id), null, Modifier.size(42.dp))
                    else Text(app.name.take(1), Modifier.width(42.dp))
                    Text(app.name, Modifier.weight(1f).padding(start = 12.dp))
                    Checkbox(selected, null)
                }
            }
        }
    }
    if (reset)
        AlertDialog(
            onDismissRequest = { reset = false },
            title = { Text(t("Dock und Favoriten zurücksetzen?")) },
            confirmButton = {
                TextButton({
                    d.prefs.edit().clear().apply()
                    revision++
                    reset = false
                }) {
                    Text(t("Zurücksetzen"))
                }
            },
            dismissButton = { TextButton({ reset = false }) { Text(t("Abbrechen")) } },
        )
    if (capture)
        DisposableEffect(c) {
            val dialog =
                android.app.AlertDialog.Builder(c)
                    .setMessage(
                        if (special)
                            t(
                                "Jetzt die physische Dock-Taste drücken. Nur weitergeleitete Sondertasten können zugeordnet werden."
                            )
                        else t("Ctrl, Alt oder Meta und eine Taste drücken")
                    )
                    .setNegativeButton(android.R.string.cancel, null)
                    .create()
            dialog.setOnDismissListener { capture = false }
            dialog.setOnKeyListener { _, code, e ->
                if (
                    special &&
                        e.action == 0 &&
                        code != KeyEvent.KEYCODE_BACK &&
                        code != KeyEvent.KEYCODE_ESCAPE &&
                        !KeyEvent.isModifierKey(code)
                ) {
                    val ok =
                        e.device?.isVirtual == false &&
                            !e.isPrintingKey &&
                            e.scanCode > 0 &&
                            !e.isSystem &&
                            e.hasNoModifiers() &&
                            code !in
                                listOf(
                                    KeyEvent.KEYCODE_ENTER,
                                    KeyEvent.KEYCODE_TAB,
                                    KeyEvent.KEYCODE_DEL,
                                    KeyEvent.KEYCODE_SPACE,
                                    KeyEvent.KEYCODE_DPAD_CENTER,
                                    KeyEvent.KEYCODE_DPAD_UP,
                                    KeyEvent.KEYCODE_DPAD_DOWN,
                                    KeyEvent.KEYCODE_DPAD_LEFT,
                                    KeyEvent.KEYCODE_DPAD_RIGHT,
                                )
                    measured = if (ok) t("Taste erkannt") else t("Taste nicht zuweisbar")
                    if (ok) {
                        save("special", code)
                        save("scan", e.scanCode)
                    }
                    dialog.dismiss()
                    true
                } else if (
                    !special &&
                        e.action == 0 &&
                        !KeyEvent.isModifierKey(code) &&
                        !e.isSystem &&
                        (e.isCtrlPressed || e.isAltPressed || e.isMetaPressed)
                ) {
                    save("key", code)
                    save(
                        "mods",
                        e.modifiers and
                            (KeyEvent.META_ALT_ON or
                                KeyEvent.META_CTRL_ON or
                                KeyEvent.META_META_ON or
                                KeyEvent.META_SHIFT_ON),
                    )
                    dialog.dismiss()
                    true
                } else false
            }
            dialog.show()
            onDispose { dialog.dismiss() }
        }
}
