package org.openpianotiles.core

import kotlin.math.abs
import kotlin.math.round
import kotlin.math.roundToInt

/** Estimate the reference subdivision for phrasing and sustained-note lengths. */
internal class Rhythm(val rowMs: Double, private val aligned: Boolean) {
    // Choose the basic note value after grouping. Otherwise a left-hand
    // subdivision that no longer needs a tap can turn every key into a ribbon.
    fun fit(starts: List<Int>, at: IntArray): Rhythm {
        if (starts.size < 6 || (!aligned && starts.size < 18)) return this
        fun score(step: Double): Double {
            var total = 0.0
            for (i in 1 until starts.lastIndex) {
                val gap = (at[starts[i]] - at[starts[i-1]]) / step
                val error = abs(gap-round(gap))
                total += when {
                    gap < .65 -> -2.0
                    gap < .85 -> -.8
                    abs(gap-1) < .12 -> 1.5-abs(gap-1)*5
                    else -> maxOf(0.0, .7-error*4)
                }
            }
            return total/(starts.size-2)
        }
        var best = rowMs
        if (aligned) {
            var bestScore = score(rowMs) + .12
            for (factor in doubleArrayOf(2.0,1.5,4.0/3, .75, 2.0/3)) {
                val step = factor*rowMs
                if (step !in 170.0..360.0) continue
                val value = score(step)
                if (value > bestScore) {
                    best = step
                    bestScore = value
                }
            }
        }
        // The fastest backing part may still dominate the grid even though
        // most playable intervals take two rows. Widen the time per row once
        // per song, only if 90% of the intervals still span at least 0.7 rows.
        if (starts.size >= 18) {
            val intervals = IntArray(starts.size-2) { at[starts[it+1]]-at[starts[it]] }
            intervals.sort()
            val typical = intervals[intervals.lastIndex/2]
            if (typical >= 1.8*best) {
                val limit = minOf(420.0, typical*1.06, intervals[intervals.lastIndex/10]/.7)
                for (factor in doubleArrayOf(2.0,1.5,4.0/3)) {
                    if (best*factor <= limit) return Rhythm(best*factor,aligned)
                }
            }
        }
        return if (best == rowMs) this else Rhythm(best,aligned)
    }

    // Limit correction to a fraction of a key. Never accumulate rounding across bars.
    fun boundaries(starts: List<Int>, at: IntArray): DoubleArray {
        val rows = DoubleArray(starts.lastIndex)
        val limit = minOf(.085,20.0/rowMs)
        for (i in 1 until rows.size) {
            val raw = (at[starts[i]]-at[0]) / rowMs
            if (!aligned) {
                rows[i] = raw
                continue
            }
            // A new phrase can start off the global beat. Prefer a whole row
            // relative to the previous boundary, within the same error budget.
            val previous = rows[i-1]
            val interval = raw - previous
            val whole = previous + round(interval)
            val half = round(raw * 2) / 2
            val third = round(raw * 3) / 3
            rows[i] = when {
                abs(raw-whole) <= limit -> whole
                abs(raw-half) <= minOf(limit,.07) -> half
                abs(raw-third) <= .045 -> third
                else -> raw
            }
        }
        return rows
    }

