package de.local.blackiconpack

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.*
import androidx.work.WorkManager
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

val Context.store by preferencesDataStore("aether")

private fun Context.stored(id: Int): String? =
    runBlocking(Dispatchers.IO) {
        store.data.first()[stringPreferencesKey("widget$id")]
            ?: getSharedPreferences("widgets", 0).getString("$id", null)
    }

fun Context.hasStyle(id: Int) = stored(id) != null

fun Context.style(id: Int): Style {
    val value = stored(id)
    if (value == null && id == -3) return Style(events = allowed())
    val decoded = decode(value)
    // Before v4 only calendar and clock widgets exposed a language selector.
    val legacy =
        value != null && !org.json.JSONObject(value).has("languageVersion") && decoded.lang == 1
    val saved =
        if (legacy && (if (id < 0) -id - 1 else kind(id) ?: -1) > 4) decoded.copy(lang = -1)
        else decoded
    return if (id == -8) saved.transition("expire") else saved
}

fun Context.save(id: Int, s: Style) {
    runBlocking(Dispatchers.IO) {
        store.edit { it[stringPreferencesKey("widget$id")] = s.encode() }
    }
}

fun Context.removeStyle(id: Int) {
    WorkManager.getInstance(this).cancelUniqueWork("widget$id")
    WorkManager.getInstance(this).cancelUniqueWork("first$id")
    runBlocking(Dispatchers.IO) { store.edit { it.remove(stringPreferencesKey("widget$id")) } }
    getSharedPreferences("widgets", 0).edit().remove("$id").apply()
}

@Entity
data class Memo(
    @PrimaryKey(autoGenerate = true) val uid: Long = 0,
    val kind: Int,
    val groupName: String,
    val body: String,
    val completed: Boolean = false,
)

@Dao
interface Memos {
    @Query("SELECT * FROM Memo WHERE kind=:kind AND groupName=:name ORDER BY completed,uid DESC")
    fun watch(kind: Int, name: String): Flow<List<Memo>>

    @Query(
        "SELECT * FROM Memo WHERE kind=:kind AND groupName=:name ORDER BY completed,uid DESC LIMIT 3"
    )
    fun top(kind: Int, name: String): List<Memo>

    @Insert(onConflict = OnConflictStrategy.REPLACE) fun put(memo: Memo): Long

    @Delete fun delete(memo: Memo)
}

@Database(entities = [Memo::class], version = 1, exportSchema = false)
abstract class Notebook : RoomDatabase() {
    abstract fun memos(): Memos
}

private var book: Notebook? = null

fun Context.memos(): Memos =
    synchronized(Notebook::class.java) {
        val db =
            book
                ?: Room.databaseBuilder(applicationContext, Notebook::class.java, "notebook.db")
                    .build()
                    .also { book = it }
        db.memos()
    }

fun Context.refreshKind(k: Int) {
    manager().getAppWidgetIds(provider(k)).forEach { refresh(it, k) }
}
