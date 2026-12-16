package de.local.blackiconpack

import android.accessibilityservice.*
import android.content.*
import android.view.*
import android.view.accessibility.*

fun Context.keyAccess() =
    getSystemService(AccessibilityManager::class.java)
        .getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
        .any {
            it.resolveInfo.serviceInfo.packageName == packageName &&
                it.resolveInfo.serviceInfo.name == DockKeys::class.java.name
        }

// Only track the Amazon keyboard's left Meta press. Other keys cancel a tap.
class AmazonDockTap {
    private var held: Int? = null
    private var tap = false

    enum class Result {
        PASS,
        CONSUME,
        TOGGLE,
    }

    fun clear() {
        held = null
        tap = false
    }

    fun accept(e: KeyEvent, amazon: Boolean): Result {
        if (e.keyCode != KeyEvent.KEYCODE_META_LEFT || e.scanCode != 125) {
            if (e.action == KeyEvent.ACTION_DOWN) tap = false
            return Result.PASS
        }
        if (e.action == KeyEvent.ACTION_DOWN) {
            if (e.repeatCount == 0) {
                clear()
                if (
                    !amazon ||
                        e.modifiers and
                            (KeyEvent.META_META_ON or KeyEvent.META_META_LEFT_ON).inv() != 0
                )
                    return Result.PASS
                held = e.deviceId
                tap = true
            } else tap = false
            return if (held == e.deviceId) Result.CONSUME else Result.PASS
        }
        if (e.action != KeyEvent.ACTION_UP || held != e.deviceId) return Result.PASS
        val toggle = tap && !e.isCanceled && e.eventTime - e.downTime in 0..700
        clear()
        return if (toggle) Result.TOGGLE else Result.CONSUME
    }
}

class DockKeys : AccessibilityService() {
    private val amazonTap = AmazonDockTap()
    private val listener =
        SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> syncFilter() }

    private fun syncFilter() {
        val d = DockConfig(this)
        val info = serviceInfo ?: return
        val flag = AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS
        val wanted =
            if ((d.b("keys") || d.b("amazonMeta")) && d.enabled()) info.flags or flag
            else info.flags and flag.inv()
        if (info.flags != wanted) {
            info.flags = wanted
            serviceInfo = info
        }
    }

    override fun onServiceConnected() {
        dockPrefs().registerOnSharedPreferenceChangeListener(listener)
        syncFilter()
    }

    override fun onDestroy() {
        dockPrefs().unregisterOnSharedPreferenceChangeListener(listener)
        super.onDestroy()
    }

    override fun onAccessibilityEvent(e: AccessibilityEvent?) {}

    override fun onInterrupt() {}

    override fun onKeyEvent(e: KeyEvent): Boolean {
        val d = DockConfig(this)
        if (
            !d.enabled() ||
                getSystemService(android.app.KeyguardManager::class.java).isKeyguardLocked
        ) {
            amazonTap.clear()
            return false
        }
        if (d.b("amazonMeta")) {
            val amazon =
                e.keyCode == KeyEvent.KEYCODE_META_LEFT &&
                    e.device?.let { it.vendorId == 0x1949 && it.productId == 0x0438 } == true
            when (amazonTap.accept(e, amazon)) {
                AmazonDockTap.Result.TOGGLE -> {
                    commandDock(DOCK_KEY)
                    return true
                }
                AmazonDockTap.Result.CONSUME -> return true
                AmazonDockTap.Result.PASS -> Unit
            }
        } else amazonTap.clear()
        if (!d.matches(e)) return false
        if (e.action == KeyEvent.ACTION_DOWN && e.repeatCount == 0) {
            val special =
                d.n("scan") > 0 && e.scanCode == d.n("scan") && e.keyCode == d.n("special")
            commandDock(if (special) DOCK_KEY else "toggle")
        }
        return true
    }
}

class DockShortcut : android.app.Activity() {
    override fun onCreate(state: android.os.Bundle?) {
        super.onCreate(state)
        if (DockConfig(this).enabled()) commandDock("toggle")
        else startActivity(Intent(this, Main::class.java).putExtra("dock", true))
        finish()
    }
}

class DockTile : android.service.quicksettings.TileService() {
    override fun onStartListening() {
        super.onStartListening()
        qsTile?.apply {
            state =
                if (DockConfig(this@DockTile).enabled())
                    android.service.quicksettings.Tile.STATE_ACTIVE
                else android.service.quicksettings.Tile.STATE_INACTIVE
            updateTile()
        }
    }

    override fun onClick() {
        if (isLocked) return
        val intent = Intent(this, DockShortcut::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (android.os.Build.VERSION.SDK_INT >= 34)
            startActivityAndCollapse(
                android.app.PendingIntent.getActivity(
                    this,
                    27,
                    intent,
                    android.app.PendingIntent.FLAG_IMMUTABLE,
                )
            )
        else startActivityAndCollapse(intent)
    }
}
