package de.local.blackiconpack

import android.content.*
import android.provider.Settings
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*

val categories = listOf("Zeit & Datum", "Produktivität", "Wetter", "Medien", "System", "Netzwerk")
val category =
    mapOf(
        0 to 0,
        1 to 0,
        2 to 0,
        3 to 0,
        4 to 0,
        5 to 1,
        6 to 1,
        7 to 1,
        8 to 1,
        9 to 2,
        10 to 3,
        11 to 4,
        12 to 4,
        14 to 5,
        15 to 1,
        16 to 5,
        17 to 1,
    )
val order = listOf(4, 0, 1, 2, 3, 5, 6, 7, 8, 15, 17, 9, 10, 11, 12, 14, 16)

@Composable
fun Browser(resume: Int, open: (Int) -> Unit) {
    val c = LocalContext.current
    var search by rememberSaveable { mutableStateOf("") }
    var group by rememberSaveable { mutableIntStateOf(-1) }
    var size by rememberSaveable { mutableIntStateOf(1) }
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30000)
            tick++
        }
    }
    val active =
        remember(resume) {
            order.associateWith { c.manager().getAppWidgetIds(c.provider(it)).toList() }
        }
    val shown =
        order.filter {
            (group < 0 || category.getValue(it) == group) &&
                (titles.getValue(it) +
                        " " +
                        categories[category.getValue(it)] +
                        " " +
                        when (it) {
                            5 -> "Notizen"
                            6 -> "Aufgaben"
                            10 -> "Medien"
                            else -> ""
                        })
                    .contains(search.trim(), true)
        }
    val rows =
        shown.flatMap { k ->
            if (group == -2) active[k].orEmpty().map { k to it } else listOf(k to -k - 1)
        }
    val state = key(search, group, size) { rememberLazyGridState() }

    LazyVerticalGrid(
        GridCells.Adaptive(listOf(185, 290, 430)[size].dp),
        Modifier.fillMaxSize(),
        state,
        contentPadding = PaddingValues(vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        search,
                        { search = it },
                        Modifier.weight(1f),
                        placeholder = { Text("Widgets suchen", maxLines = 1) },
                        singleLine = true,
                        shape = rounded,
                        leadingIcon = { Icon(Icons.Default.Search, null) },
                        trailingIcon = {
                            if (search.isNotBlank())
                                IconButton({ search = "" }) { Icon(Icons.Default.Close, "Löschen") }
                        },
                    )
                    Spacer(Modifier.width(10.dp))
                    IconButton({ size = (size + 1) % 3 }, Modifier.border(1.dp, edge, rounded)) {
                        Icon(Icons.Default.List, "Galeriegröße ändern")
                    }
                }
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Pill("Alle  ${order.size}", group == -1) { group = -1 }
                    Pill("Platziert  " + active.values.sumOf { it.size }, group == -2) {
                        group = -2
                    }
                    categories.forEachIndexed { i, name -> Pill(name, group == i) { group = i } }
                }
                if (group == -2)
                    Text(
                        "Instanz zum Bearbeiten auswählen. Entfernen und Skalieren erfolgt im Launcher.",
                        color = gray,
                        fontSize = 14.sp,
                    )
                if (rows.isEmpty())
                    Text(
                        if (group == -2) "Keine passenden Instanzen." else "Keine Treffer.",
                        color = gray,
                    )
            }
        }
        items(rows, key = { it.second }) { (k, id) ->
            val s = remember(id, resume) { c.style(id) }
            Column(
                Modifier.clip(rounded).clickable {
                    if (id > 0) c.startActivity(Intent(c, Configure::class.java).putExtra(ID, id))
                    else open(k)
                }
            ) {
                BoxWithConstraints(
                    Modifier.fillMaxWidth()
                        .aspectRatio(1.95f)
                        .clip(rounded)
                        .background(androidx.compose.ui.graphics.Color(0xff171717))
                        .padding(9.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Preview(
                        k,
                        s,
                        resume + tick,
                        Modifier.width(minOf(maxWidth, maxHeight * ratios.getValue(k))),
                    )
                }
                Row(
                    Modifier.padding(start = 5.dp, end = 6.dp, top = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(s.title(k), fontWeight = medium, fontSize = 16.sp)
                        Text(
                            if (id > 0) "Instanz $id" else categories[category.getValue(k)],
                            fontSize = 12.sp,
                            color = gray,
                        )
                    }
                    Icon(
                        if (id > 0) Icons.Default.Settings else Icons.Default.Add,
                        "Konfigurieren",
                        Modifier.size(21.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun AppSettings(resume: Int) {
    val c = LocalContext.current
    var active by remember(resume) { mutableStateOf(c.allowed()) }
    val permission =
        androidx.activity.compose.rememberLauncherForActivityResult(
            androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
        ) {
            active = it
        }
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        var global by remember { mutableIntStateOf(Language.global) }
        Choices("Standard-Widget-Sprache", listOf("System", "Deutsch", "English"), global) {
            global = it
            Language.change(c, it)
        }
        DividerLine()
        Title("Zugriff & Datenquellen", 24)
        Text(if (active) "Kalenderzugriff erteilt" else "Kein Kalenderzugriff")
        if (!active) OutlinedButton({ permission.launch(READ) }) { Text("Lesezugriff anfragen") }
        Text(
            "Für die Musiksteuerung benötigt Android den Benachrichtigungszugriff. Aether verwendet ihn nur für aktive Mediensitzungen.",
            color = gray,
        )
        OutlinedButton({ c.mediaSettings() }) { Text("Medienzugriff verwalten") }
        DividerLine()
        Title("Widget-Daten", 19)
        Text(
            "Wetterdaten von Open-Meteo. Standorte werden nur bei einer Abfrage an Open-Meteo gesendet.",
            color = gray,
        )
        OutlinedButton({
            c.startActivity(
                Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://open-meteo.com/"))
            )
        }) {
            Text("Open-Meteo · Datenquelle")
        }
        Text(
            "Notizen und Aufgaben bleiben in der lokalen Datenbank. Gestaltung und Abrufintervalle lassen sich pro Widget ändern.",
            color = gray,
        )
    }
}

fun Context.mediaSettings() {
    runCatching { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
        .onFailure { note("Bitte Benachrichtigungszugriff in Android öffnen.") }
}
