package de.local.blackiconpack

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.*
import java.time.*
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.*

@Composable
fun Field(title: String, value: String, change: (String) -> Unit) {
    OutlinedTextField(
        value,
        change,
        Modifier.fillMaxWidth(),
        label = { Text(title) },
        singleLine = true,
        shape = rounded,
    )
}

@Composable
fun NotebookEditor(s: Style, k: Int, group: String, refresh: () -> Unit) {
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    val db = remember { c.memos() }
    val rows by remember(group) { db.watch(k, group) }.collectAsState(emptyList())
    var editing by rememberSaveable(group) { mutableLongStateOf(0) }
    var draft by rememberSaveable(group) { mutableStateOf("") }
    var deleting by remember { mutableStateOf<Memo?>(null) }
    fun write(change: () -> Unit) {
        scope.launch {
            withContext(Dispatchers.IO) {
                change()
                c.refreshKind(k)
            }
            refresh()
        }
    }
    OutlinedTextField(
        draft,
        { draft = it },
        Modifier.fillMaxWidth(),
        label = { Text(if (k == 5) s.tr("Notiz") else s.tr("Aufgabe")) },
        minLines = if (k == 5) 3 else 1,
        maxLines = 8,
        shape = rounded,
    )
    Row {
        Button(
            {
                val memo =
                    Memo(
                        editing,
                        k,
                        group,
                        draft.trim(),
                        rows.find { it.uid == editing }?.completed ?: false,
                    )
                write { db.put(memo) }
                editing = 0
                draft = ""
            },
            enabled = draft.isNotBlank(),
        ) {
            Text(if (editing == 0L) s.tr("Hinzufügen") else s.tr("Änderung sichern"))
        }
        if (editing != 0L)
            TextButton({
                editing = 0
                draft = ""
            }) {
                Text(s.tr("Abbrechen"))
            }
    }
    Text(
        s.tr("Einträge werden sofort in dieser Liste gespeichert."),
        fontSize = 13.sp,
        color = gray,
    )
    rows.forEach { item ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (k == 6)
                Checkbox(
                    item.completed,
                    { value -> write { db.put(item.copy(completed = value)) } },
                )
            Text(
                item.body,
                Modifier.weight(1f)
                    .clickable {
                        draft = item.body
                        editing = item.uid
                    }
                    .padding(vertical = 10.dp),
            )
            TextButton({
                draft = item.body
                editing = item.uid
            }) {
                Text(s.tr("Ändern"))
            }
            TextButton({ deleting = item }) { Text(s.tr("Löschen")) }
        }
        DividerLine()
    }
    deleting?.let { item ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(s.tr("Eintrag löschen?")) },
            confirmButton = {
                TextButton({
                    write { db.delete(item) }
                    if (editing == item.uid) {
                        draft = ""
                        editing = 0
                    }
                    deleting = null
                }) {
                    Text(s.tr("Löschen"))
                }
            },
            dismissButton = { TextButton({ deleting = null }) { Text(s.tr("Abbrechen")) } },
        )
    }
}

