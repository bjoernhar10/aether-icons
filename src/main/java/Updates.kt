package de.local.blackiconpack

import android.content.*
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import androidx.datastore.preferences.core.*
import androidx.work.*
import java.io.*
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject

class UpdateProvider : FileProvider()

private const val REPO = "bjoernhar10/aether-icons"
private const val RELEASE_API = "https://api.github.com/repos/$REPO/releases/latest"
private const val CHECK_NAME = "aether.release.check"
private const val HALF_DAY = 12L * 60 * 60 * 1000
private val automatic = booleanPreferencesKey("auto_updates")
private val latest = stringPreferencesKey("release_metadata")
private val checked = longPreferencesKey("release_checked")
private val checkLock = Mutex()
private val downloadLock = Mutex()

data class Release(val version: String, val bytes: Long, val digest: String) {
    val url
        get() = "https://github.com/$REPO/releases/download/v$version/Aether-$version.apk"

    fun encode() =
        JSONObject().put("version", version).put("bytes", bytes).put("digest", digest).toString()
}

private val semver = Regex("""[0-9]{1,6}\.[0-9]{1,6}(\.[0-9]{1,6})?""")

fun isNewer(candidate: String, current: String): Boolean {
    if (!semver.matches(candidate) || !semver.matches(current)) return false
    val a = candidate.split('.').map(String::toInt)
    val b = current.split('.').map(String::toInt)
    for (i in 0..2) {
        val diff = (a.getOrNull(i) ?: 0) - (b.getOrNull(i) ?: 0)
        if (diff != 0) return diff > 0
    }
    return false
}

fun parseRelease(json: JSONObject): Release {
    require(!json.getBoolean("draft") && !json.getBoolean("prerelease"))
    val tag = json.getString("tag_name")
    val version = tag.removePrefix("v")
    require(tag == "v$version" && semver.matches(version))
    val assets = json.getJSONArray("assets")
    val apk =
        (0 until assets.length())
            .map { assets.getJSONObject(it) }
            .single { it.getString("name") == "Aether-$version.apk" }
    val result = Release(version, apk.getLong("size"), apk.getString("digest"))
    require(apk.getString("browser_download_url") == result.url && result.bytes in 1..100_000_000L)
    require(Regex("sha256:[0-9a-f]{64}").matches(result.digest))
    return result
}

private fun <T> readUrl(address: String, block: (InputStream) -> T): T {
    var url = URL(address)
    repeat(4) {
        require(
            url.protocol == "https" &&
                url.userInfo == null &&
                url.port in listOf(-1, 443) &&
                url.host in
                    setOf(
                        "api.github.com",
                        "github.com",
                        "release-assets.githubusercontent.com",
                        "objects.githubusercontent.com",
                    )
        )
        val conn = url.openConnection() as HttpsURLConnection
        try {
            conn.instanceFollowRedirects = false
            conn.connectTimeout = 10000
            conn.readTimeout = 25000
            conn.useCaches = false
            conn.setRequestProperty("User-Agent", "Aether-Android-Updates")
            when (val code = conn.responseCode) {
                200 -> return conn.inputStream.buffered().use(block)
                301,
                302,
                303,
                307,
                308 -> url = URL(url, requireNotNull(conn.getHeaderField("Location")))
                else -> throw IOException("HTTP $code")
            }
        } finally {
            conn.disconnect()
        }
    }
    throw IOException("Redirect limit")
}

fun githubRelease(): Release =
    readUrl(RELEASE_API) { stream ->
        val data = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        while (true) {
            val n = stream.read(buf)
            if (n < 0) break
            require(data.size() + n < 1024 * 1024)
            data.write(buf, 0, n)
        }
        parseRelease(JSONObject(data.toString("UTF-8")))
    }

private fun String.release(): Release? =
    runCatching {
            val obj = JSONObject(this)
            Release(obj.getString("version"), obj.getLong("bytes"), obj.getString("digest"))
        }
        .getOrNull()

suspend fun Context.checkRelease(manual: Boolean = false) =
    withContext(Dispatchers.IO) {
        checkLock.withLock {
            val prefs = store.data.first()
            if (
                !manual &&
                    (prefs[automatic] == false ||
                        System.currentTimeMillis() - (prefs[checked] ?: 0) in 0 until HALF_DAY)
            )
                return@withLock
            val release = githubRelease()
            store.edit {
                it[latest] = release.encode()
                it[checked] = System.currentTimeMillis()
            }
        }
    }

