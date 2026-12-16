package de.local.blackiconpack

import android.app.*
import android.content.*
import android.media.MediaMetadata
import android.media.session.*
import android.net.*
import android.net.wifi.WifiManager
import android.os.*
import android.service.notification.NotificationListenerService
import java.time.*
import java.time.format.DateTimeFormatter
import java.time.temporal.WeekFields
import java.util.concurrent.Executors
import kotlin.math.*

fun Context.controllers(): List<MediaController> =
    try {
        getSystemService(MediaSessionManager::class.java)
            .getActiveSessions(ComponentName(this, SessionAccess::class.java))
            .sortedByDescending { it.playbackState?.state == PlaybackState.STATE_PLAYING }
    } catch (_: SecurityException) {
        emptyList()
    }

class SessionAccess : NotificationListenerService() {
    private val executor = Executors.newSingleThreadExecutor()
    private val manager by lazy { getSystemService(MediaSessionManager::class.java) }
    private var observed = listOf<MediaController>()

    private fun redraw() {
        if (!executor.isShutdown) executor.execute { refreshKind(10) }
    }

    private val callback =
        object : MediaController.Callback() {
            override fun onMetadataChanged(metadata: MediaMetadata?) {
                redraw()
            }

            override fun onPlaybackStateChanged(state: PlaybackState?) {
                redraw()
            }
        }
    private val changes =
        MediaSessionManager.OnActiveSessionsChangedListener { sessions -> bind(sessions.orEmpty()) }

    private fun bind(list: List<MediaController>) {
        observed.forEach { it.unregisterCallback(callback) }
        observed = list
        observed.forEach { it.registerCallback(callback) }
        redraw()
    }

    override fun onListenerConnected() {
        runCatching {
            manager.addOnActiveSessionsChangedListener(
                changes,
                ComponentName(this, SessionAccess::class.java),
            )
            bind(controllers())
        }
    }

    override fun onListenerDisconnected() {
        manager.removeOnActiveSessionsChangedListener(changes)
        bind(emptyList())
    }

    override fun onDestroy() {
        observed.forEach { it.unregisterCallback(callback) }
        manager.removeOnActiveSessionsChangedListener(changes)
        executor.shutdown()
        super.onDestroy()
    }
}

fun Style.duration() =
    num(if (yes("break", false)) "pause" else "focus", if (yes("break", false)) 5 else 25) * 60000L

fun Style.deadline() = opt("until").toLongOrNull() ?: 0L

fun Style.left() =
    if (deadline() > 0) (deadline() - System.currentTimeMillis()).coerceAtLeast(0)
    else opt("left").toLongOrNull() ?: duration()

fun Style.transition(cmd: String): Style {
    fun stopped() = set("until", 0).set("left", "")
    return when (cmd) {
        "reset" -> stopped().set("break", false)
        "next" -> stopped().set("break", !yes("break", false))
        "expire" -> if (deadline() > 0 && left() == 0L) transition("next") else this
        else ->
            if (deadline() > 0 && left() > 0) set("left", left()).set("until", 0)
            else if (left() == 0L) transition("next").transition("toggle")
            else set("until", System.currentTimeMillis() + left())
    }
}

fun Context.controlIntent(k: Int, id: Int, cmd: String) =
    PendingIntent.getBroadcast(
        this,
        id,
        Intent().setComponent(provider(k)).setAction("control.$cmd").putExtra(ID, id),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

fun Context.timerAlarm(id: Int, s: Style, k: Int = 7) {
    val alarms = getSystemService(AlarmManager::class.java)
    val intent = controlIntent(k, id, "expire")
    alarms.cancel(intent)
    val target =
        if (k == 7) s.deadline()
        else s.target()?.atZone(ZoneId.systemDefault())?.toInstant()?.toEpochMilli() ?: 0L
    if (target > System.currentTimeMillis() || k == 7 && target > 0)
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, target, intent)
}

