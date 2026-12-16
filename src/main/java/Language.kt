package de.local.blackiconpack

import android.app.Application
import android.content.*
import java.util.Locale
import java.util.concurrent.Executors

class Aether : Application() {
    override fun onCreate() {
        super.onCreate()
        Language.global = getSharedPreferences("language", 0).getInt("global", 0)
        batteryWatch()
    }
}

object Language {
    @Volatile var global = 0
    val worker = Executors.newSingleThreadExecutor()

    fun locale(code: Int): Locale =
        when (if (code == -1) global else code) {
            1 -> Locale.GERMAN
            2 -> Locale.ENGLISH
            else -> Locale.getDefault()
        }

    fun change(c: Context, code: Int) {
        global = code
        c.getSharedPreferences("language", 0).edit().putInt("global", code).apply()
        val app = c.applicationContext
        worker.execute { providers.keys.forEach { app.refreshKind(it) } }
    }
}

fun Style.tr(key: String) = LanguageText.lookup(key, locale.language == "de")

object LanguageText {
    fun lookup(key: String, german: Boolean) = if (german) key else english[key] ?: key
}

fun Style.title(k: Int) = tr(titles.getValue(k))

val english =
    mapOf(
        "Amazon-Dock-Taste · Meta links" to "Amazon dock key · Left Meta",
        "Nur für die Alexa Tablet Pro Keyboard. Kurz drücken und loslassen. USB-Datenkabel vorher trennen. Android kann die Taste reservieren. Andere Meta-Kürzel können beeinträchtigt werden." to
            "Alexa Tablet Pro Keyboard only. Disconnect the USB data cable, then tap and release. Android may reserve this key. Other Meta shortcuts may be affected.",
        "Dock-Taste erkennen" to "Detect dock key",
        "Zuordnung entfernen" to "Remove mapping",
        "Jetzt die physische Dock-Taste drücken. Nur weitergeleitete Sondertasten können zugeordnet werden." to
            "Press the physical dock key now. Only special keys delivered to the app can be mapped.",
        "Taste erkannt" to "Key detected",
        "Taste nicht zuweisbar" to "Key cannot be assigned",
        "Zusatzzeile" to "Details",
        "Ladebalken" to "Charge bar",
        "Kopfzeile" to "Header",
        "Akkusymbol" to "Battery symbol",
        "Wettersymbol" to "Weather symbol",
        "Aktualisierung frühestens nach" to "Minimum refresh interval",
        "Der Status bezieht sich auf das aktive Netzwerk dieser App. Android kann die WLAN-Signalstärke verbergen." to
            "Status reflects this app’s active network. Android may hide Wi-Fi signal strength.",
        "Medienzugriff verwalten" to "Manage media access",
        "Nur aktive MediaSessions. Welche Tasten reagieren, bestimmt die Medien-App." to
            "Only active media sessions. The media app determines which controls work.",
        "Albumcover" to "Album artwork",
        "Token löschen" to "Delete token",
        "Speicherung fehlgeschlagen" to "Could not save",
        "Gespeichert" to "Saved",
        "Optionales Lesetoken" to "Optional read token",
        "Öffentliche Repositorys funktionieren ohne Anmeldung." to
            "Public repositories work without signing in.",
        "Ein Token ist auf diesem Gerät verschlüsselt gespeichert." to
            "A token is stored encrypted on this device.",
        "Token für GitHub-Widgets" to "GitHub widget token",
        "Gespeichertes GitHub-Token verwenden" to "Use saved GitHub token",
        "Daten von Open-Meteo · °C" to "Data from Open-Meteo · °C",
        "Vorhersage für morgen" to "Tomorrow’s forecast",
        "Ort oder Breite,Länge" to "City or latitude,longitude",
        "Datum und Uhrzeit wählen" to "Choose date and time",
        "Ereignis" to "Event",
        "Die nächste Phase startet per Antippen. Android kann den Wechsel im Ruhezustand verzögern." to
            "Tap to start the next phase. Android may delay transitions during sleep.",
        "Phase wechseln" to "Switch phase",
        "Pausieren" to "Pause",
        "Pause" to "Break",
        "Kalenderwoche" to "Week number",
        "Datum" to "Date",
        "Gruppe" to "Group",
        "Listenname" to "List name",
        "Beschriftung (optional)" to "Label (optional)",
        "Webadresse mit https://" to "Web address with https://",
        "Suchen" to "Search",
        "App auswählen" to "Select app",
        "Entfernen" to "Remove",
        "App wählen" to "Choose app",
        "Nicht belegt" to "Unassigned",
        "Eintrag löschen?" to "Delete item?",
        "Löschen" to "Delete",
        "Ändern" to "Edit",
        "Einträge werden sofort in dieser Liste gespeichert." to
            "Items are saved immediately in this list.",
        "Änderung sichern" to "Save change",
        "Hinzufügen" to "Add",
        "Aufgabe" to "Task",
        "Notiz" to "Note",
        "Auf Standard zurücksetzen" to "Reset to defaults",
        "Termine werden nur mit deiner Kalenderfreigabe gelesen." to
            "Events are only read with calendar permission.",
        "Alle sichtbaren Kalender" to "All visible calendars",
        "Kalender" to "Calendar",
        "Termine anzeigen" to "Show events",
        "Numerisch" to "Numeric",
        "Monatsname" to "Month name",
        "Datumsformat" to "Date format",
        "Sonntag" to "Sunday",
        "Montag" to "Monday",
        "Wochenbeginn" to "Week starts on",
        "Sprache" to "Language",
        "Weiß" to "White",
        "Dunkel" to "Dark",
        "Rahmenfarbe" to "Border color",
        "Rahmenstärke" to "Border width",
        "Schriftgröße" to "Font size",
        "Transparenz" to "Transparency",
        "Standard" to "Default",
        "Schrift" to "Font",
        "Grau" to "Gray",
        "Graphit" to "Graphite",
        "Schwarz" to "Black",
        "Hintergrund" to "Background",
        "Darstellung" to "Appearance",
        "Groß" to "Large",
        "Mittel" to "Medium",
        "Klein" to "Small",
        "Widget-Fläche · Raster im Launcher anpassen" to
            "Widget area · adjust the grid in your launcher",
        "Nach dem Speichern im Widget-Menü des Launchers hinzufügen." to
            "After saving, add from your launcher widget menu.",
        "Zum Homescreen hinzufügen" to "Add to home screen",
        "Speichern" to "Save",
        "Zurück" to "Back",
        "Einstellungen gespeichert" to "Settings saved",
        "Bitte über den Widget-Dialog des Launchers hinzufügen." to
            "Add through the launcher widget menu.",
        "Ungültige Verknüpfung" to "Invalid shortcut",
        "Bitte eine Quelle eintragen." to "Please enter a source.",
        "Bitte ein Datum wählen." to "Please choose a date.",
        "Ohne Freigabe bleiben Termine ausgeblendet." to "Events remain hidden without permission.",
        "Daten werden geladen …" to "Loading data …",
        "Jetzt abrufen" to "Fetch now",
        "App nicht verfügbar" to "App unavailable",
        "Dock in Aether erneut starten" to "Restart the dock in Aether",
        "Alle Apps" to "All apps",
        "Apps suchen" to "Search apps",
        "Schließen" to "Close",
        "Keine Treffer" to "No matches",
        "Position" to "Position",
        "Ausrichtung" to "Alignment",
        "Icon-Größe" to "Icon size",
        "Icon-Abstand" to "Icon spacing",
        "Innenabstand" to "Padding",
        "Länge" to "Length",
        "Randabstand" to "Offset",
        "Grauwert" to "Gray level",
        "Deckkraft" to "Opacity",
        "Eckenradius" to "Corner radius",
        "Rahmen" to "Border",
        "Animation" to "Animation",
        "App-Namen" to "App names",
        "Trennlinien" to "Dividers",
        "Scrollen bei Überlauf" to "Scroll overflow",
        "App-Drawer" to "App drawer",
        "Drawer-Spalten" to "Drawer columns",
        "Namen im Drawer" to "Drawer labels",
        "Modus" to "Mode",
        "Ausblenden nach" to "Hide after",
        "Nach App-Start ausblenden" to "Hide after launch",
        "Bei Tippen außerhalb ausblenden" to "Hide on outside tap",
        "Bei Bildschirmtastatur ausblenden" to "Hide for on-screen keyboard",
        "Bei Vollbild ausblenden" to "Hide in fullscreen",
        "Nach Neustart starten" to "Start after reboot",
        "Aktivierung" to "Activation",
        "Aktivierungsrand" to "Activation edge",
        "Wischdistanz" to "Swipe distance",
        "Dock-Sprache" to "Dock language",
        "Einstellung nicht verfügbar" to "Setting unavailable",
        "Favoriten" to "Favorites",
        "Aussehen" to "Appearance",
        "Verhalten" to "Behavior",
        "Gesten & Tasten" to "Gestures & keys",
        "Erweitert" to "Advanced",
        "Mitte" to "Center",
        "Über anderen Apps erlaubt" to "Overlay allowed",
        "Beim Einschalten benötigt das Dock die Freigabe „Über anderen Apps einblenden“." to
            "Enable to allow the dock to display over other apps.",
        "Dock umschalten" to "Toggle dock",
        "Lange drücken und ziehen, um Favoriten zu sortieren." to
            "Hold and drag to reorder favorites.",
        "Ohne Favoriten bleibt der Drawer verfügbar." to
            "The drawer stays available when no favorites are pinned.",
        "Immer sichtbar" to "Always visible",
        "Automatisch" to "Auto-hide",
        "Manuell" to "Manual",
        "Abhängig von den sichtbaren Systemleisten, die Android meldet." to
            "Depends on system bar visibility reported by Android.",
        "Zuletzt verwendet" to "Recent apps",
        "Für letzte Apps und Ausnahmen wird lokaler Nutzungszugriff benötigt." to
            "Recent apps and exclusions need local usage access.",
        "Nutzungszugriff für App-Ausnahmen" to "Usage access for app exclusions",
        "Wischen" to "Swipe",
        "Tippen" to "Tap",
        "Nur Shortcut" to "Shortcut only",
        "Aether lange drücken → Aether Dock. Mit Pfeilen oder Tab navigieren, Enter öffnet, Escape schließt. Tippen startet die Suche." to
            "Long press Aether → Aether Dock. Use arrows or Tab, Enter to open, Escape to close. Type to search.",
        "Für globale Kürzel ist der optionale Bedienungshilfedienst erforderlich. Keine Tasten werden gespeichert außer dem gewählten Kürzel. Systemtasten können reserviert sein." to
            "Global shortcuts require the optional accessibility service. Only your shortcut is stored. System keys may be reserved.",
        "Nur auf dem Homescreen dauerhaft anzeigen" to "Always show on home screen only",
        "Benötigt Nutzungszugriff zur lokalen Erkennung des Homescreens. In Apps bleibt das Dock verborgen, bis du es per Taste oder Shortcut öffnest." to
            "Uses local usage access to detect your home screen. In apps the dock stays hidden until you open it with a key or shortcut.",
        "Globales Tastenkürzel" to "Global shortcut",
        "Kürzel ändern" to "Change shortcut",
        "Berechtigungen" to "Permissions",
        "Overlay" to "Overlay",
        "Nutzungszugriff" to "Usage access",
        "Tastendienst" to "Keyboard service",
        "erlaubt" to "allowed",
        "aus" to "off",
        "Overlay verwalten" to "Manage overlay",
        "Nutzungszugriff verwalten" to "Manage usage access",
        "Bedienungshilfen verwalten" to "Manage accessibility",
        "Dock zurücksetzen" to "Reset dock",
        "Apps hinzufügen" to "Add apps",
        "Dock in Apps ausblenden" to "Hide dock in apps",
        "Dock und Favoriten zurücksetzen?" to "Reset dock and favorites?",
        "Zurücksetzen" to "Reset",
        "Abbrechen" to "Cancel",
        "Ctrl, Alt oder Meta und eine Taste drücken" to "Press Ctrl, Alt or Meta and a key",
        "Dock ein- oder ausblenden" to "Toggle dock",
        "Beenden" to "Stop",
        "Dock öffnen" to "Open dock",
        "Unten" to "Bottom",
        "Oben" to "Top",
        "Links" to "Left",
        "Rechts" to "Right",
        "Erholung" to "Break",
        "Monatskalender" to "Month calendar",
        "Kompaktes Datum" to "Compact date",
        "Tagesagenda" to "Daily agenda",
        "Wochenkalender" to "Week calendar",
        "Digitaluhr" to "Digital clock",
        "Wetter" to "Weather",
        "Musikplayer" to "Music player",
        "Akku" to "Battery",
        "Ganztägig" to "All day",
        "Ohne Titel" to "Untitled",
        "Heute" to "Today",
        "Termine ausgeblendet" to "Events hidden",
        "Kalenderzugriff erlauben" to "Allow calendar access",
        "Kalender nicht verfügbar" to "Calendar unavailable",
        "Keine Termine heute" to "No events today",
        "EEEE, d. MMMM" to "EEEE, MMMM d",
        "dd.MM.yyyy" to "MM/dd/yyyy",
        "KW " to "Week ",
        "Keine Notizen" to "No notes",
        "Keine Aufgaben" to "No tasks",
        "+ Neue Notiz" to "+ New note",
        "+ Neue Aufgabe" to "+ New task",
        "Fokus" to "Focus",
        "Datum wählen" to "Choose date",
        "JJJJ-MM-TT HH:mm" to "YYYY-MM-DD HH:mm",
        "Erreicht" to "Reached",
        "Tag" to "day",
        "Tage" to "days",
        "Weiter" to "Next",
        "Aufgabe umschalten" to "Toggle task",
        "Wiedergabe" to "Playing",
        "Keine Sitzung" to "No session",
        "Medien-App starten oder Zugriff prüfen" to "Start a media app or check access",
        "Wird geladen" to "Charging",
        "Voll" to "Full",
        "Laden pausiert" to "Charging paused",
        "Akkubetrieb" to "On battery",
        "Unbekannt" to "Unknown",
        "Speicher " to "Storage ",
        "frei" to "free",
        "WLAN" to "Wi-Fi",
        "Mobilfunk" to "Cellular",
        "Netzwerk" to "Network",
        " · Nicht bestätigt" to " · Unverified",
        "VPN aktiv" to "VPN active",
        "Kein VPN erkannt" to "No VPN detected",
        "Signal nicht verfügbar" to "Signal unavailable",
        "Anzeige" to "Display",
        "Ton" to "Sound",
        "Einstellungen" to "Settings",
        "Verknüpfungen wählen" to "Choose shortcuts",
        "Klar" to "Clear",
        "Heiter" to "Mostly clear",
        "Teilweise bewölkt" to "Partly cloudy",
        "Bedeckt" to "Overcast",
        "Nebel" to "Fog",
        "Nieselregen" to "Drizzle",
        "Regen" to "Rain",
        "Schnee" to "Snow",
        "Schauer" to "Showers",
        "Schneeschauer" to "Snow showers",
        "Gewitter" to "Thunderstorm",
        "Wettercode" to "Weather code",
        "Morgen" to "Tomorrow",
        "T: " to "L: ",
        "Quelle wählen" to "Choose source",
        "Aktualisieren" to "Refresh",
        "Zum Einrichten antippen" to "Tap to configure",
        "Veraltet · " to "Outdated · ",
        "Ort nicht gefunden" to "Location not found",
        "Format owner/repo" to "Use owner/repo",
        "Token fehlt" to "Missing token",
        "Zeitüberschreitung" to "Timed out",
        "Host nicht gefunden" to "Host not found",
        "Datenformat unbekannt" to "Unknown data format",
        "Nicht erreichbar" to "Unavailable",
        "Quelle und Verbindung prüfen" to "Check source and connection",
        "HTTPS-Adresse erforderlich" to "HTTPS address required",
        "toggle" to "Play or pause",
        "next" to "Next",
        "prev" to "Previous",
        "reset" to "Reset",
    )

fun Style.weatherTitle(raw: String): String {
    if (!raw.contains(" · ")) return tr(raw)
    val state = raw.substringAfterLast(" · ")
    return raw.substringBeforeLast(" · ") +
        " · " +
        tr(state).replace("Wettercode", tr("Wettercode"))
}

private var watching = false
private val power =
    object : BroadcastReceiver() {
        var last = ""

        override fun onReceive(c: Context, i: Intent) {
            val state =
                listOf("level", "status", "plugged").map { i.getIntExtra(it, -1) }.toString()
            if (last == state) return
            last = state
            val result = goAsync()
            Language.worker.execute {
                try {
                    c.refreshKind(11)
                } finally {
                    result.finish()
                }
            }
        }
    }

@Synchronized
fun Context.batteryWatch() {
    val active = manager().getAppWidgetIds(provider(11)).isNotEmpty()
    if (active == watching) return
    watching = active
    if (active)
        applicationContext.registerReceiver(power, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    else applicationContext.unregisterReceiver(power)
}
