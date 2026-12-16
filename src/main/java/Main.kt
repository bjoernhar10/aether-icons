package de.local.blackiconpack

import android.content.*
import android.os.Bundle
import android.widget.Toast
import androidx.activity.*
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.*

val white = Color.White
val black = Color.Black
val gray = Color(0xffb5b5b5)
val edge = Color(0xff353535)
val rounded = RoundedCornerShape(18.dp)
val medium = FontWeight.SemiBold

fun Context.note(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_LONG).show()

data class Logo(val component: String, val name: String, val id: Int) {
    val category
        get() =
            when {
                component.startsWith("com.amazon") || component.startsWith("com.audible") ->
                    "Amazon"
                component.startsWith("com.google") ||
                    component.startsWith("com.android.chrome") ||
                    component.startsWith("com.android.vending") -> "Google"
                else -> "Weitere"
            }
}

fun Context.logos() =
    assets.open("icons.tsv").bufferedReader().readLines().map {
        val (component, label, res) = it.split('\t')
        Logo(component, label, resources.getIdentifier(res, "drawable", packageName))
    }

@Composable
fun Theme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme =
            darkColorScheme(
                primary = white,
                onPrimary = black,
                secondary = white,
                onSecondary = black,
                background = black,
                surface = black,
                onSurface = white,
                onBackground = white,
                surfaceVariant = edge,
                onSurfaceVariant = gray,
                outline = gray,
                secondaryContainer = white,
                onSecondaryContainer = black,
                surfaceTint = white,
            )
    ) {
        Surface(Modifier.fillMaxSize(), color = black) {
            Box(Modifier.safeDrawingPadding()) { content() }
        }
    }
}

class Main : ComponentActivity() {
    val resume = mutableIntStateOf(0)

    override fun onResume() {
        super.onResume()
        resume.intValue++
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val all = logos()
        setContent { Theme { Dashboard(all, resume.intValue) } }
    }
}

@Composable
fun Title(s: String, size: Int = 21) {
    Text(s, fontWeight = medium, fontSize = size.sp, lineHeight = (size + 5).sp)
}

@Composable
fun Pill(s: String, checked: Boolean, compact: Boolean = false, action: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(50))
            .background(if (checked) white else black)
            .clickable(onClick = action)
            .padding(horizontal = if (compact) 6.dp else 13.dp, vertical = 9.dp)
    ) {
        Text(
            s,
            color = if (checked) black else white,
            fontSize = if (compact) 12.sp else 14.sp,
            maxLines = 1,
            fontWeight = if (checked) medium else FontWeight.Normal,
        )
    }
}

@Composable fun DividerLine() = HorizontalDivider(color = edge, thickness = 1.dp)

@Composable
fun Dashboard(all: List<Logo>, resume: Int) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        Content(all, resume, maxWidth >= 950.dp, maxHeight < 500.dp, maxWidth < 400.dp)
    }
}

