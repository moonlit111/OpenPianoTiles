package org.openpianotiles

import android.app.Application
import android.net.Uri
import android.content.res.AssetManager
import android.os.SystemClock
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import org.openpianotiles.core.*
import kotlin.math.roundToInt

object Piano {
    init { System.loadLibrary("piano") }
    external fun preload(assets: AssetManager): Boolean
    external fun open(resonance: Int): Long
    external fun play(handle: Long, tones: IntArray, volume: Float, speed: Float): Boolean
    external fun flush(handle: Long)
    external fun close(handle: Long)
}

class Game(val song: Song, val chart: Chart, val settings: Settings, private val save: (Int) -> Unit) {
    companion object {
        const val REWIND_MS = 330L
        const val FAILURE_MS = REWIND_MS + 210L
    }
    val speed = speeds[settings.speed]
    private val scroll = scrollSpeeds[settings.scroll]
    private val groups = chart.tiles.map { tile ->
        val notes = IntArray(tile.tones.size * 4)
        tile.tones.forEachIndexed { i, n ->
            notes[4*i] = n.pitch
            notes[4*i+1] = n.velocity
            notes[4*i+2] = n.offset
            notes[4*i+3] = n.duration
        }
        notes
    }
    private val longestDelay = chart.tiles.maxOf { it.tones.last().offset }
    var firstInRun = 0
        private set
    var handle by mutableLongStateOf(0L)
    var play by mutableStateOf(Play(chart, speed, scroll))
        private set
    var phase by mutableStateOf(Phase.READY)
        private set
    var count by mutableIntStateOf(0)
        private set
    var best by mutableIntStateOf(song.best)
        private set
    var audioFailed by mutableStateOf(false)
    var rewinding by mutableStateOf(false)
        private set
    var failureAt = 0L
        private set

    private fun update() {
        if (phase != play.phase) {
            val failed = play.phase == Phase.WRONG || play.phase == Phase.MISSED
            rewinding = failed && settings.effects
            if (failed) {
                failureAt = SystemClock.uptimeMillis()
                Piano.flush(handle)
            }
        }
        phase = play.phase
        count = play.count
        val rating = play.rating
        if (rating > best) {
            best = rating
            save(best)
        }
    }

    fun tap(x: Float, y: Float, now: Long, drawnAt: Long): Tile? {
        if (handle == 0L) return null
        val hit = play.tap(x, y, now, drawnAt) ?: run { update(); return null }
        if (settings.volume > 0) {
            audioFailed = !Piano.play(handle, groups[play.count-1], settings.volume / 100f, speed)
        }
        update()
        return hit
    }
    fun tick(now: Long) {
        play.advance(now)
        if (play.phase != phase || play.count != count) update()
        if (rewinding && now-failureAt >= FAILURE_MS) rewinding = false
    }
    fun pause() {
        play.pause(SystemClock.uptimeMillis())
        Piano.flush(handle)
        update()
    }
    fun resume() {
        if (play.phase != Phase.PAUSED) return
        val now = SystemClock.uptimeMillis()
        play.resume(now)
        // Pause flushed the mixer. Reschedule only accompaniment that has
        // not sounded yet, without retriggering the lead or crediting a tap.
        if (play.phase == Phase.PLAYING && settings.volume > 0 && handle != 0L) {
            for (i in play.count-1 downTo firstInRun) {
                val age = (play.time(now)-play.struckAt(i)).roundToInt()
                if (age >= longestDelay) break
                val tones = chart.tiles[i].tones
                val pending = tones.indexOfFirst { it.offset > age }
                if (pending < 0) continue
                val rest = groups[i].copyOfRange(4*pending,groups[i].size)
                for (k in 2 until rest.size step 4) rest[k] -= age
                if (!Piano.play(handle,rest,settings.volume / 100f,speed)) audioFailed = true
            }
        }
        update()
    }
    fun continueRun() {
        if (!play.canContinue) return
        firstInRun = play.count
        play.continueRun()
        update()
    }
    fun retry() {
        Piano.flush(handle)
        firstInRun = 0
        play = Play(chart, speed, scroll)
        update()
    }
}

class PianoModel(private val app: Application) : AndroidViewModel(app) {
    private val repo = Repository(app)
    private val prefs = Preferences(app)
    val library = repo.library.stateIn(viewModelScope, SharingStarted.Eagerly, Library())
    var settings by mutableStateOf(Settings())
        private set
    var game by mutableStateOf<Game?>(null)
        private set
    var busy by mutableStateOf(true)
        private set
    var message by mutableStateOf<String?>(null)
    private var foreground = false
    private val loaded = viewModelScope.async(Dispatchers.IO) {
        runCatching { Piano.preload(app.assets) }.getOrDefault(false)
    }
    private var request = 0

    init {
        viewModelScope.launch {
            try {
                val db = async(Dispatchers.IO) { repo.seed() }
                settings = prefs.values.first()
                db.await()
                library.first { it.songs.isNotEmpty() }
            } catch (_: Exception) {
                message = "无法加载本地曲库"
            } finally { busy = false }
        }
    }
    fun apply(value: Settings) {
        settings = value
        viewModelScope.launch { prefs.save(value) }
    }
    fun select(song: Song) = prepare { song to repo.load(song,it) }
    fun importSong(uri: Uri) = prepare { repo.importSong(uri,it) }

    private fun prepare(load: suspend (Settings) -> Pair<Song, Chart>) {
        if (busy) return
        val selected = settings
        busy = true
        viewModelScope.launch {
            try {
                val (song, chart) = withContext(Dispatchers.IO) { load(selected) }
                releaseAudio()
                val current = withContext(Dispatchers.Default) {
                    Game(song, chart, selected) { score ->
                        viewModelScope.launch { repo.dao.award(song.id, score) }
                    }
                }
                game = current
                if (foreground) openAudio(current)
            } catch (e: Exception) {
                message = if (e is IllegalArgumentException || e is IllegalStateException)
                    e.message ?: "无法读取 MIDI 文件" else "无法打开曲目，请检查文件"
            } finally { busy = false }
        }
    }

    private fun openAudio(g: Game) {
        val tag = ++request
        g.audioFailed = false
        viewModelScope.launch {
            withContext(NonCancellable) {
                val id = withContext(Dispatchers.IO) {
                    runCatching {
                        if (loaded.await() || Piano.preload(app.assets)) Piano.open(g.settings.resonance) else 0L
                    }.getOrDefault(0L)
                }
                if (tag == request && game === g && foreground) {
                    g.handle = id
                    g.audioFailed = id == 0L
                } else if (id != 0L) withContext(Dispatchers.IO) { Piano.close(id) }
            }
        }
    }
    private fun releaseAudio() {
        request++
        val g = game ?: return
        val id = g.handle
        if (id == 0L) return
        g.handle = 0L
        Piano.flush(id)
        viewModelScope.launch(NonCancellable + Dispatchers.IO) { Piano.close(id) }
    }
    fun reconnect() {
        val g = game ?: return
        releaseAudio()
        if (foreground) openAudio(g)
    }
    fun show() {
        foreground = true
        game?.let { if (it.handle == 0L) openAudio(it) }
    }
    fun hide() {
        foreground = false
        releaseAudio()
    }
    fun leave() {
        releaseAudio()
        game = null
    }
    override fun onCleared() = leave()
}
