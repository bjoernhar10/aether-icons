package de.local.blackiconpack

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import androidx.activity.*
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.*
import kotlin.math.*
import kotlinx.coroutines.*

class Configure : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val id = intent.getIntExtra(ID, -1)
        val result = Intent().putExtra(ID, id)
        setResult(Activity.RESULT_CANCELED, result)
        val k =
            kind(id)
                ?: run {
                    finish()
                    return
                }
        setContent {
            Theme {
                Editor(
                    k,
                    id,
                    {
                        setResult(Activity.RESULT_OK, result)
                        finish()
                    },
                    { finish() },
                )
            }
        }
    }
}

@Composable
fun Preview(
    k: Int,
    s: Style,
    refresh: Int,
    modifier: Modifier = Modifier,
    change: ((Style) -> Unit)? = null,
) {
    val c = LocalContext.current
    BoxWithConstraints(modifier.aspectRatio(ratios.getValue(k))) {
        val w = constraints.maxWidth.coerceIn(1, 1400)
        val h = (w / ratios.getValue(k)).roundToInt().coerceAtLeast(1)
        val density = w / maxWidth.value.coerceAtLeast(1f)
        val image by
            produceState<ImageBitmap?>(null, k, s, w, refresh) {
                delay(60)
                value =
                    withContext(Dispatchers.IO) { c.render(k, s, w, h, density).asImageBitmap() }
            }
        image?.let { Image(it, s.title(k), Modifier.fillMaxSize()) }
        if (change != null && (k == 0 || k == 3)) {
            val prev = if (k == 0) .437f else .86f
            val next = if (k == 0) .925f else .936f
            for (i in listOf(-1, 1)) {
                val x = if (i < 0) prev else next
                val size = minOf(maxWidth * (next - prev), 48.dp)
                Box(
                    Modifier.offset(
                            maxWidth * x - size / 2,
                            maxHeight * (if (k == 0) .13f else .20f) - size / 2,
                        )
                        .size(size)
                        .clickable { change(s.copy(offset = s.offset + i)) }
                )
            }
        }
    }
}

@Composable
fun Setting(label: String, check: Boolean, action: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { action(!check) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f))
        Switch(check, action)
    }
}

@Composable
fun Range(label: String, v: Int, limits: IntRange, suffix: String, action: (Int) -> Unit) {
    Text("$label   $v$suffix")
    Slider(
        v.toFloat(),
        { action(it.roundToInt()) },
        valueRange = limits.first.toFloat()..limits.last.toFloat(),
        steps = if (limits.last <= 5) limits.last - limits.first - 1 else 0,
    )
}

@Composable
fun Choices(label: String, options: List<String>, index: Int, action: (Int) -> Unit) {
    Text(label, color = gray)
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 6.dp)) {
        options.forEachIndexed { i, t -> Pill(t, index == i) { action(i) } }
    }
}

