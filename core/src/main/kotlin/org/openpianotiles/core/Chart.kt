package org.openpianotiles.core

import kotlin.math.abs
import kotlin.math.roundToInt

data class Tone(val pitch: Int, val velocity: Int, val offset: Int, val duration: Int)
// Reference duration for classifying sustained notes, independent of tap grouping.
const val ROW_MS = 210
const val MIN_SCROLL = .8f
enum class Difficulty(val mergeMs: Int) {
    EASY(240), STANDARD(167), HARD(132), EXPERT(90)
}

data class Tile(val lane: Int, val time: Int, val tones: List<Tone>,
                val endTime: Int, val isLong: Boolean, private val rowMs: Int) {
    val row = time.toDouble()/rowMs
    val endRow = endTime.toDouble()/rowMs
    val rows = (endTime-time).toFloat()/rowMs
    val soundEnd = tones.maxOf { it.offset + it.duration }
}
// A recording's estimated pulse guides tap selection, never the playback clock.
data class Pulse(val startMs: Int, val bpm: Double, val phaseMs: Int, val weight: Double) {
    fun accent(ms: Int): Int {
        val period = 60_000.0 / bpm
        val d = abs((ms - startMs - phaseMs) % period)
        val distance = minOf(d, period - d)
        return (18 * weight * (1.0 - distance / 60).coerceAtLeast(0.0)).roundToInt()
    }
}

private fun List<Pulse>.pulseAt(ms: Int) = lastOrNull { it.startMs <= ms }

data class Chart(val tiles: List<Tile>, val seed: Int, val version: Int = 11,
                 val pulses: List<Pulse>? = null, val difficulty: Difficulty = Difficulty.STANDARD,
                 val rowMs: Double = ROW_MS.toDouble()) {
    fun position(ms: Double) = ms / rowMs
    fun estimatedBpm(index: Int) = pulses?.pulseAt(tiles[index].time)?.bpm
}

private class TempoMap(private val music: Music) {
    private val changes = music.tempos
    private val times = DoubleArray(changes.size)

    init {
        for (i in 1 until changes.size) {
            val before = changes[i-1]
            times[i] = times[i-1] + (changes[i].tick - before.tick) * before.micros.toDouble() / (music.ppq * 1000)
        }
    }

    fun ms(tick: Long): Int {
        var i = 0
        var end = changes.size
        while (i + 1 < end) {
            val mid = (i + end) / 2
            if (changes[mid].tick <= tick) i = mid else end = mid
        }
        val change = changes[i]
        return (times[i] + (tick - change.tick) * change.micros.toDouble() / (music.ppq * 1000)).roundToInt()
    }
}

// Keep the clock and all note offsets intact. In a sustained rush, attach
// one weak subdivision to the preceding tap. Layout never changes this grouping.
private fun tapStarts(notes: List<Note>, at: IntArray, assist: Boolean, pulses: List<Pulse>?,
                      difficulty: Difficulty): List<Int> {
    val window = difficulty.mergeMs
    // Scale the dense-run assist with the chosen window. Keeping a fixed
    // threshold would merge the extra taps on harder charts back together.
    fun scaled(ms: Int) = ms * window / Difficulty.STANDARD.mergeMs
    val runMs = scaled(1740)
    val maxSpan = scaled(325)
    val maxGap = scaled(224)
    val starts = ArrayList<Int>()
    var next = 0
    while (next < at.size) {
        starts.add(next)
        val start = at[next++]
        while (next < at.size && at[next]-start < window) next++
        // Do not split a near-simultaneous chord across the window boundary.
        val chordStart = at[next-1]
        while (next < at.size && at[next]-chordStart < 40) next++

        val last = starts.lastIndex
        if (!assist || last < 8 || at[starts[last]]-at[starts[last-8]] >= runMs) continue
        var pick = -1
        var best = Int.MAX_VALUE
        // Preserve the run's first and last attack, louder notes and chord accents.
        for (i in last-7 until last) {
            val a = starts[i-1]
            val b = starts[i]
            val end = starts[i+1]
            // Stay below two full tap windows, so a third group cannot chain in.
            if (end-a > 64 || at[end-1]-at[a] > maxSpan || at[b]-at[a] > maxGap) continue
            var loudest = 0
            for (j in b until end) loudest = maxOf(loudest,notes[j].velocity)
            val accent = pulses?.pulseAt(at[b])?.accent(at[b]) ?: 0
            val cost = loudest + accent + minOf(3,end-b-1)*15 + (at[b]-at[a]-window)/4 +
                    if (i%2 == 0) 10 else 0
            if (cost < best) {
                best = cost
                pick = i
            }
        }
        if (pick >= 0) starts.removeAt(pick)
    }
    starts.add(at.size)
    return starts
}