fun Context.control(k: Int, id: Int, cmd: String) {
    val s = style(id)
    when (k) {
        7 -> {
            val changed = s.transition(cmd)
            save(id, changed)
            timerAlarm(id, changed)
        }
        10 -> controllers().firstOrNull()?.let { sendTransport(it, cmd) }
        6 -> {
            val list = memos().top(k, s.opt("group"))
            list
                .firstOrNull { it.uid.toString() == cmd }
                ?.let { memos().put(it.copy(completed = !it.completed)) }
            refreshKind(6)
            return
        }
    }
    refresh(id, k)
}

fun Style.target(): LocalDateTime? =
    runCatching {
            LocalDateTime.parse(
                opt("date"),
                DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm")
                    .withResolverStyle(java.time.format.ResolverStyle.STRICT),
            )
        }
        .getOrNull()

fun Style.slots() = (0..5).map { opt("slot$it") }

fun Context.action(value: String): Intent? {
    if (value.isBlank()) return null
    val intent =
        when {
            value.startsWith("https://") || value.startsWith("http://") ->
                Intent(Intent.ACTION_VIEW, Uri.parse(value)).addCategory(Intent.CATEGORY_BROWSABLE)
            value.startsWith("android.settings.") && value in actions.values -> Intent(value)
            else -> ComponentName.unflattenFromString(value)?.let { Intent.makeMainActivity(it) }
        }
    return intent?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}

val actions =
    linkedMapOf(
        "WLAN" to "android.settings.WIFI_SETTINGS",
        "VPN" to "android.settings.VPN_SETTINGS",
        "Bluetooth" to "android.settings.BLUETOOTH_SETTINGS",
        "Anzeige" to "android.settings.DISPLAY_SETTINGS",
        "Ton" to "android.settings.SOUND_SETTINGS",
        "Einstellungen" to "android.settings.SETTINGS",
    )