private fun Context.scheduleChecks(enabled: Boolean) {
    val work = WorkManager.getInstance(this)
    if (!enabled) {
        work.cancelUniqueWork(CHECK_NAME)
        return
    }
    val request =
        PeriodicWorkRequestBuilder<ReleaseCheck>(12, TimeUnit.HOURS)
            .setConstraints(
                Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
            )
            .setInitialDelay(12, TimeUnit.HOURS)
            .build()
    work.enqueueUniquePeriodicWork(CHECK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
}

class ReleaseCheck(c: Context, p: WorkerParameters) : CoroutineWorker(c, p) {
    override suspend fun doWork(): Result =
        try {
            applicationContext.checkRelease()
            Result.success()
        } catch (e: IOException) {
            if (runAttemptCount < 3) Result.retry() else Result.failure()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure()
        }
}

@Suppress("DEPRECATION")
private fun PackageInfo.signers() =
    if (Build.VERSION.SDK_INT >= 28) signingInfo?.apkContentsSigners?.toSet().orEmpty()
    else signatures?.toSet().orEmpty()

@Suppress("DEPRECATION")
fun Context.verifyPackage(file: File, release: Release): PackageInfo {
    val flags =
        if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES
        else PackageManager.GET_SIGNATURES
    val apk = requireNotNull(packageManager.getPackageArchiveInfo(file.absolutePath, flags))
    val local = packageManager.getPackageInfo(packageName, flags)
    require(apk.packageName == packageName && apk.versionName == release.version)
    val installedSigners = local.signers()
    require(installedSigners.isNotEmpty() && apk.signers() == installedSigners)
    return apk
}

fun Context.isUpgrade(apk: PackageInfo): Boolean {
    val local = packageManager.getPackageInfo(packageName, 0)
    return isNewer(apk.versionName.orEmpty(), local.versionName.orEmpty()) &&
        PackageInfoCompat.getLongVersionCode(apk) > PackageInfoCompat.getLongVersionCode(local)
}

suspend fun Context.downloadRelease(release: Release, progress: (Int) -> Unit = {}): File =
    withContext(Dispatchers.IO) {
        downloadLock.withLock {
            require(semver.matches(release.version) && release.bytes in 1..100_000_000L)
            val dir = File(cacheDir, "updates").apply { mkdirs() }
            val out = File.createTempFile("verified-", ".apk", dir)
            try {
                val sha = MessageDigest.getInstance("SHA-256")
                var count = 0L
                var last = -1
                val task = currentCoroutineContext()
                readUrl(release.url) { stream ->
                    out.outputStream().buffered().use { dest ->
                        val buf = ByteArray(32768)
                        while (true) {
                            task.ensureActive()
                            val n = stream.read(buf)
                            if (n < 0) break
                            count += n
                            require(count <= release.bytes)
                            dest.write(buf, 0, n)
                            sha.update(buf, 0, n)
                            val pct = (100 * count / release.bytes).toInt()
                            if (pct != last) {
                                last = pct
                                progress(pct)
                            }
                        }
                    }
                }
                val digest = sha.digest().joinToString("") { "%02x".format(it) }
                require(count == release.bytes && "sha256:$digest" == release.digest)
                verifyPackage(out, release)
                dir.listFiles()
                    ?.filter {
                        it != out && it.lastModified() < System.currentTimeMillis() - 86400000L
                    }
                    ?.forEach { it.delete() }
                out
            } catch (e: Exception) {
                out.delete()
                throw e
            }
        }
    }

fun Context.installIntent(file: File): Intent {
    val uri = FileProvider.getUriForFile(this, "$packageName.updates", file)
    return Intent(Intent.ACTION_VIEW)
        .setDataAndType(uri, "application/vnd.android.package-archive")
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
}

@Composable
fun UpdateBanner(resume: Int, show: Boolean, open: () -> Unit) {
    val c = LocalContext.current
    val prefs by c.store.data.collectAsState(initial = emptyPreferences())
    val current = remember {
        c.packageManager.getPackageInfo(c.packageName, 0).versionName.orEmpty()
    }
    LaunchedEffect(resume) {
        val enabled = c.store.data.first()[automatic] != false
        c.scheduleChecks(enabled)
        if (enabled) runCatching { c.checkRelease() }
    }
    val release = prefs[latest]?.release()
    if (show && release != null && isNewer(release.version, current)) {
        TextButton(open, Modifier.fillMaxWidth()) {
            Text("Aether ${release.version} verfügbar  →  Update ansehen")
        }
    }
}

@Composable
fun UpdatePanel(resume: Int) {
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs by c.store.data.collectAsState(initial = emptyPreferences())
    val current = remember {
        c.packageManager.getPackageInfo(c.packageName, 0).versionName.orEmpty()
    }
    val release = prefs[latest]?.release()
    val enabled = prefs[automatic] != false
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var percent by remember { mutableIntStateOf(-1) }
    var ready by remember(release) { mutableStateOf<File?>(null) }
    val permitted = remember(resume) { c.packageManager.canRequestPackageInstalls() }
    Title("App-Updates", 20)
    Setting("Automatisch nach Updates suchen", enabled) { value ->
        scope.launch {
            c.store.edit { it[automatic] = value }
            c.scheduleChecks(value)
            if (value) runCatching { c.checkRelease() }
        }
    }
    Text(
        "Aether prüft stabile GitHub-Releases etwa alle 12 Stunden. Download und Installation startest du selbst.",
        color = gray,
    )
    val stamp = prefs[checked]
    if (stamp != null)
        Text(
            "Letzte Prüfung · " +
                java.text.DateFormat.getDateTimeInstance(3, 3).format(java.util.Date(stamp)),
            color = gray,
        )
    OutlinedButton(
        {
            scope.launch {
                busy = true
                message = "Prüfe Releases …"
                try {
                    c.checkRelease(true)
                    val info = c.store.data.first()[latest]?.release()
                    message =
                        if (info != null && isNewer(info.version, current)) ""
                        else "Du verwendest die aktuelle Version."
                } catch (e: Exception) {
                    message = "Prüfung fehlgeschlagen. Bitte später erneut versuchen."
                } finally {
                    busy = false
                }
            }
        },
        enabled = !busy,
    ) {
        Text("Jetzt prüfen")
    }
    if (release != null && isNewer(release.version, current)) {
        Text("Aether ${release.version} verfügbar · %.1f MB".format(release.bytes / 1e6))
        TextButton({
            runCatching {
                    c.startActivity(
                        Intent(
                            Intent.ACTION_VIEW,
                            Uri.parse("https://github.com/$REPO/releases/tag/v${release.version}"),
                        )
                    )
                }
                .onFailure { c.note("Kein Browser verfügbar") }
        }) {
            Text("Änderungen ansehen")
        }
        val file = ready
        if (file == null) {
            Button(
                {
                    scope.launch {
                        busy = true
                        percent = 0
                        message = ""
                        try {
                            val apk = c.downloadRelease(release) { percent = it }
                            require(
                                withContext(Dispatchers.IO) {
                                    c.isUpgrade(c.verifyPackage(apk, release))
                                }
                            )
                            ready = apk
                        } catch (e: Exception) {
                            message =
                                "Download oder Prüfung fehlgeschlagen. Es wurde nichts installiert."
                        } finally {
                            busy = false
                            percent = -1
                        }
                    }
                },
                enabled = !busy,
            ) {
                Text(if (percent >= 0) "Download · $percent %" else "Update herunterladen")
            }
        } else if (!permitted) {
            Text(
                "Die APK wurde geprüft. Android benötigt deine Freigabe für Installationen aus Aether. Kehre danach hierher zurück."
            )
            Button({
                runCatching {
                        c.startActivity(
                            Intent(
                                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                Uri.parse("package:${c.packageName}"),
                            )
                        )
                    }
                    .onFailure { c.note("Installationen aus dieser Quelle sind gesperrt.") }
            }) {
                Text("Android-Freigabe öffnen")
            }
        } else {
            Button(
                {
                    scope.launch {
                        busy = true
                        try {
                            require(
                                withContext(Dispatchers.IO) {
                                    c.isUpgrade(c.verifyPackage(file, release))
                                }
                            )
                            c.startActivity(c.installIntent(file))
                        } catch (e: Exception) {
                            ready = null
                            message = "Installation konnte nicht gestartet werden."
                        } finally {
                            busy = false
                        }
                    }
                },
                enabled = !busy,
            ) {
                Text("Update installieren")
            }
        }
    }
    if (message.isNotEmpty()) Text(message, color = gray)
}
