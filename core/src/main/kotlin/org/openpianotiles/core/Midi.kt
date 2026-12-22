package org.openpianotiles.core

import java.util.ArrayDeque

data class Note(val tick: Long, val pitch: Int, val velocity: Int, val part: Int, var end: Long = -1,
                var keyUp: Long = -1,
                var offOrder: Int = Int.MAX_VALUE)
private data class Pedal(val tick: Long, val order: Int, val down: Boolean)
data class Tempo(val tick: Long, val micros: Int)
data class Music(val ppq: Int, val tempos: List<Tempo>, val notes: List<Note>)

/** Standard MIDI files with a shared PPQ clock. Each track has its own delta times. */
class Midi(private val bytes: ByteArray) {
    private var pos = 0
    private var limit = bytes.size
    private val notes = ArrayList<Note>()
    private val tempos = arrayListOf(Tempo(0, 500_000))
    private val pedals = Array(16) { ArrayList<Pedal>() }
    private var songEnd = 0L
    private var pedalCount = 0

    private fun byte(): Int {
        require(pos < limit) { "MIDI 数据不完整" }
        return bytes[pos++].toInt() and 255
    }
    private fun integer(size: Int): Int {
        var n = 0
        repeat(size) { n = (n shl 8) or byte() }
        return n
    }
    private fun vlq(): Int {
        var n = 0
        repeat(4) {
            val b = byte()
            n = (n shl 7) or (b and 127)
            if (b < 128) return n
        }
        error("MIDI 时间编码无效")
    }
    private fun end(size: Int): Int {
        require(size in 0..(limit - pos)) { "MIDI 分段长度无效" }
        return pos + size
    }
    private fun datum() = byte().also { require(it < 128) { "MIDI 音符数据无效" } }

    fun read(): Music {
        require(integer(4) == 0x4d546864) { "请选择标准 MIDI 文件（.mid 或 .midi）" }
        val headerEnd = end(integer(4))
        require(headerEnd >= 14) { "MIDI 文件头不完整" }
        val format = integer(2)
        val tracks = integer(2)
        val ppq = integer(2)
        require(format in 0..1 && tracks in 1..1024) { "仅支持 MIDI 格式 0 和 1" }
        require(ppq in 1..32767) { "暂不支持 SMPTE 时间码" }
        pos = headerEnd
        var track = 0
        while (track < tracks) {
            val type = integer(4)
            limit = end(integer(4))
            if (type == 0x4d54726b) readTrack(track++, ppq)
            pos = limit
            limit = bytes.size
        }
        require(notes.isNotEmpty()) { "没有找到可演奏音符，已忽略打击乐通道" }
        applyPedals()
        tempos.sortBy { it.tick }
        notes.sortBy { it.tick }
        return Music(ppq, tempos, notes)
    }

    // CC64 belongs to a channel, even when it lives in a separate automation track.
    // Keep byte order for simultaneous changes (especially pedal lift + re-pedal).
    private fun applyPedals() {
        if (pedalCount == 0) return
        val changes = pedals.map { events ->
            events.sortWith(compareBy({ it.tick }, { it.order }))
            val transitions = ArrayList<Pedal>()
            for (event in events) {
                if (event.down != (transitions.lastOrNull()?.down ?: false)) transitions.add(event)
            }
            transitions
        }
        for (n in notes) {
            val events = changes[n.part and 15]
            var lo = 0
            var hi = events.size
            while (lo < hi) {
                val mid = (lo + hi) ushr 1
                val e = events[mid]
                if (e.tick < n.end || (e.tick == n.end && e.order <= n.offOrder)) lo = mid + 1
                else hi = mid
            }
            if (lo > 0 && events[lo-1].down) n.end = maxOf(n.end, events.getOrNull(lo)?.tick ?: songEnd)
        }
    }

    private fun readTrack(track: Int, ppq: Int) {
        val held = HashMap<Int, ArrayDeque<Note>>()
        var tick = 0L
        var status = 0
        val first = notes.size
        while (pos < limit) {
            tick += vlq()
            val firstByte = byte()
            if (firstByte < 128) {
                require(status in 128..239) { "MIDI 连续事件缺少状态" }
                pos--
            } else status = firstByte
            when (status) {
                0xff -> {
                    val type = byte()
                    val next = end(vlq())
                    if (type == 0x2f) break
                    if (type == 0x51 && next - pos == 3) {
                        val micros = integer(3)
                        require(micros > 0 && tempos.size < 50_000) { "MIDI 速度数据异常" }
                        tempos.add(Tempo(tick, micros))
                    }
                    pos = next
                }
                0xf0, 0xf7 -> pos = end(vlq())
                in 128..239 -> {
                    val ch = status and 15
                    val message = status shr 4
                    val a = datum()
                    val b = if (message in 12..13) 0 else datum()
                    if (ch == 9) continue
                    val key = ch * 128 + a
                    when {
                        message == 9 && b > 0 -> {
                            require(notes.size < 100_000) { "音符过多，请分段导入" }
                            val note = Note(tick, a, b, track * 16 + ch)
                            notes.add(note)
                            held.getOrPut(key) { ArrayDeque() }.addLast(note)
                        }
                        message == 8 || message == 9 -> {
                            val note = held[key]?.pollFirst() ?: continue
                            note.keyUp = tick
                            note.end = tick
                            note.offOrder = pos
                        }
                        message == 11 && (a == 64 || a == 121) -> {
                            require(++pedalCount <= 150_000) { "踏板事件过多，请分段导入" }
                            pedals[ch].add(Pedal(tick, pos, a == 64 && b >= 64))
                        }
                    }
                }
                else -> error("不支持的 MIDI 事件")
            }
        }
        songEnd = maxOf(songEnd, tick)
        for (i in first until notes.size) {
            val n = notes[i]
            if (n.end < 0) n.end = maxOf(n.tick + ppq / 2, tick)
        }
    }
}
