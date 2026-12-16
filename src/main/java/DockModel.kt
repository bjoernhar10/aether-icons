package de.local.blackiconpack

import android.app.*
import android.app.usage.*
import android.content.*
import android.os.Process
import android.provider.Settings
import android.view.KeyEvent

fun Context.dockPrefs() = getSharedPreferences("dock", 0)

class DockConfig(val c: Context, private val data: Map<String, *> = c.dockPrefs().all) {
    val prefs = c.dockPrefs()

    fun n(key: String, default: Int = 0) = data[key] as? Int ?: default

    fun b(key: String, default: Boolean = false) = data[key] as? Boolean ?: default

    fun list(key: String) = (data[key] as? String).orEmpty().split('|').filter { it.isNotBlank() }

    val pins = list("pins")
    val thickness
        get() =
            n("size", 48) +
                n("gap", 8) +
                2 * n("pad", 8) +
                (if (b("names")) if (vertical) 14 else 22 else 0) +
                2

    val vertical = n("edge") >= 2
    val german = Language.locale(n("language")).language == "de"

    fun t(key: String) = LanguageText.lookup(key, german)

    fun save(key: String, value: Any) {
        val e = prefs.edit()
        when (value) {
            is Int -> e.putInt(key, value)
            is Boolean -> e.putBoolean(key, value)
            is List<*> -> e.putString(key, value.joinToString("|"))
            else -> error(key)
        }
        e.apply()
    }

    fun enabled() = b("enabled") && Settings.canDrawOverlays(c)

    fun matches(e: KeyEvent) =
        b("keys") &&
            ((n("scan") > 0 &&
                e.scanCode == n("scan") &&
                e.keyCode == n("special") &&
                e.hasNoModifiers()) ||
                e.keyCode == n("key", KeyEvent.KEYCODE_D) &&
                    e.hasModifiers(n("mods", KeyEvent.META_ALT_ON or KeyEvent.META_CTRL_ON)))

    fun recent(apps: List<Logo>): List<Logo> {
        if (!b("recent") || !c.usageAllowed()) return emptyList()
        val now = System.currentTimeMillis()
        val byPackage = apps.associateBy { it.component.substringBefore('/') }
        return runCatching {
                c.getSystemService(UsageStatsManager::class.java)
                    .queryAndAggregateUsageStats(now - 86400000L, now)
                    .values
                    .sortedByDescending { it.lastTimeUsed }
                    .filter { it.lastTimeUsed > now - 86400000 }
                    .mapNotNull { byPackage[it.packageName] }
                    .filter { it.component !in pins }
                    .take(4)
            }
            .getOrDefault(emptyList())
    }
}

fun Context.usageAllowed() =
    getSystemService(AppOpsManager::class.java)
        .checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), packageName) ==
        AppOpsManager.MODE_ALLOWED

fun Context.dockApps(): List<Logo> {
    val map = logos().associateBy { it.component }
    return packageManager
        .queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
        .map {
            val component =
                ComponentName(it.activityInfo.packageName, it.activityInfo.name).flattenToString()
            Logo(component, it.loadLabel(packageManager).toString(), map[component]?.id ?: 0)
        }
        .distinctBy { it.component }
        .sortedBy { it.name.lowercase() }
}

fun Context.openDockApp(app: Logo): Boolean =
    runCatching {
            startActivity(
                Intent.makeMainActivity(ComponentName.unflattenFromString(app.component)!!)
                    .addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
                    )
            )
            true
        }
        .getOrElse {
            note(DockConfig(this).t("App nicht verfügbar"))
            false
        }

fun Context.commandDock(action: String) {
    if (!DockConfig(this).enabled()) {
        stopService(Intent(this, DockService::class.java))
        return
    }
    runCatching { startForegroundService(Intent(this, DockService::class.java).setAction(action)) }
        .onFailure {
            dockPrefs().edit().putBoolean("enabled", false).apply()
            note(DockConfig(this).t("Dock in Aether erneut starten"))
        }
}

class DockBoot : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val d = DockConfig(c)
        if (i.action == Intent.ACTION_BOOT_COMPLETED && !d.b("boot")) d.save("enabled", false)
        else if (d.enabled()) c.commandDock("refresh")
    }
}

fun Context.homeActivity(): ComponentName? {
    val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
    val a =
        packageManager
            .resolveActivity(home, android.content.pm.PackageManager.MATCH_DEFAULT_ONLY)
            ?.activityInfo ?: return null
    if (a.packageName == "android") return null
    return ComponentName(a.packageName, a.targetActivity ?: a.name)
}

fun DockConfig.restingWindow(atHome: Boolean): String =
    when {
        b("homeOnly") -> if (atHome) "bar" else "hidden"
        n("mode", 1) == 0 -> "bar"
        n("trigger") != 2 -> "handle"
        else -> "hidden"
    }
