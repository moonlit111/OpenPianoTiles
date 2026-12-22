package org.openpianotiles.core

import kotlin.math.abs
import kotlin.math.roundToInt

/** A score in song milliseconds. The last entry in [starts] marks the
 * end of the source notes. Moving a tap moves its whole chord by the same amount. */
internal class BeatGrid(val starts: List<Int>, val times: IntArray, val step: Int) {
    companion object {
        private const val MAX_STEP = 420
        private const val MAX_ROWS = 4

        fun create(starts: List<Int>, at: IntArray, notes: List<Note>, held: IntArray,
                   rhythm: Rhythm, difficulty: Difficulty, assist: Boolean): BeatGrid? {
            val n = starts.lastIndex
            if (n < 6) return null
            val gaps = IntArray(n-1) { at[starts[it+1]]-at[starts[it]] }
            // Rank common playable subdivisions. One isolated grace note
            // shouldn't set the speed. Use a histogram to bound work on long files.
            val histogram = IntArray(MAX_STEP*MAX_ROWS+1)
            for (gap in gaps) if (gap in histogram.indices) histogram[gap]++
            val bins = histogram.indices.filter { histogram[it] > 0 }
            fun support(step: Int): Double {
                val tolerance = minOf(42.0,step*.19)
                var total = 0.0
                for (ms in bins) {
                    val rows = ((ms+step/2)/step).coerceAtLeast(1)
                    if (rows > MAX_ROWS) continue
                    val error = abs(ms-rows*step)
                    if (error < tolerance) total += histogram[ms]*(1-error/tolerance)*
                        (if (rows == 1) 1.0 else .60)
                }
                return total/gaps.size
            }
            val reference = rhythm.rowMs.roundToInt()
            // A smaller step would scroll faster than the original chart.
            val floor = minOf(reference,gaps.min())
            var step = reference
            var best = support(step)
            for (candidate in floor..MAX_STEP) {
                val value = support(candidate)
                if (value > best+.00001) {
                    step = candidate
                    best = value
                }
            }
            if (best < .28) return null
            if (abs(reference-step) <= 5 && support(reference) >= best*.95) step = reference

            val priority = IntArray(n)
            for (i in 0 until n) {
                val a = starts[i]
                // A short, quiet lower voice is a better accompaniment
                // candidate than a sustained lead or a chord accent.
                for (j in a until starts[i+1]) {
                    if (at[j]-at[a] >= 40) break
                    val strength = notes[j].velocity + notes[j].pitch +
                        minOf(held[j],step)*18/step + minOf(2,j-a)*6
                    priority[i] = maxOf(priority[i],strength)
                }
            }
            val budget = if (!assist || n < 16) 0 else when (difficulty) {
                Difficulty.EASY -> n/13
                Difficulty.STANDARD -> n/20
                Difficulty.HARD -> n/60
                Difficulty.EXPERT -> 0
            }
            // Prefer a stable subdivision. If too many melody attacks would
            // have to disappear, try a faster subdivision before giving up.
            val candidates = sortedSetOf(step,reference,maxOf(floor,step/2),step*2/3)
            gaps.sort()
            candidates.add(gaps[gaps.lastIndex/10])
            candidates.add(gaps[gaps.lastIndex/4])
            var winner: BeatGrid? = null
            var topScore = Double.NEGATIVE_INFINITY
            for (ms in candidates) {
                if (ms > step || ms < floor || ms <= 0) continue
                val weight = support(ms)
                if (weight < .24 || weight <= topScore) continue
                // A faster subdivision must also occur as playable single rows.
                if (ms < step && gaps.count { abs(it-ms) <= ms*.19 } < gaps.size*.16) continue
                val attempt = arrange(starts,at,priority,ms,budget) ?: continue
                val score = weight - 3.0*(n-attempt.times.size)/n
                if (score > topScore) {
                    winner = attempt
                    topScore = score
                }
            }
            return winner
        }

        private fun arrange(source: List<Int>, at: IntArray, priority: IntArray,
                            step: Int, budget: Int): BeatGrid? {
            val n = source.lastIndex
            val limit = minOf(38,step/6)
            val kept = IntArray(n)
            val early = IntArray(n)
            var size = 1
            var folded = 0
            fun start(i: Int) = at[source[i]] - at[0]
            // Keep the preceding group's last onset ahead of the next tap
            // even if the two taps move towards one another.
            fun spacing(i: Int, j: Int): Int {
                val tail = at[source[j]-1]
                val guard = minOf(30,at[source[j]]-tail)
                return maxOf(step,tail-at[source[i]]+guard)
            }
            fun canFold(i: Int,j: Int) = source[j]-source[i] <= 64 &&
                at[source[j]-1]-at[source[i]] <= 2*step
            for (i in 1 until n) {
                val latest = start(i)+limit
                var time = maxOf(start(i)-limit,early[size-1]+spacing(kept[size-1],i))
                if (time > latest) {
                    if (++folded > budget) return null
                    val prev = kept[size-1]
                    // Preserve the opening and closing attack. If one side
                    // cannot be folded, don't sacrifice a much stronger note.
                    val replace = size > 1 && priority[prev] <= priority[i]+40 && canFold(kept[size-2],i)
                    val skip = i < n-1 && priority[i] <= priority[prev]+40 && canFold(prev,i+1)
                    if (skip && (!replace || priority[i] < priority[prev])) continue
                    if (!replace) return null
                    size--
                    time = maxOf(start(i)-limit,early[size-1]+spacing(kept[size-1],i))
                    if (time > latest) return null
                }
                kept[size] = i
                early[size++] = time
            }
            // Backward pass reserves room for the next dense run. Snap from
            // the preceding edge only inside an absolute source-time window.
            val latest = IntArray(size)
            latest[size-1] = start(kept[size-1])+limit
            for (k in size-2 downTo 1) {
                latest[k] = minOf(start(kept[k])+limit,latest[k+1]-spacing(kept[k],kept[k+1]))
            }
            val times = IntArray(size)
            val starts = ArrayList<Int>(size+1)
            starts.add(0)
            for (k in 1 until size) {
                val i = kept[k]
                starts.add(source[i])
                val raw = start(i)
                val earliest = maxOf(raw-limit,times[k-1]+spacing(kept[k-1],i))
                val rows = ((raw-times[k-1]+step/2)/step).coerceAtLeast(1)
                val snapped = times[k-1]+rows*step
                times[k] = if (snapped in earliest..latest[k] && rows <= MAX_ROWS) snapped
                    else raw.coerceIn(earliest,latest[k])
            }
            starts.add(at.size)
            return BeatGrid(starts,times,step)
        }
    }

    /** One row for a tap. Continue an actual held attack or a sustained
     * phrase through to the next boundary, but leave real silence empty. */
    fun duration(index: Int, keyMs: Int, soundMs: Int, tailOffset: Int): Int {
        val span = if (index < times.lastIndex) times[index+1]-times[index] else Int.MAX_VALUE
        if (span < step*1.85) return step
        val ringing = minOf(span,soundMs)
        val held = minOf(span,keyMs)
        // Short pairs in a fast run require a real key release near the
        // next attack. A long overlapping bass note alone is ambiguous.
        val legato = span >= 320 && tailOffset < 40 && abs(span-keyMs) <= step*.30
        val melody = held >= step*1.65 && (held >= 400 || legato)
        val phrase = ringing >= maxOf(500.0,step*3.25) && (held >= step*.85 || tailOffset >= step)
        if (!melody && !phrase) return step
        return if (span-soundMs <= step*.30) span else ringing
    }
}