@Composable
fun Editor(k: Int, id: Int, done: () -> Unit, cancel: () -> Unit) {
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    var raw by
        rememberSaveable(id) {
            mutableStateOf(c.style(if (id > 0 && !c.hasStyle(id)) -k - 1 else id).encode())
        }
    val s = remember(raw) { decode(raw) }
    var revision by remember { mutableIntStateOf(0) }
    val size = s.num("frame", 2)
    LaunchedEffect(k, s.deadline()) {
        while (true) {
            delay(
                when (k) {
                    11 -> 3000L
                    7 -> 1000L
                    10 -> 4000L
                    else -> 30000L
                }
            )
            if (k == 7 && decode(raw).deadline() > 0 && decode(raw).left() == 0L)
                raw = decode(raw).transition("expire").encode()
            revision++
        }
    }
    fun update(style: Style) {
        raw = style.encode()
    }
    var granted by remember { mutableStateOf(c.allowed()) }
    val request =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
            granted = ok
            update(s.copy(events = ok))
            if (!ok) c.note(s.tr("Ohne Freigabe bleiben Termine ausgeblendet."))
        }
    val list by
        produceState<List<Pair<Long, String>>>(emptyList(), granted) {
            if (granted) value = withContext(Dispatchers.IO) { c.calendars() }
        }
    val support = c.manager().isRequestPinAppWidgetSupported
    fun commit(add: Boolean) {
        if (add && k == 8 && s.target() == null) {
            c.note(s.tr("Bitte ein Datum wählen."))
            return
        }
        if (add && k in remote && s.opt("source").isBlank()) {
            c.note(s.tr("Bitte eine Quelle eintragen."))
            return
        }
        if (
            k in listOf(15, 17) &&
                s.slots().any {
                    it.isNotBlank() &&
                        (c.action(it) == null ||
                            it.contains("://") && android.net.Uri.parse(it).host.isNullOrBlank())
                }
        ) {
            c.note(s.tr("Ungültige Verknüpfung"))
            return
        }
        if (!add) c.save(id, s)
        if (id > 0)
            scope.launch {
                withContext(Dispatchers.IO) {
                    c.schedule(id, k)
                    c.refresh(id, k)
                }
                done()
            }
        else if (add) {
            if (!runCatching { c.pin(k, s) }.getOrDefault(false))
                c.note(s.tr("Bitte über den Widget-Dialog des Launchers hinzufügen."))
        } else {
            c.note(s.tr("Einstellungen gespeichert"))
            done()
        }
    }
    BackHandler { cancel() }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(cancel) { Text(s.tr("Zurück")) }
            Text(s.title(k), modifier = Modifier.weight(1f), fontWeight = medium, maxLines = 1)
            TextButton({ commit(false) }) { Text(s.tr("Speichern")) }
        }
        DividerLine()
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
            val wide = maxWidth >= 760.dp || (maxHeight < 430.dp && maxWidth > 510.dp)
            val limit = maxHeight * (if (maxHeight < 430.dp) .44f else if (wide) .68f else .32f)
            val preview: @Composable () -> Unit = {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier =
                        Modifier.fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(vertical = 6.dp),
                ) {
                    Box(Modifier.background(Color(0xff242424), rounded).padding(10.dp)) {
                        Preview(
                            k,
                            s,
                            revision * 2 + if (granted) 1 else 0,
                            Modifier.widthIn(max = limit * ratios.getValue(k))
                                .fillMaxWidth(s.frameScale()),
                            ::update,
                        )
                    }
                    if (k < 4 && s.offset != 0)
                        TextButton({ update(s.copy(offset = 0)) }) { Text(s.tr("Heute")) }
                    if (id < 0) {
                        if (support)
                            Button({ commit(true) }) { Text(s.tr("Zum Homescreen hinzufügen")) }
                        else
                            Text(
                                s.tr("Nach dem Speichern im Widget-Menü des Launchers hinzufügen."),
                                color = gray,
                            )
                    }
                }
            }
            val controls: @Composable () -> Unit = {
                Column(
                    Modifier.fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Choices(
                        s.tr("Widget-Fläche · Raster im Launcher anpassen"),
                        listOf(s.tr("Klein"), s.tr("Mittel"), s.tr("Groß")),
                        size,
                    ) {
                        update(s.set("frame", it))
                    }
                    if (k >= 4) Specific(k, s, ::update) { revision++ }
                    DividerLine()
                    Title(s.tr("Darstellung"), 18)
                    Choices(
                        s.tr("Hintergrund"),
                        listOf(s.tr("Schwarz"), s.tr("Graphit"), s.tr("Grau")),
                        listOf(0, 20, 45).indexOf(s.num("bg")),
                    ) {
                        update(s.set("bg", listOf(0, 20, 45)[it]))
                    }
                    Choices(
                        s.tr("Schrift"),
                        listOf(s.tr("Standard"), "Medium", "Serif", "Mono"),
                        s.num("face"),
                    ) {
                        update(s.set("face", it))
                    }
                    Range(s.tr("Innenabstand"), s.num("padding"), 0..18, " dp") {
                        update(s.set("padding", it))
                    }
                    Range(s.tr("Transparenz"), 100 - s.alpha, 0..100, " %") {
                        update(s.copy(alpha = 100 - it))
                    }
                    Range(s.tr("Eckenradius"), s.radius, 0..48, " dp") {
                        update(s.copy(radius = it))
                    }
                    Range(s.tr("Schriftgröße"), s.font, 75..125, " %") { update(s.copy(font = it)) }
                    Setting(s.tr("Rahmen"), s.border > 0) {
                        update(s.copy(border = if (it) 1 else 0))
                    }
                    if (s.border > 0)
                        Range(s.tr("Rahmenstärke"), s.border, 1..5, " dp") {
                            update(s.copy(border = it))
                        }
                    DividerLine()
                    if (s.border > 0)
                        Choices(
                            s.tr("Rahmenfarbe"),
                            listOf(s.tr("Dunkel"), s.tr("Grau"), s.tr("Weiß")),
                            listOf(55, 116, 255).indexOf(s.num("stroke", 116)),
                        ) {
                            update(s.set("stroke", listOf(55, 116, 255)[it]))
                        }
                    Choices(
                        s.tr("Sprache"),
                        listOf(s.tr("Standard"), "System", "Deutsch", "English"),
                        s.lang + 1,
                    ) {
                        update(s.copy(lang = it - 1))
                    }
                    if (k < 4) {
                        if (k == 0 || k == 3)
                            Choices(
                                s.tr("Wochenbeginn"),
                                listOf(s.tr("Montag"), s.tr("Sonntag")),
                                if (s.sunday) 1 else 0,
                            ) {
                                update(s.copy(sunday = it == 1))
                            }
                        Choices(
                            s.tr("Datumsformat"),
                            listOf(s.tr("Monatsname"), s.tr("Numerisch")),
                            if (s.numeric) 1 else 0,
                        ) {
                            update(s.copy(numeric = it == 1))
                        }
                        DividerLine()
                        Setting(s.tr("Termine anzeigen"), s.events && granted) {
                            if (it && !c.allowed()) request.launch(READ)
                            else update(s.copy(events = it))
                        }
                        if (granted && s.events) {
                            Text(s.tr("Kalender"), color = gray)
                            (listOf(-1L to s.tr("Alle sichtbaren Kalender")) + list).forEach {
                                (n, name) ->
                                Row(
                                    Modifier.fillMaxWidth().clickable {
                                        update(s.copy(calendar = n))
                                    },
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    RadioButton(s.calendar == n, { update(s.copy(calendar = n)) })
                                    Text(name)
                                }
                            }
                        } else
                            Text(
                                s.tr("Termine werden nur mit deiner Kalenderfreigabe gelesen."),
                                color = gray,
                                fontSize = 14.sp,
                            )
                    }
                    TextButton({ update(Style(events = k == 2 && granted)) }) {
                        Text(s.tr("Auf Standard zurücksetzen"))
                    }
                }
            }
            if (wide)
                Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                    Box(Modifier.weight(1f)) { preview() }
                    Box(Modifier.weight(1f)) { controls() }
                }
            else
                Column {
                    preview()
                    Box(Modifier.weight(1f)) { controls() }
                }
        }
    }
}
