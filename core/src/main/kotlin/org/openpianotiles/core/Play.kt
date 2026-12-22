package org.openpianotiles.core

import kotlin.math.roundToInt
import kotlin.math.roundToLong

enum class Phase { READY, PLAYING, PAUSED, WRONG, MISSED, CLEAR }

fun stars(completed: Int, total: Int) = if (total > 0) (completed * 3 / total).coerceIn(0, 3) else 0

/** Input coordinates are fractions of the playfield. Timestamps are uptime milliseconds. */
class Play @JvmOverloads constructor(val chart: Chart, private val speed: Float,
                                    private val scroll: Float = 1f) {
    companion object {
        const val HEIGHT = 1f / 4
        const val STRIKE = .69f
        private const val BASE = STRIKE + HEIGHT/2
        private const val SIDE = .03f
        private const val PAD = .055f
        private const val GRACE_MS = 95L
    }

    private var anchor = 0L
    private var elapsed = 0.0
    private var lastTouch = -1000L
    private var beforePause = Phase.READY
    var continuesLeft = 3
        private set
    val canContinue get() = continuesLeft > 0 && (phase == Phase.MISSED || phase == Phase.WRONG)
    var warning = false
        private set
    var phase = Phase.READY
        private set
    var count = 0
        private set
    val total = chart.tiles.size
    val rating get() = stars(count, total)
    val current get() = chart.tiles.getOrNull(count)
    // Keep visual state separate from the next playable tile. Only nearby
    // entries are read by the renderer. The song clock also freezes on pause.
    private val struck = DoubleArray(total)
    private val contacts = FloatArray(total)
    fun struckAt(index: Int) = struck[index]
    fun contact(index: Int) = contacts[index]

    fun time(now: Long) = elapsed + if (phase == Phase.PLAYING) (now - anchor).coerceAtLeast(0) * speed.toDouble() else 0.0
    private var screenPx = 0
    private var rowPx = 0
    fun setViewport(heightPx: Int) {
        screenPx = heightPx
        rowPx = (heightPx*HEIGHT*scroll).roundToInt().coerceAtLeast(1)
    }

    // Multiply integer milliseconds before dividing so both ends of a
    // one-row key round the same way even on an exact half-pixel.
    private fun pixels(ms: Int) = (ms.toLong()*rowPx/chart.rowMs).roundToLong()
    private fun edge(ms: Int, position: Double): Float {
        if (screenPx == 0) return BASE + (position-chart.position(ms.toDouble())).toFloat() * HEIGHT * scroll
        val origin = (BASE*screenPx + position*rowPx).roundToLong()
        return (origin-pixels(ms)).toFloat()/screenPx
    }
    fun bottom(tile: Tile, position: Double) = edge(tile.time,position)
    fun height(tile: Tile) = if (screenPx == 0) HEIGHT*tile.rows*scroll
        else (pixels(tile.endTime)-pixels(tile.time)).toFloat()/screenPx
    fun top(tile: Tile, position: Double) = edge(tile.endTime,position)

    private fun freeze(now: Long, reason: Phase) {
        elapsed = time(now)
        phase = reason
    }

    fun pause(now: Long) {
        if (phase != Phase.PLAYING && phase != Phase.READY) return
        beforePause = phase
        freeze(now, Phase.PAUSED)
    }

    fun resume(now: Long) {
        if (phase != Phase.PAUSED) return
        anchor = now
        phase = beforePause
    }

    fun continueRun() {
        if (!canContinue) return
        // The next unplayed note rests on the strike line, even after a long
        // rest or a late miss. No clock or audio starts until it is tapped.
        elapsed = chart.tiles[count].time.toDouble()
        lastTouch = -1000L
        warning = false
        continuesLeft--
        phase = Phase.READY
    }

    fun advance(now: Long) {
        if (phase != Phase.PLAYING) return
        if (count == total) {
            val last = chart.tiles.last()
            // Allow the last accompaniment onset to sound even for an early
            // tap at half speed. A long pedal tail can ring under the result.
            val t = time(now)
            val age = t-struck[total-1]
            // Leave room for the final star before the result covers it.
            if (age >= maxOf(500f*speed, last.tones.last().offset + 110*speed) &&
                (top(last,chart.position(t)) >= 1f || age >= 1500*speed))
                freeze(now,Phase.CLEAR)
            return
        }
        val tile = chart.tiles[count]
        val before = time(now) - GRACE_MS * speed
        if (before >= tile.time && top(tile, chart.position(before)) >= 1f) {
            freeze(now, Phase.MISSED)
        }
    }

    fun tap(x: Float, y: Float, now: Long, drawnAt: Long = now): Tile? {
        advance(now)
        if (count == total || (phase != Phase.PLAYING && phase != Phase.READY)) return null
        val tile = chart.tiles[count]
        // A delayed display frame can leave a moving key slightly above its
        // event-time position. Accept either location, but never a stale frame.
        val visible = drawnAt.coerceIn(now-48,now)
        if (!inLane(tile,x) || !(inHeight(tile,y,now) || inHeight(tile,y,visible))) {
            // At high speed a short key may have moved past a second contact
            // on the same spot. Never consume a valid hit on the next key.
            if (count > 0 && (time(now)-struck[count-1]) in 0.0..(145.0*speed) &&
                inLane(chart.tiles[count-1],x) && kotlin.math.abs(y-contacts[count-1]) <= .07f) return null
            // Taps on a visible trail are neither new notes nor mistakes.
            for (i in count-1 downTo 0) {
                val old = chart.tiles[i]
                // Earlier tops are always lower. Dense charts may show more
                // than eight trails when several keys were tapped early.
                if (top(old,chart.position(time(visible))) >= 1f) break
                if (!inLane(old,x)) continue
                if (onTrail(old,y,now) || onTrail(old,y,visible)) return null
            }
            // A brush or extra finger is harmless. One genuine slip can be corrected
            // on each row, but skipping a row still ends the run.
            if (phase == Phase.PLAYING && now - lastTouch >= 85 && bottom(tile,chart.position(time(now))) > 0) {
                if (warning) freeze(now, Phase.WRONG)
                warning = true
                lastTouch = now
            }
            return null
        }
        lastTouch = now
        warning = false
        if (phase == Phase.READY) {
            phase = Phase.PLAYING
            anchor = now
        }
        struck[count] = time(now)
        contacts[count] = y.coerceIn(0f,1f)
        // A hit scores once. The ribbon scrolls independently of finger-up.
        count++
        return tile
    }

    private fun onTrail(tile: Tile, y: Float, now: Long) =
        top(tile,chart.position(time(now))) < 1f && inHeight(tile,y,now)

    private fun inLane(tile: Tile, x: Float) = x in tile.lane*.25f-SIDE..(tile.lane+1)*.25f+SIDE

    private fun inHeight(tile: Tile, y: Float, now: Long): Boolean {
        val pos = chart.position(time(now))
        val bottom = bottom(tile,pos)
        // Retain the forgiving vertical hit area at reduced display scale.
        val upper = minOf(top(tile,pos),bottom-HEIGHT*.65f,1f)
        return bottom > 0 && y >= upper-PAD && y <= bottom+PAD
    }
}
