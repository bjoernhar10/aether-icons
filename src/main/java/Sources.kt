package de.local.blackiconpack

import android.content.Context
import android.security.keystore.*
import android.util.Base64
import androidx.work.*
import java.net.*
import java.security.KeyStore
import java.util.concurrent.TimeUnit
import javax.crypto.*
import javax.crypto.spec.GCMParameterSpec
import kotlin.math.roundToInt
import kotlinx.coroutines.*
import org.json.JSONObject

data class Lines(
    val top: String,
    val main: String,
    val bottom: String = "",
    val progress: Float? = null,
    val charging: Boolean = false,
    val condition: Int? = null,
    val daylight: Boolean = true,
)

val remote = setOf(9, 16)

private fun Context.cache() = getSharedPreferences("readings", 0)

private fun key(): SecretKey {
    val name = "aether.github"
    val existing = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.getKey(name, null)
    if (existing != null) return existing as SecretKey
    return KeyGenerator.getInstance("AES", "AndroidKeyStore")
        .apply {
            init(
                KeyGenParameterSpec.Builder(
                        name,
                        KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                    )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .build()
            )
        }
        .generateKey()
}

fun Context.tokenSet() = cache().contains("auth")

fun Context.setToken(value: String) {
    val edit = cache().edit().clear()
    if (value.isNotBlank()) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        edit.putString(
            "auth",
            Base64.encodeToString(
                cipher.iv + cipher.doFinal(value.trim().toByteArray()),
                Base64.NO_WRAP,
            ),
        )
    }
    edit.apply()
}

private fun Context.token(): String? {
    val raw = cache().getString("auth", null) ?: return null
    val bytes = Base64.decode(raw, Base64.NO_WRAP)
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes.copyOfRange(0, 12)))
    return cipher.doFinal(bytes, 12, bytes.size - 12).decodeToString()
}

private class SourceError(val msg: String) : Exception()

private fun fetch(address: String, auth: String? = null): JSONObject {
    val url = URL(address)
    if (url.userInfo != null || url.protocol != "https")
        throw SourceError("HTTPS-Adresse erforderlich")
    val connection = url.openConnection() as HttpURLConnection
    try {
        connection.instanceFollowRedirects = false
        connection.connectTimeout = 6000
        connection.readTimeout = 8000
        connection.setRequestProperty("User-Agent", "Aether-Android")
        if (auth != null && url.host == "api.github.com")
            connection.setRequestProperty("Authorization", "Bearer $auth")
        val status = connection.responseCode
        if (status !in 200..299) throw SourceError("HTTP $status")
        val data =
            connection.inputStream.bufferedReader().use { r ->
                val buf = CharArray(4096)
                val out = StringBuilder()
                while (out.length < 1000000) {
                    val n = r.read(buf)
                    if (n < 0) break
                    out.append(buf, 0, n)
                }
                out.toString()
            }
        return JSONObject(data)
    } finally {
        connection.disconnect()
    }
}

private fun weatherCode(code: Int) =
    when (code) {
        0 -> "Klar"
        1 -> "Heiter"
        2 -> "Teilweise bewölkt"
        3 -> "Bedeckt"
        45,
        48 -> "Nebel"
        in 51..57 -> "Nieselregen"
        in 61..67 -> "Regen"
        in 71..77 -> "Schnee"
        in 80..82 -> "Schauer"
        85,
        86 -> "Schneeschauer"
        in 95..99 -> "Gewitter"
        else -> "Wettercode $code"
    }

private fun weather(city: String): Lines {
    val coords = city.split(',').map { it.trim().toDoubleOrNull() }
    val place =
        if (coords.size == 2 && coords.all { it != null })
            JSONObject().put("latitude", coords[0]).put("longitude", coords[1]).put("name", city)
        else
            fetch(
                    "https://geocoding-api.open-meteo.com/v1/search?name=" +
                        URLEncoder.encode(city, "UTF-8") +
                        "&count=1&language=de"
                )
                .optJSONArray("results")
                ?.optJSONObject(0) ?: throw SourceError("Ort nicht gefunden")
    val json =
        fetch(
            "https://api.open-meteo.com/v1/forecast?latitude=" +
                place.getDouble("latitude") +
                "&longitude=" +
                place.getDouble("longitude") +
                "&current=temperature_2m,weather_code,is_day&daily=temperature_2m_max,temperature_2m_min&timezone=auto&forecast_days=2"
        )
    val now = json.getJSONObject("current")
    val daily = json.getJSONObject("daily")
    fun temp(key: String, i: Int) =
        daily.getJSONArray("temperature_2m_$key").getDouble(i).roundToInt().toString() + "°"
    return Lines(
        place.getString("name") + " · " + weatherCode(now.getInt("weather_code")),
        now.getDouble("temperature_2m").roundToInt().toString() + "°",
        "H: " +
            temp("max", 0) +
            " · T: " +
            temp("min", 0) +
            "  |  Morgen " +
            temp("max", 1) +
            " / " +
            temp("min", 1),
        condition = now.getInt("weather_code"),
        daylight = now.getInt("is_day") == 1,
    )
}