    companion object {
        fun estimate(at: IntArray, music: Music, pulses: List<Pulse>?): Rhythm {
            val fallback = Rhythm(ROW_MS.toDouble(), false)
            if (at.size < 5) return fallback
            // Use a representative pulse for recordings with multiple tempo sections.
            // A file tagged 120 by a transcription tool only counts if its onsets agree.
            val known = pulses?.filter { it.weight >= .24 }?.sortedBy { it.bpm }
            val beat = if (!known.isNullOrEmpty()) {
                60000.0 / known[known.size/2].bpm
            } else music.tempos.last { it.tick <= music.notes.first().tick }.micros / 1000.0
            val hist = IntArray(1501)
            var attacks = 0
            var last = at.first()
            for (ms in at) {
                val delta = ms-last
                if (delta < 55) continue
                if (delta <= hist.lastIndex) {
                    hist[delta]++
                    attacks++
                }
                last = ms
            }
            if (attacks < 4) return fallback
            fun support(step: Double): Double {
                var sum = 0.0
                for (ms in 1..hist.lastIndex) {
                    if (hist[ms] == 0) continue
                    val r = ms / step
                    val on = abs(r - round(r))
                    val half = abs(r * 2 - round(r * 2)) / 2
                    val third = abs(r * 3 - round(r * 3)) / 3
                    sum += hist[ms] * maxOf(0.0, 1.0-on*6, .76-half*6, .55-third*6)
                }
                return sum / attacks
            }
            val candidates = listOf(1,2,4,8,3,6).map { beat / it }.filter { it in 170.0..265.0 }
            val row = candidates.maxByOrNull { support(it) }
            if (row != null && (support(row) >= .49 || !known.isNullOrEmpty())) return Rhythm(row,true)
            // Recover regularly played subdivisions in an imported MIDI with a
            // placeholder tempo. Avoid assigning it a speculative BPM in the HUD.
            if (attacks >= 12) {
                val peak = (90..530).maxBy { ms -> (ms-6..ms+6).sumOf { hist[it] } }
                val mass = (peak-7..peak+7).sumOf { hist[it] }
                if (mass >= attacks * .28) {
                    val mean = (peak-7..peak+7).sumOf { it * hist[it].toDouble() } / mass
                    val period = when {
                        mean < 170 -> mean*2
                        mean > 265 -> mean/2
                        else -> mean
                    }
                    if (period in 170.0..265.0 && support(period) >= .59) return Rhythm(period,true)
                }
            }
            return fallback
        }
    }
}

/** Keep prominent attacks playable. A softer lower voice under a held melody
 * can be performed by the same tap. Pedal resonance alone is not a held melody. */
internal fun phraseStarts(starts: List<Int>, notes: List<Note>, at: IntArray, held: IntArray,
                          difficulty: Difficulty, rhythm: Rhythm): List<Int> {
    if (difficulty == Difficulty.EXPERT || starts.size <= 2) return starts
    val result = ArrayList<Int>(starts.size)
    var lead = 0
    val easy = difficulty == Difficulty.EASY
    val hard = difficulty == Difficulty.HARD
    val limit = (rhythm.rowMs * (if (easy) 8 else if (hard) 2 else 6)).roundToInt()
    for (i in 0 until starts.lastIndex) {
        val start = starts[i]
        val end = starts[i+1]
        var top = start
        var loud = 0
        var high = 0
        for (n in start until end) {
            val note = notes[n]
            if (at[n]-at[start] < 40 && note.pitch*2 + note.velocity >
                notes[top].pitch*2 + notes[top].velocity) top = n
            high = maxOf(high,note.pitch)
            loud = maxOf(loud,note.velocity)
        }
        if (result.isNotEmpty()) {
            val anchor = result.last()
            val age = at[start]-at[anchor]
            val delta = notes[lead].velocity - loud
            val lower = notes[lead].pitch - high
            val heldThrough = at[lead] + held[lead] >= at[end-1] + 36
            val separate = notes[lead].part != notes[top].part
            val accompaniment = heldThrough && when {
                hard -> lower >= 12 && delta >= 24 && separate && age < rhythm.rowMs * 1.5
                easy -> lower >= 3 && delta >= 3
                else -> lower >= 5 && delta >= (if (separate) 8 else 14)
            }
            // On easy, let a soft passing note resolve into the next beat.
            val weak = easy && age < rhythm.rowMs*1.85 && end-start == 1 &&
                delta >= 8 && abs(notes[lead].pitch-high) <= 5 &&
                held[top] <= rhythm.rowMs*2.1 && end < at.size && at[end]-at[start] < rhythm.rowMs*2.2
            if (end-anchor <= 64 && at[end-1]-at[anchor] < limit && (accompaniment || weak)) continue
        }
        lead = top
        result.add(start)
    }
    result.add(notes.size)
    return result
}