@Composable
fun Shortcuts(k: Int, s: Style, update: (Style) -> Unit) {
    val c = LocalContext.current
    val all = remember { c.logos() }
    var slot by rememberSaveable { mutableIntStateOf(0) }
    val value = s.opt("slot$slot")
    val label =
        all.find { it.component == value }?.name
            ?: actions.entries.find { it.value == value }?.key?.let { s.tr(it) }
            ?: value
    var choose by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    Choices(s.tr("Position"), List(6) { (it + 1).toString() }, slot) { slot = it }
    Text(label.ifBlank { s.tr("Nicht belegt") }, color = gray)
    fun assign(v: String) {
        update(s.set("slot$slot", v).set("label$slot", ""))
    }
    Row {
        OutlinedButton({ choose = true }) { Text(s.tr("App wählen")) }
        TextButton({ assign("") }, enabled = value.isNotBlank()) { Text(s.tr("Entfernen")) }
    }
    if (choose)
        AlertDialog(
            onDismissRequest = { choose = false },
            title = { Text(s.tr("App auswählen")) },
            text = {
                Column {
                    Field(s.tr("Suchen"), query) { query = it }
                    Column(Modifier.heightIn(max = 330.dp).verticalScroll(rememberScrollState())) {
                        all.filter {
                                it.name.contains(query, true) &&
                                    c.action(it.component)
                                        ?.resolveActivityInfo(c.packageManager, 0) != null
                            }
                            .forEach {
                                Text(
                                    it.name,
                                    Modifier.fillMaxWidth()
                                        .clickable {
                                            assign(it.component)
                                            choose = false
                                            query = ""
                                        }
                                        .padding(14.dp),
                                )
                            }
                    }
                }
            },
            confirmButton = { TextButton({ choose = false }) { Text(s.tr("Schließen")) } },
        )
    if (k == 15) {
        Row(Modifier.horizontalScroll(rememberScrollState())) {
            actions.forEach { (n, v) ->
                if (c.action(v)?.resolveActivity(c.packageManager) != null)
                    TextButton({ assign(v) }) { Text(s.tr(n)) }
            }
        }
        Field(
            s.tr("Webadresse mit https://"),
            if (
                value.contains("://") ||
                    (!value.startsWith("android.settings.") && all.none { it.component == value })
            )
                value
            else "",
        ) {
            update(s.set("slot$slot", it))
        }
    }
    Field(s.tr("Beschriftung (optional)"), s.opt("label$slot")) { update(s.set("label$slot", it)) }
}