private fun Context.github(repo: String, authenticated: Boolean): Lines {
    if (
        !repo.matches(Regex("[A-Za-z0-9_-]+/[A-Za-z0-9_.-]+")) ||
            repo.substringAfter('/') in listOf(".", "..")
    )
        throw SourceError("Format owner/repo")
    val auth = if (authenticated) token() ?: throw SourceError("Token fehlt") else null
    val meta = fetch("https://api.github.com/repos/$repo", auth)
    val prs =
        if (meta.getInt("open_issues_count") == 0) 0
        else
            fetch(
                    "https://api.github.com/search/issues?q=repo:$repo+is:pr+is:open&per_page=1",
                    auth,
                )
                .getInt("total_count")
    return Lines(
        repo,
        "" + meta.getInt("stargazers_count") + " Stars",
        "" +
            (meta.getInt("open_issues_count") - prs).coerceAtLeast(0) +
            " Issues · $prs Pull Requests",
    )
}

// Keep the v3.0 cache keys for weather and GitHub.
private fun sourceKey(k: Int, s: Style) =
    listOf(k, "", s.opt("source"), "", "", "", s.yes("auth", false)).joinToString("|")

fun Context.reading(k: Int, s: Style): Lines {
    val value =
        cache().getString(sourceKey(k, s), null)
            ?: return Lines(
                s.title(k),
                if (s.opt("source").isBlank()) s.tr("Quelle wählen") else s.tr("Aktualisieren"),
                s.tr("Zum Einrichten antippen"),
            )
    val j = JSONObject(value)
    val bottom =
        s.tr(j.getString("detail")).replace("Morgen", s.tr("Morgen")).replace("T: ", s.tr("T: "))
    val time = j.optLong("at", 0L)
    val age = System.currentTimeMillis() - time
    val stale = age > s.num("interval", 30) * 120000L
    return Lines(
        (if (stale) s.tr("Veraltet · ") else "") +
            (if (k == 9) s.weatherTitle(j.getString("title")) else j.getString("title")),
        s.tr(j.getString("value")),
        if (k == 9 && !s.yes("forecast")) bottom.substringBefore("  |") else bottom,
        condition = j.optInt("condition", -1).takeIf { it >= 0 },
        daylight = j.optBoolean("daylight", true),
    )
}

fun Context.download(k: Int, s: Style): Lines {
    val input = s.opt("source").trim()
    if (input.isEmpty()) return reading(k, s)
    val line =
        try {
            when (k) {
                9 -> weather(input)
                16 -> github(input, s.yes("auth", false))
                else -> error("Unbekannte Datenquelle")
            }
        } catch (e: Exception) {
            Lines(
                titles.getValue(k),
                when (e) {
                    is SourceError -> e.msg
                    is SocketTimeoutException -> "Zeitüberschreitung"
                    is UnknownHostException -> "Host nicht gefunden"
                    is org.json.JSONException -> "Datenformat unbekannt"
                    else -> "Nicht erreichbar"
                },
                "Quelle und Verbindung prüfen",
            )
        }
    cache()
        .edit()
        .putString(
            sourceKey(k, s),
            JSONObject()
                .put("condition", line.condition)
                .put("daylight", line.daylight)
                .put("title", line.top)
                .put("value", line.main)
                .put("detail", line.bottom)
                .put("at", System.currentTimeMillis())
                .toString(),
        )
        .apply()
    return reading(k, s)
}

fun Context.schedule(id: Int, k: Int) {
    if (id <= 0) return
    val wm = WorkManager.getInstance(this)
    val s = style(id)
    if (k == 7 || k == 8) timerAlarm(id, s, k)
    val unique = "widget$id"
    if (k !in remote && k !in listOf(8, 11, 12, 14)) return
    val data = workDataOf("id" to id)
    val constraint =
        Constraints.Builder()
            .apply { if (k in remote) setRequiredNetworkType(NetworkType.CONNECTED) }
            .build()
    if (k in remote && s.opt("source").isNotBlank())
        wm.enqueueUniqueWork(
            "first$id",
            ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<Sync>().setInputData(data).setConstraints(constraint).build(),
        )
    val minutes = s.num("interval", 30)
    if (minutes < 15) {
        wm.cancelUniqueWork(unique)
        return
    }
    val req =
        PeriodicWorkRequestBuilder<Sync>(minutes.toLong(), TimeUnit.MINUTES)
            .setInitialDelay(minutes.toLong(), TimeUnit.MINUTES)
            .setConstraints(constraint)
            .setInputData(data)
            .build()
    wm.enqueueUniquePeriodicWork(unique, ExistingPeriodicWorkPolicy.UPDATE, req)
}

class Sync(c: Context, p: WorkerParameters) : CoroutineWorker(c, p) {
    override suspend fun doWork() =
        withContext(Dispatchers.IO) {
            val id = inputData.getInt("id", -1)
            val c = applicationContext
            val k = c.kind(id) ?: return@withContext Result.success()
            if (k in remote) c.download(k, c.style(id))
            if (c.kind(id) == k) c.refresh(id, k)
            Result.success()
        }
}
