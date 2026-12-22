package org.openpianotiles

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import org.openpianotiles.core.Chart
import org.openpianotiles.core.Difficulty
import org.openpianotiles.core.MIN_SCROLL
import org.openpianotiles.core.Pulse
import org.openpianotiles.core.makeChart
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.UUID

@Entity(indices = [Index(value = ["fingerprint"], unique = true)])
data class Song(
    @PrimaryKey val id: String, val title: String, val artist: String, val cover: Int,
    val fingerprint: String, val best: Int = 0, val added: Long = 0
)
@Entity
data class Album(@PrimaryKey val id: Int, val title: String, val cover: Int)
@Entity(primaryKeys = ["album", "song"])
data class Slot(val album: Int, val song: String, val position: Long)
data class Shelf(val album: Album, val songs: List<Song>)
data class Library(val songs: List<Song> = emptyList(), val shelves: List<Shelf> = emptyList())

@Dao
interface MusicDao {
    @Query("SELECT EXISTS(SELECT 1 FROM Album WHERE id = -1)")
    suspend fun seeded(): Boolean
    @Query("SELECT * FROM Song ORDER BY added DESC, CASE WHEN cover >= 9 THEN -1 WHEN cover = 0 THEN 9 ELSE cover END, id")
    fun songs(): Flow<List<Song>>
    @Query("SELECT * FROM Album ORDER BY CASE WHEN id = 4 THEN -5 ELSE id END")
    fun albums(): Flow<List<Album>>
    @Query("SELECT * FROM Slot ORDER BY position")
    fun slots(): Flow<List<Slot>>
    @Query("SELECT * FROM Song WHERE fingerprint = :fingerprint LIMIT 1")
    suspend fun find(fingerprint: String): Song?
    @Query("UPDATE Song SET best = :stars WHERE id = :id AND best < :stars")
    suspend fun award(id: String, stars: Int)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun add(song: Song)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun addAlbum(album: Album)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun link(slot: Slot)
}

@Database(entities = [Song::class, Album::class, Slot::class], version = 1, exportSchema = false)
abstract class MusicDb : RoomDatabase() { abstract fun dao(): MusicDao }

private fun fingerprint(data: ByteArray) =
    MessageDigest.getInstance("SHA-256").digest(data).joinToString("") { "%02x".format(it) }

class Repository(private val context: Context) {
    private val db = Room.databaseBuilder(context, MusicDb::class.java, "music.db").build()
    // A missing entry is an ordinary MIDI. An empty entry is a known
    // transcription whose pulse could not be estimated reliably.
    private val beats by lazy {
        context.assets.open("echoes/beats.tsv").bufferedReader().useLines { rows ->
            rows.associate { line ->
                val fields = line.split('\t')
                fields.first() to fields.drop(2).map {
                    val (start, bpm, phase, weight) = it.split(',')
                    Pulse(start.toInt(), bpm.toDouble(), phase.toInt(), weight.toDouble())
                }
            }
        }
    }
    val dao = db.dao()
    val library = combine(dao.songs(), dao.albums(), dao.slots()) { songs, albums, slots ->
        val byId = songs.associateBy { it.id }
        val shelves = albums.map { a ->
            Shelf(a, slots.filter { it.album == a.id }.mapNotNull { byId[it.song] })
        }
        Library(songs, shelves.filter { it.songs.isNotEmpty() })
    }

    suspend fun seed() {
        seedOriginals()
        // Also run on upgrades. A previously imported identical MIDI keeps its ID and stars.
        val fp = fingerprint(context.assets.open("songs/canon.mid").use { it.readBytes() })
        db.withTransaction {
            val canon = dao.find(fp) ?: Song("canon", "卡农 · 变奏", "帕赫贝尔 · 双手钢琴", 0, fp)
                .also { dao.add(it) }
            dao.link(Slot(2, canon.id, -1))
        }
    }

    private suspend fun seedOriginals() {
        // The last album and all built-ins are inserted in the same transaction.
        if (dao.seeded()) return
        val titles = listOf("卡农", "致爱丽丝", "月光奏鸣曲", "小星星", "绿袖子", "欢乐颂", "樱花", "蓝色多瑙河")
        val artists = listOf("帕赫贝尔", "贝多芬", "贝多芬", "法国民谣", "英国民谣", "贝多芬", "日本民谣", "小约翰·施特劳斯")
        val albums = listOf("贝多芬精选" to listOf(1, 2, 5), "世界民谣" to listOf(6, 3, 4),
            "古典时光" to listOf(0, 7, 2, 5), "晚安钢琴" to listOf(3, 4, 0))
        val echoes = listOf("你的名字。", "天气之子", "RADWIMPS", "新海诚作品集")
        val films = mapOf("君の名は。" to "你的名字。", "天気の子" to "天气之子",
            "すずめの戸締り" to "铃芽之旅", "言の葉の庭" to "言叶之庭", "秒速５センチメートル" to "秒速五厘米")
        val tracks = context.assets.open("echoes/index.tsv").bufferedReader().useLines { lines ->
            lines.map { it.split('\t') }.toList()
        }
        db.withTransaction {
            for (i in titles.indices) {
                val data = context.assets.open("songs/$i.mid").use { it.readBytes() }
                dao.add(Song("classic$i", titles[i], artists[i], i, fingerprint(data)))
            }
            albums.forEachIndexed { id, (title, ids) ->
                dao.addAlbum(Album(id, title, ids.first()))
                ids.forEachIndexed { order, i -> dao.link(Slot(id, "classic$i", order.toLong())) }
            }
            dao.addAlbum(Album(4, "本地导入", 8))
            echoes.forEachIndexed { i,name -> dao.addAlbum(Album(i-4,name,i+9)) }
            for ((album,number,fp,title,work) in tracks) {
                val i = album.toInt()
                val film = films[work] ?: echoes[i]
                val edition = when (i) {
                    2 -> "RADWIMPS"
                    3 -> "精选 $number"
                    else -> "Piano Echoes"
                }
                // An earlier private import of the exact take keeps both its ID and its stars.
                val song = dao.find(fp) ?: Song("echo_${i}_$number",title,"$film · $edition",i+9,fp)
                    .also { dao.add(it) }
                dao.link(Slot(i-4,song.id,number.toLong()))
            }
        }
    }