fun Context.live(k: Int, s: Style): Lines {
    val now = LocalDateTime.now()
    return when (k) {
        4 ->
            Lines(
                if (s.yes("dateOn"))
                    now.format(DateTimeFormatter.ofPattern(s.tr("EEEE, d. MMMM"), s.locale))
                else "",
                now.format(DateTimeFormatter.ofPattern("HH:mm")),
                if (s.yes("weekOn"))
                    s.tr("KW ") +
                        now.get(WeekFields.ISO.weekOfWeekBasedYear()) +
                        " · " +
                        now.get(WeekFields.ISO.weekBasedYear())
                else "",
            )
        5,
        6 -> {
            val rows = memos().top(k, s.opt("group"))
            fun row(i: Int) =
                rows.getOrNull(i)?.let {
                    (if (k == 5) "" else if (it.completed) "☑  " else "☐  ") +
                        it.body.substringBefore('\n')
                }
            Lines(
                s.opt("group").ifBlank { s.title(k) },
                row(0) ?: if (k == 5) s.tr("Keine Notizen") else s.tr("Keine Aufgaben"),
                if (k == 5) s.tr("+ Neue Notiz") else row(1) ?: s.tr("+ Neue Aufgabe"),
            )
        }
        7 -> {
            val seconds = (s.left() + 999) / 1000
            Lines(
                if (s.yes("break", false)) s.tr("Erholung") else s.tr("Fokus"),
                "%02d:%02d".format(seconds / 60, seconds % 60),
                if (s.deadline() > 0) "Pause" else "Start",
            )
        }
        8 -> {
            val date =
                s.target()
                    ?: return Lines("Countdown", s.tr("Datum wählen"), s.tr("JJJJ-MM-TT HH:mm"))
            val remaining =
                Duration.between(
                    now.atZone(ZoneId.systemDefault()),
                    date.atZone(ZoneId.systemDefault()),
                )
            val days =
                java.time.temporal.ChronoUnit.DAYS.between(now.toLocalDate(), date.toLocalDate())
            Lines(
                s.opt("name").ifBlank { "Countdown" },
                when {
                    remaining.isNegative -> s.tr("Erreicht")
                    days > 0 -> "$days " + if (days == 1L) s.tr("Tag") else s.tr("Tage")
                    else -> "%02d:%02d".format(remaining.toHours(), remaining.toMinutes() % 60)
                },
                date.format(DateTimeFormatter.ofPattern(s.tr("dd.MM.yyyy") + " · HH:mm", s.locale)),
            )
        }
        9,
        16 -> reading(k, s)
        10 -> {
            val ctrl = controllers().firstOrNull()
            val data = ctrl?.metadata
            Lines(
                if (ctrl?.playbackState?.state == PlaybackState.STATE_PLAYING) s.tr("Wiedergabe")
                else s.tr("Musikplayer"),
                data?.description?.title?.toString()
                    ?: if (ctrl == null) s.tr("Keine Sitzung") else ctrl.packageName,
                data?.description?.subtitle?.toString() ?: "",
            )
        }
        11 -> {
            val battery = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val percent =
                getSystemService(BatteryManager::class.java)
                    .getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            val chargeState = battery?.getIntExtra("status", -1)
            val status =
                when (chargeState) {
                    BatteryManager.BATTERY_STATUS_CHARGING -> s.tr("Wird geladen")
                    BatteryManager.BATTERY_STATUS_FULL -> s.tr("Voll")
                    BatteryManager.BATTERY_STATUS_NOT_CHARGING -> s.tr("Laden pausiert")
                    else -> s.tr("Akkubetrieb")
                }
            Lines(
                Build.MODEL + " · " + status,
                if (percent in 0..100) "$percent %" else s.tr("Unbekannt"),
                charging = chargeState == BatteryManager.BATTERY_STATUS_CHARGING,
                progress = if (percent in 0..100) percent / 100f else null,
            )
        }
        12 -> {
            val info = ActivityManager.MemoryInfo()
            getSystemService(ActivityManager::class.java).getMemoryInfo(info)
            val stat = StatFs(filesDir.path)
            fun used(free: Long, total: Long) = ((1 - free.toDouble() / total) * 100).roundToInt()
            Lines(
                "Android " + Build.VERSION.RELEASE,
                "RAM " + used(info.availMem, info.totalMem) + " %",
                s.tr("Speicher ") +
                    used(stat.availableBytes, stat.totalBytes) +
                    " %% · %.1f GB ".format(s.locale, stat.availableBytes / 1e9) +
                    s.tr("frei"),
            )
        }
        14 -> {
            val manager = getSystemService(ConnectivityManager::class.java)
            val caps = manager.getNetworkCapabilities(manager.activeNetwork)
            val wifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
            val vpn = caps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
            val online = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
            val signal =
                if (wifi)
                    runCatching {
                            applicationContext
                                .getSystemService(WifiManager::class.java)
                                .connectionInfo
                                .rssi
                        }
                        .getOrNull()
                else null
            val type =
                when {
                    wifi -> s.tr("WLAN")
                    caps == null -> "Offline"
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> s.tr("Mobilfunk")
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
                    else -> s.tr("Netzwerk")
                }
            Lines(
                type +
                    if (online) " · Internet"
                    else if (caps != null) s.tr(" · Nicht bestätigt") else "",
                if (vpn) s.tr("VPN aktiv") else s.tr("Kein VPN erkannt"),
                if (signal != null && signal in -126..-1) "Signal $signal dBm"
                else s.tr("Signal nicht verfügbar"),
            )
        }
        else -> Lines(s.opt("group").ifBlank { s.title(k) }, "")
    }
}

fun sendTransport(session: MediaController, cmd: String) {
    val controls = session.transportControls
    when (cmd) {
        "prev" -> controls.skipToPrevious()
        "next" -> controls.skipToNext()
        "toggle" ->
            if (session.playbackState?.state == PlaybackState.STATE_PLAYING) controls.pause()
            else controls.play()
    }
}