@JvmOverloads
fun makeChart(data: ByteArray, assist: Boolean = true, pulses: List<Pulse>? = null,
              difficulty: Difficulty = Difficulty.STANDARD): Chart {
    val music = Midi(data).read()
    val clock = TempoMap(music)
    val notes = music.notes
    val at = IntArray(notes.size) { clock.ms(notes[it].tick) }
    require(at.last() in 0..86_400_000) { "曲目时间超出范围，请检查速度信息" }
    val seed = data.contentHashCode()
    var random = seed
    var lastLane = -1
    val beat = Rhythm.estimate(at,music,pulses)
    val held = IntArray(notes.size) { i ->
        if (notes[i].keyUp < 0) 0 else (clock.ms(notes[i].keyUp)-at[i]).coerceIn(0,16000)
    }
    val base = tapStarts(notes, at, assist, pulses, difficulty)
    val starts = phraseStarts(base,notes,at,held,difficulty,beat)
    val rhythm = beat.fit(starts,at)
    val beats = rhythm.boundaries(starts,at)
    // A full tap key must fit even between the two closest playable onsets.
    // Pick one speed for the whole chart, ignoring notes inside a tap group.
    var rowMs = rhythm.rowMs.roundToInt()
    for (i in 1 until starts.lastIndex) {
        rowMs = minOf(rowMs,at[starts[i]]-at[starts[i-1]])
    }
    val tiles = ArrayList<Tile>(starts.size-1)
    for (index in 0 until starts.lastIndex) {
        val next = starts[index]
        val end = starts[index+1]
        val start = at[next]
        val tones = ArrayList<Tone>()
        for (i in next until minOf(end, next+64)) {
            val n = notes[i]
            val duration = (clock.ms(n.end) - at[i]).coerceIn(40, 16_000)
            tones.add(Tone(n.pitch, n.velocity, at[i]-start, duration))
        }
        // Geometry and articulation are independent. Look only at the attack
        // chord before CC64, not the tail of a later accompaniment note.
        val gapMs = if (end < at.size) at[end]-start else Int.MAX_VALUE
        val span = if (index < beats.lastIndex) beats[index+1]-beats[index] else Double.POSITIVE_INFINITY
        var heldMs = 0
        for (i in next until next+tones.size) {
            if (at[i]-start >= 40) break
            heldMs = maxOf(heldMs,held[i])
        }
        val sound = tones.maxOf { it.offset + it.duration }
        val heldRows = minOf(gapMs,heldMs)/rhythm.rowMs
        val soundingRows = minOf(gapMs,sound)/rhythm.rowMs
        // Short attacks stay plain even with a little pedal or a gap. Require
        // a full two-row phrase, or substantial independently sustained audio.
        val long = span >= 1.9 && ((heldRows >= 1.75 && minOf(gapMs,heldMs) >= 400) ||
            (soundingRows >= 3.25 && (heldMs > 0 || tones.last().offset >= rhythm.rowMs)))
        // Absolute times prevent drift. Silence becomes empty space and never
        // stretches a tap into a hold. A sustain ends by the next onset.
        val time = start-at[0]
        val duration = if (long) minOf(gapMs,sound) else rowMs
        random = random * 1664525 + 1013904223
        val lane = when {
            tiles.isEmpty() -> 1
            start - at[0] - tiles.last().time < 265 -> {
                // Alternate thumbs on quick runs.
                val inner = if (lastLane < 2) 2 else 1
                val outer = if (inner == 2) 3 else 0
                val previous = tiles.getOrNull(index-2)
                when {
                    lastLane == 0 || lastLane == 3 -> inner
                    index >= 3 && previous?.lane == inner && tiles[index-3].lane == lastLane -> outer
                    random < 0 -> outer
                    else -> inner
                }
            }
            else -> {
                val choice = (random ushr 1) % 3
                if (choice >= lastLane) choice+1 else choice
            }
        }
        tiles.add(Tile(lane, time, tones, time+duration, long, rowMs))
        lastLane = lane
    }
    // The playing clock starts on the first tap, after any leading silence.
    return Chart(tiles, seed, pulses = pulses?.map { it.copy(startMs = it.startMs - at[0]) },
        difficulty = difficulty, rowMs = rowMs.toDouble())
}