    private fun file(id: String) = File(context.filesDir, "$id.mid")
    fun load(song: Song, settings: Settings): Chart {
        val data = when {
            song.id == "canon" -> context.assets.open("songs/canon.mid").use { it.readBytes() }
            song.id.startsWith("echo_") -> context.assets.open("echoes/${song.fingerprint}.mid").use { it.readBytes() }
            song.id.startsWith("classic") -> context.assets.open("songs/${song.cover}.mid").use { it.readBytes() }
            else -> file(song.id).readBytes()
        }
        return makeChart(data,settings.assist,beats[song.fingerprint],settings.difficulty,settings.alignBeats)
    }

    suspend fun importSong(uri: Uri, settings: Settings): Pair<Song, Chart> {
        val resolver = context.contentResolver
        val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }
        val title = name?.substringBeforeLast('.')?.trim()?.take(120).orEmpty().ifBlank { "MIDI" }
        val data = resolver.openInputStream(uri)?.use { input ->
            val result = ByteArrayOutputStream()
            val buf = ByteArray(16384)
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                require(result.size() + n <= 8 * 1024 * 1024) { "MIDI 文件超过 8 MB，请分段导入" }
                result.write(buf, 0, n)
            }
            result.toByteArray()
        } ?: error("无法读取所选文件")
        val fp = fingerprint(data)
        val chart = makeChart(data,settings.assist,beats[fp],settings.difficulty,settings.alignBeats)
        dao.find(fp)?.let { return it to chart }
        val id = UUID.randomUUID().toString()
        val song = Song(id, title, "本地 MIDI", 8, fp, added = System.currentTimeMillis())
        try {
            file(id).writeBytes(data)
            db.withTransaction {
                dao.add(song)
                dao.link(Slot(4, id, -song.added))
            }
        } catch (e: Exception) {
            file(id).delete()
            throw e
        }
        return song to chart
    }
}

val speeds = listOf(.5f, .75f, 1f, 1.25f, 1.5f, 2f)
val scrollSpeeds = listOf(MIN_SCROLL, .9f, 1f, 1.1f, 1.25f)
data class Settings(val scene: Int = 0, val mode: Int = 0, val volume: Int = 65,
                    val speed: Int = 2, val effects: Boolean = true, val resonance: Int = 1,
                    val assist: Boolean = true, val haptics: Boolean = true, val scroll: Int = 2,
                    val difficulty: Difficulty = Difficulty.STANDARD, val alignBeats: Boolean = true)
private val Context.prefs by preferencesDataStore("settings")
class Preferences(context: Context) {
    private val store = context.prefs
    private val scene = intPreferencesKey("scene")
    private val mode = intPreferencesKey("mode")
    private val volume = intPreferencesKey("volume")
    private val speed = intPreferencesKey("speed")
    private val effects = booleanPreferencesKey("effects")
    private val resonance = intPreferencesKey("resonance")
    private val assist = booleanPreferencesKey("assist")
    private val haptics = booleanPreferencesKey("haptics")
    private val scroll = intPreferencesKey("scroll")
    private val difficulty = stringPreferencesKey("difficulty")
    private val alignBeats = booleanPreferencesKey("alignBeats")
    val values = store.data.map { p ->
        Settings(p[scene] ?: 0, p[mode] ?: 0, p[volume] ?: 65, p[speed] ?: 2, p[effects] ?: true,
            p[resonance] ?: 1, p[assist] ?: true, p[haptics] ?: true, p[scroll] ?: 2,
            Difficulty.entries.firstOrNull { it.name == p[difficulty] } ?: Difficulty.STANDARD,
            p[alignBeats] ?: true)
    }
    suspend fun save(value: Settings) {
        store.edit {
            it[scene] = value.scene
            it[mode] = value.mode
            it[volume] = value.volume
            it[speed] = value.speed
            it[effects] = value.effects
            it[resonance] = value.resonance
            it[assist] = value.assist
            it[haptics] = value.haptics
            it[scroll] = value.scroll
            it[difficulty] = value.difficulty.name
            it[alignBeats] = value.alignBeats
        }
    }
}