@Composable
fun Content(all: List<Logo>, resume: Int, wide: Boolean, short: Boolean, narrow: Boolean) {
    val host = LocalContext.current as? Main
    var tab by rememberSaveable {
        mutableIntStateOf(if (host?.intent?.getBooleanExtra("dock", false) == true) 6 else 1)
    }
    var query by rememberSaveable { mutableStateOf("") }
    var selected by remember { mutableStateOf<Logo?>(null) }
    var menu by remember { mutableStateOf(false) }
    var edit by rememberSaveable { mutableIntStateOf(-1) }
    val ctx = LocalContext.current
    val tabs = listOf(1 to "Icons", 2 to "Widgets", 6 to "Dock", 4 to "Settings")

    val pages = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    val openWidgets: (Int) -> Unit = { edit = it }
    BackHandler(tab != 1) { if (edit >= 0) edit = -1 else tab = 1 }
    if (edit >= 0) {
        Editor(edit, -edit - 1, done = { edit = -1 }, cancel = { edit = -1 })
        return
    }
    Column(
        Modifier.fillMaxSize()
            .padding(horizontal = if (wide) 36.dp else 16.dp)
            .padding(top = if (short) 0.dp else if (wide) 24.dp else 12.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Image(
                painterResource(R.drawable.pack),
                null,
                Modifier.size(if (short || narrow) 40.dp else if (wide) 76.dp else 50.dp)
                    .border(1.dp, edge, rounded),
            )
            Spacer(Modifier.width(13.dp))
            Column(Modifier.weight(1f)) {
                Title("Aether", if (narrow) 18 else if (wide) 30 else 21)
                if (!short)
                    Text(
                        "Icons und Widgets",
                        fontSize = if (wide) 16.sp else 12.sp,
                        color = gray,
                        lineHeight = 16.sp,
                    )
            }
            IconButton({
                query = ""
                tab = 1
            }) {
                Icon(Icons.Default.Search, "Icons suchen")
            }
            Box {
                IconButton({ menu = true }) { Icon(Icons.Default.MoreVert, "Menü") }
                DropdownMenu(menu, { menu = false }, containerColor = Color(0xff171717)) {
                    listOf("Übersicht" to 0, "Anfragen" to 3).forEach { (label, page) ->
                        DropdownMenuItem(
                            text = { Text(label) },
                            onClick = {
                                menu = false
                                tab = page
                            },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Icon-Pack anwenden") },
                        onClick = {
                            menu = false
                            ctx.applyPack()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Über Aether") },
                        onClick = {
                            menu = false
                            tab = 5
                        },
                    )
                }
            }
        }
        val scroll = rememberScrollState()
        LaunchedEffect(tab) { scroll.animateScrollTo(if (tab >= 4) scroll.maxValue else 0) }
        Row(
            Modifier.fillMaxWidth()
                .horizontalScroll(scroll)
                .padding(vertical = if (short) 1.dp else 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            tabs.forEach { (i, t) ->
                Pill(t, tab == i, narrow) {
                    tab = i
                    if (i == 1) query = ""
                }
            }
        }
        DividerLine()
        UpdateBanner(resume, tab != 5) { tab = 5 }
        Crossfade(tab, Modifier.weight(1f), label = "Seite") { page ->
            when (page) {
                0 ->
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                        Box(Modifier.widthIn(max = 840.dp).fillMaxHeight()) {
                            Home(
                                all,
                                {
                                    tab = 1
                                    query = ""
                                },
                                { selected = it },
                            )
                        }
                    }
                1 -> Gallery(all, query, { query = it }, { selected = it }, short)
                2 -> pages.SaveableStateProvider("widgets") { Browser(resume, openWidgets) }
                6 -> DockPanel(resume)
                3 -> Requests(all, resume)
                4 -> AppSettings(resume)
                else -> About(all.size, resume)
            }
        }
    }
    selected?.let { logo ->
        Dialog({ selected = null }) {
            Column(
                Modifier.clip(rounded).background(black).border(1.dp, edge, rounded).padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Image(
                    painterResource(logo.id),
                    logo.name,
                    Modifier.size(200.dp).border(1.dp, edge, RoundedCornerShape(14)),
                )
                Spacer(Modifier.height(20.dp))
                Title(logo.name)
                Text(logo.component.substringBefore('/'), color = gray, fontSize = 12.sp)
                TextButton({ selected = null }) { Text("Schließen") }
            }
        }
    }
}

fun Context.applyPack() {
    try {
        startActivity(
            Intent("ginlemon.smartlauncher.setGSLTHEME")
                .setPackage("ginlemon.flowerfree")
                .putExtra("package", packageName)
        )
    } catch (_: ActivityNotFoundException) {
        note("Wähle Aether in den Icon-Einstellungen deines Launchers.")
    }
}

@Composable
fun Hero(all: List<Logo>) {
    val pager = androidx.compose.foundation.pager.rememberPagerState { 2 }
    Box(
        Modifier.fillMaxWidth()
            .aspectRatio(2.52f)
            .clip(rounded)
            .background(
                Brush.linearGradient(
                    listOf(Color(0xff303030), Color(0xff090909), Color(0xff232323))
                )
            )
    ) {
        androidx.compose.foundation.pager.HorizontalPager(pager, Modifier.fillMaxSize()) { page ->
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val names =
                    if (page == 0)
                        listOf(
                            "Google",
                            "ChatGPT",
                            "GitHub",
                            "Gmail",
                            "Nextcloud",
                            "Settings",
                            "Photos",
                            "Maps",
                        )
                    else
                        listOf(
                            "Kindle",
                            "Prime Video",
                            "Amazon Music",
                            "Amazon Alexa",
                            "Audible",
                            "Amazon Photos",
                            "Camera",
                            "Amazon Luna",
                        )
                val small = maxWidth < 390.dp
                val large = maxWidth > 460.dp
                val size = maxWidth * .17f
                val coords =
                    listOf(
                        .40f to -.035f,
                        .63f to -.09f,
                        .845f to .10f,
                        .49f to .44f,
                        .72f to .37f,
                        .90f to .60f,
                        .62f to .90f,
                        .82f to .81f,
                    )
                names.forEachIndexed { i, name ->
                    val logo = all.firstOrNull { it.name == name } ?: return@forEachIndexed
                    Image(
                        painterResource(logo.id),
                        null,
                        Modifier.offset(maxWidth * coords[i].first, maxHeight * coords[i].second)
                            .size(size)
                            .rotate(-21f)
                            .border(1.dp, Color(0xff242424), RoundedCornerShape(14)),
                    )
                }
                Column(
                    Modifier.align(Alignment.CenterStart)
                        .offset(y = maxHeight * .12f)
                        .padding(start = if (small) 10.dp else 18.dp)
                ) {
                    Title(
                        if (page == 0) "Aether" else "Amazon",
                        if (large) 26 else if (small) 16 else 19,
                    )
                    Text(
                        if (page == 0) "Clean · Minimal · Consistent" else "Auch für Fire-Apps",
                        fontSize = if (large) 14.sp else if (small) 9.sp else 11.sp,
                    )
                }
            }
        }
        Row(
            Modifier.align(Alignment.BottomCenter).padding(9.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            repeat(2) {
                Box(
                    Modifier.size(18.dp, 3.dp)
                        .background(if (pager.currentPage == it) white else edge, rounded)
                )
            }
        }
    }
}

@Composable
fun LogoTile(l: Logo, click: (Logo) -> Unit, size: Dp = 68.dp) {
    Column(
        Modifier.fillMaxWidth().clip(rounded).clickable { click(l) }.padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Image(
            painterResource(l.id),
            null,
            Modifier.size(size).border(1.dp, edge, RoundedCornerShape(14)),
        )
        Spacer(Modifier.height(5.dp))
        Text(
            l.name,
            fontSize = if (size < 52.dp) 10.sp else 12.sp,
            lineHeight = 15.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun Home(all: List<Logo>, more: () -> Unit, click: (Logo) -> Unit) {
    val ctx = LocalContext.current
    val list =
        listOf(
                "Chrome",
                "Gmail",
                "YouTube",
                "Nextcloud",
                "GitHub",
                "ChatGPT",
                "Files",
                "Settings",
                "Calendar",
                "Camera",
                "Maps",
                "Drive",
            )
            .mapNotNull { n -> all.find { it.name == n } }
    val apply: @Composable () -> Unit = {
        Button({ ctx.applyPack() }, Modifier.fillMaxWidth(.94f).height(48.dp)) {
            Icon(painterResource(R.drawable.layers), null, Modifier.size(23.dp))
            Text("  Als Icon-Pack anwenden", fontSize = 15.sp)
        }
    }
    val icons: @Composable (Boolean) -> Unit = { dense ->
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Title("Icon-Vorschau", if (dense) 16 else 19)
            Text("  ${all.size}", color = gray)
            Spacer(Modifier.weight(1f))
            TextButton(more) { Text(if (dense) "Alle →" else "Alle anzeigen  →") }
        }
        BoxWithConstraints {
            val cols = if (maxWidth >= 310.dp) 6 else 4
            val side = minOf(if (dense) 44.dp else 68.dp, maxWidth / cols - 7.dp)
            Column {
                list.chunked(cols).forEach { row ->
                    Row { row.forEach { Box(Modifier.weight(1f)) { LogoTile(it, click, side) } } }
                }
            }
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxHeight < 380.dp && maxWidth > 600.dp) {
            Row(
                Modifier.fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Hero(all)
                    Spacer(Modifier.height(12.dp))
                    apply()
                }
                Column(Modifier.weight(1f)) { icons(true) }
            }
        } else {
            Column(
                Modifier.fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Hero(all)
                Spacer(Modifier.height(10.dp))
                icons(false)
                Spacer(Modifier.height(24.dp))
                apply()
            }
        }
    }
}

@Composable
fun Gallery(
    all: List<Logo>,
    query: String,
    change: (String) -> Unit,
    click: (Logo) -> Unit,
    short: Boolean,
) {
    var cat by rememberSaveable { mutableStateOf("Alle") }
    val result =
        all.filter {
            (cat == "Alle" || it.category == cat) &&
                (it.name.contains(query, true) ||
                    it.component.substringBefore('/').contains(query, true))
        }
    Column {
        OutlinedTextField(
            query,
            change,
            Modifier.fillMaxWidth().padding(top = if (short) 2.dp else 12.dp),
            singleLine = true,
            shape = rounded,
            placeholder = { Text("Icons durchsuchen") },
            leadingIcon = { Icon(Icons.Default.Search, null) },
            trailingIcon = {
                if (query.isNotEmpty())
                    IconButton({ change("") }) { Icon(Icons.Default.Close, "Löschen") }
            },
        )
        Row(
            Modifier.horizontalScroll(rememberScrollState())
                .padding(vertical = if (short) 0.dp else 10.dp)
        ) {
            listOf("Alle", "Amazon", "Google", "Weitere").forEach {
                Pill(it, cat == it) { cat = it }
            }
        }
        if (!short)
            Text(
                if (result.size == 1) "1 Icon" else "${result.size} Icons  ·  A–Z",
                color = gray,
                modifier = Modifier.padding(bottom = 8.dp),
            )
        key(query, cat) {
            LazyVerticalGrid(GridCells.Adaptive(88.dp)) {
                items(result, key = { it.component }) { LogoTile(it, click) }
            }
        }
    }
}

@Composable
fun Requests(all: List<Logo>, resume: Int) {
    val c = LocalContext.current
    var refresh by remember { mutableIntStateOf(0) }
    val missing by
        produceState<List<Pair<String, String>>?>(null, resume, refresh) {
            value =
                withContext(Dispatchers.IO) {
                    val found = all.map { it.component }.toSet()
                    c.packageManager
                        .queryIntentActivities(
                            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),
                            0,
                        )
                        .map {
                            it.loadLabel(c.packageManager).toString() to
                                ComponentName(it.activityInfo.packageName, it.activityInfo.name)
                                    .flattenToString()
                        }
                        .distinctBy { it.second }
                        .filter { it.second !in found }
                        .sortedBy { it.first.lowercase() }
                }
        }
    val scope = rememberCoroutineScope()
    val export =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/xml")) { uri
            ->
            if (uri != null)
                scope.launch {
                    val ok =
                        withContext(Dispatchers.IO) {
                            runCatching {
                                    requireNotNull(c.contentResolver.openOutputStream(uri, "wt"))
                                        .bufferedWriter()
                                        .use { out ->
                                            out.write("<resources>\n")
                                            missing.orEmpty().forEach {
                                                out.write(
                                                    "  <item component=\"ComponentInfo{${it.second}}\" drawable=\"ic_${it.second.lowercase().replace(Regex("[^a-z0-9]"),"_")}\"/>\n"
                                                )
                                            }
                                            out.write("</resources>\n")
                                        }
                                }
                                .isSuccess
                        }
                    c.note(if (ok) "Mappings gespeichert" else "Export fehlgeschlagen")
                }
        }
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(vertical = 22.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Title("Icon-Anfragen", 25)
        Text(
            when (missing?.size) {
                null -> "Apps werden geprüft …"
                0 -> "Alle sichtbaren Launcher-Apps haben ein passendes Icon."
                1 -> "Ein fehlendes Icon"
                else -> "${missing?.size} fehlende Icons"
            },
            color = gray,
        )
        Row {
            OutlinedButton({ refresh++ }) { Text("Erneut prüfen") }
            Spacer(Modifier.width(8.dp))
            Button({ export.launch("appfilter.xml") }, enabled = !missing.isNullOrEmpty()) {
                Text("XML exportieren")
            }
        }
        missing?.forEach {
            DividerLine()
            Title(it.first, 17)
            Text(it.second, color = gray, fontSize = 13.sp)
        }
    }
}

@Composable
fun About(count: Int, resume: Int) {
    val c = LocalContext.current
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Image(
            painterResource(R.drawable.pack),
            null,
            Modifier.size(84.dp).border(1.dp, edge, rounded),
        )
        Title("Aether", 28)
        Text(
            "Version ${c.packageManager.getPackageInfo(c.packageName,0).versionName}  ·  $count Icons  ·  ${titles.size} Widgets"
        )
        DividerLine()
        UpdatePanel(resume)
        DividerLine()
        Text("Weiße Originalmotive auf tiefem Schwarz. Entwickelt für Smart Launcher 6.")
        Text(
            "Kalenderdaten werden nur nach deiner Freigabe auf diesem Gerät gelesen. Einstellungen bleiben lokal. Keine Werbung, keine Tracker.",
            color = gray,
        )
    }
}