@Composable
fun Specific(k: Int, s: Style, update: (Style) -> Unit, refresh: () -> Unit) {
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    fun set(key: String, value: Any) = update(s.set(key, value))
    var loading by remember { mutableStateOf(false) }
    if (k in listOf(5, 6, 15, 17))
        Field(if (k < 7) s.tr("Listenname") else s.tr("Gruppe"), s.opt("group")) {
            set("group", it)
        }
    when (k) {
        4 -> {
            Setting(s.tr("Datum"), s.yes("dateOn")) { set("dateOn", it) }
            Setting(s.tr("Kalenderwoche"), s.yes("weekOn")) { set("weekOn", it) }
        }
        5,
        6 -> NotebookEditor(s, k, s.opt("group"), refresh)
        7 -> {
            Range(s.tr("Fokus"), s.num("focus", 25), 1..90, " min") {
                update(s.set("focus", it).transition("reset"))
            }
            Range(s.tr("Pause"), s.num("pause", 5), 1..30, " min") {
                update(s.set("pause", it).transition("reset"))
            }
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                Button({ update(s.transition("toggle")) }) {
                    Text(if (s.deadline() > 0) s.tr("Pausieren") else "Start")
                }
                TextButton({ update(s.transition("next")) }) { Text(s.tr("Phase wechseln")) }
                TextButton({ update(s.transition("reset")) }) { Text("Reset") }
            }
            Text(
                s.tr(
                    "Die nächste Phase startet per Antippen. Android kann den Wechsel im Ruhezustand verzögern."
                ),
                color = gray,
            )
        }
        8 -> {
            Field(s.tr("Ereignis"), s.opt("name")) { set("name", it) }
            val date = s.target() ?: LocalDateTime.now().plusDays(1)
            OutlinedButton({
                DatePickerDialog(
                        c,
                        { _, y, m, d ->
                            TimePickerDialog(
                                    c,
                                    { _, h, min ->
                                        set(
                                            "date",
                                            LocalDateTime.of(y, m + 1, d, h, min)
                                                .format(
                                                    DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm")
                                                ),
                                        )
                                    },
                                    date.hour,
                                    date.minute,
                                    true,
                                )
                                .show()
                        },
                        date.year,
                        date.monthValue - 1,
                        date.dayOfMonth,
                    )
                    .show()
            }) {
                Text(s.opt("date").ifBlank { s.tr("Datum und Uhrzeit wählen") })
            }
        }
        9,
        16 -> {
            Field(
                when (k) {
                    9 -> s.tr("Ort oder Breite,Länge")
                    else -> "GitHub · owner/repo"
                },
                s.opt("source"),
            ) {
                set("source", it)
            }
            when (k) {
                9 -> {
                    Setting(s.tr("Vorhersage für morgen"), s.yes("forecast")) {
                        set("forecast", it)
                    }
                    Text(s.tr("Daten von Open-Meteo · °C"), color = gray)
                }
                16 -> {
                    Setting(s.tr("Gespeichertes GitHub-Token verwenden"), s.yes("auth", false)) {
                        set("auth", it)
                    }
                    if (s.yes("auth", false) || c.tokenSet()) {
                        var token by remember { mutableStateOf("") }
                        var tokenSet by remember { mutableStateOf(c.tokenSet()) }
                        Text(s.tr("Token für GitHub-Widgets"), fontWeight = medium)
                        Text(
                            if (tokenSet)
                                s.tr("Ein Token ist auf diesem Gerät verschlüsselt gespeichert.")
                            else s.tr("Öffentliche Repositorys funktionieren ohne Anmeldung."),
                            color = gray,
                        )
                        OutlinedTextField(
                            token,
                            { token = it },
                            label = { Text(s.tr("Optionales Lesetoken")) },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            shape = rounded,
                            modifier = Modifier.widthIn(max = 530.dp).fillMaxWidth(),
                        )
                        Row {
                            Button(
                                {
                                    runCatching { c.setToken(token) }
                                        .onSuccess {
                                            token = ""
                                            tokenSet = true
                                            c.note(s.tr("Gespeichert"))
                                        }
                                        .onFailure { c.note(s.tr("Speicherung fehlgeschlagen")) }
                                },
                                enabled = token.isNotBlank(),
                            ) {
                                Text(s.tr("Speichern"))
                            }
                            if (tokenSet)
                                TextButton({
                                    c.setToken("")
                                    set("auth", false)
                                    tokenSet = false
                                    scope.launch(Dispatchers.IO) { c.refreshKind(16) }
                                }) {
                                    Text(s.tr("Token löschen"))
                                }
                        }
                    }
                }
            }
            Button(
                {
                    scope.launch {
                        loading = true
                        try {
                            withContext(Dispatchers.IO) { c.download(k, s) }
                            refresh()
                        } finally {
                            loading = false
                        }
                    }
                },
                enabled = !loading && s.opt("source").isNotBlank(),
            ) {
                Text(if (loading) s.tr("Daten werden geladen …") else s.tr("Jetzt abrufen"))
            }
        }
        10 -> {
            Setting(s.tr("Albumcover"), s.yes("art")) { set("art", it) }
            Text(
                s.tr("Nur aktive MediaSessions. Welche Tasten reagieren, bestimmt die Medien-App."),
                color = gray,
            )
            OutlinedButton({ c.mediaSettings() }) { Text(s.tr("Medienzugriff verwalten")) }
        }
        15,
        17 -> Shortcuts(k, s, update)
        14 ->
            Text(
                s.tr(
                    "Der Status bezieht sich auf das aktive Netzwerk dieser App. Android kann die WLAN-Signalstärke verbergen."
                ),
                color = gray,
            )
    }
    if (k in remote || k in listOf(8, 11, 12, 14)) {
        val intervals = listOf(15, 30, 60, 180, 360)
        Choices(
            s.tr("Aktualisierung frühestens nach"),
            intervals.map { "$it min" },
            intervals.indexOf(s.num("interval", 30)),
        ) {
            set("interval", intervals[it])
        }
    }
    if (k == 9 || k == 11)
        Setting(if (k == 9) s.tr("Wettersymbol") else s.tr("Akkusymbol"), s.yes("symbol")) {
            set("symbol", it)
        }
    if (k != 4) Setting(s.tr("Kopfzeile"), s.yes("header")) { set("header", it) }
    if (k in listOf(5, 6, 8, 9, 11, 12, 14, 16))
        Setting(if (k == 11) s.tr("Ladebalken") else s.tr("Zusatzzeile"), s.yes("detail")) {
            set("detail", it)
        }
}
