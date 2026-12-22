package org.openpianotiles

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import kotlin.math.*

/** Pixel sparks in the same 208-unit space as the keys. Allocate only at board creation. */
internal class KeyParticles(private val primary: Int, private val secondary: Int) {
    private class Hit {
        var start = -1000L
        var x = 0f
        var y = 0f
        var energy = 1f
        var phase = 0
    }
    private val paint = Paint()
    private val hits = Array(6) { Hit() }
    private var next = 0
    private val vx = FloatArray(24)
    private val vy = FloatArray(24)
    private val life = FloatArray(24)

    init {
        for (i in vx.indices) {
            // A broad fan with a shorter, slower inner layer.
            val angle = (i * 2.39996f) % (2f * PI.toFloat())
            val speed = 87f + (i*47 % 97)
            vx[i] = cos(angle)*speed
            vy[i] = sin(angle)*speed - 70f
            life[i] = 285f + (i*59 % 185)
        }
    }

    fun strike(x: Float, y: Float, now: Long, velocity: Int) {
        val hit = hits[next]
        hit.start = now
        hit.x = x
        hit.y = y
        hit.energy = .82f + velocity / 320f
        hit.phase = next * 7
        next = (next + 1) % hits.size
    }

    private fun Canvas.pixel(x: Float, y: Float, w: Int, h: Int, rgb: Int, alpha: Float) {
        paint.color = rgb
        paint.alpha = (255f * alpha).roundToInt().coerceIn(0,255)
        val l = round(x)
        val t = round(y)
        drawRect(l,t,l+w,t+h,paint)
    }

    private fun Canvas.spark(x: Float, y: Float, size: Int, rgb: Int, alpha: Float) {
        pixel(x-size, y, size*2+1, 1, rgb, alpha)
        pixel(x, y-size, 1, size*2+1, rgb, alpha)
        pixel(x-1,y-1,3,3,Color.WHITE,alpha*.82f)
    }

    fun draw(canvas: Canvas, now: Long) = with(canvas) {
        for (hit in hits) {
            val age = (now - hit.start).toFloat()
            if (age < 0f || age >= 470f) continue
            if (age < 130f) {
                val flash = 1f - age / 130f
                val r = 5 + (flash*12).roundToInt()
                pixel(hit.x-r,hit.y-1,r*2,3,primary,flash)
                pixel(hit.x-1,hit.y-r,3,2*r,Color.WHITE,flash)
            }
            val t = age * .001f
            val move = (.03f + t*(1f-.62f*t))*hit.energy
            for (i in vx.indices) {
                val j = (i+hit.phase) % vx.size
                val u = age / life[j]
                if (u >= 1f) continue
                val alpha = (1f - u*u) * .96f
                val x = hit.x + vx[j]*move
                val y = hit.y + vy[j]*move + 168f*t*t
                val rgb = when (i%4) {
                    0 -> Color.WHITE
                    1 -> primary
                    else -> secondary
                }
                val size = if (u > .7f) 1 else if (i%3==0) 3 else 2
                if (i%5 == 0 && u < .77f) {
                    spark(x,y,if (u < .45f) 4 else 2,if (i%2==0) primary else secondary,alpha)
                } else {
                    if (i%2 == 0 && u < .65f) {
                        pixel(x-vx[j]*.029f,y-(vy[j]+336f*t)*.029f,2,2,rgb,alpha*.48f)
                    }
                    pixel(x,y,size,size,rgb,alpha)
                }
            }
        }
    }

    // A handful of embers at the contact point sustain the hit on longer keys.
    fun sustain(canvas: Canvas, x: Float, y: Float, ageMs: Float) = with(canvas) {
        if (ageMs < 150f) return@with
        for (i in 0..5) {
            val t = ((ageMs-150f+i*63f) % 378f) / 378f
            val side = if (i%2 == 0) -1 else 1
            val dx = 15 + (i*7%9) + t*10f
            val dy = (22f+i*2f)*t
            val alpha = 3.6f*t*(1-t)
            pixel(x+side*dx,y-dy,2,2,if (i%3 == 0) primary else secondary,alpha)
            if (i%3 == 0) pixel(x+side*dx,y-dy-1,1,1,Color.WHITE,alpha)
        }
    }
}
