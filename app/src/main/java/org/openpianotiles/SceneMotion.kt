package org.openpianotiles

import android.graphics.*
import androidx.compose.ui.graphics.toArgb
import kotlin.math.*

/** A small pixel sky behind the lanes. Its clock is the score, not wall time. */
class SceneMotion(private val scene: Int, private val p: Palette) {
    private val paint = Paint().apply { isFilterBitmap = false }
    private val sky = RectF()
    private val light = p.secondary.toArgb()
    private val spark = p.hot.toArgb()
    private val white = 0xfffdf4
    private val middle = intArrayOf(0xffaf65,0xff9089,0xc3e35f,0xff945d,0xf192e6,0x68dcff)[scene]
    private val finale = intArrayOf(0x807be1,0xc47ae4,0x37bca5,0xbf70bf,0x67ccff,0x7d7be0)[scene]
    private val colors = if (p.dark) intArrayOf(p.accent.toArgb(),finale,middle)
                         else intArrayOf(p.accent.toArgb(),middle,finale)
    private val skies = Array(3) { stage ->
        // Low resolution, stepped horizon so it stays sharp when scaled up.
        Bitmap.createBitmap(1,64,Bitmap.Config.ARGB_8888).apply {
            for (y in 0..63) {
                val k = y / 4 * 4 / 64f
                val strength = if (p.dark) .9f else 1f
                val alpha = if (k < .58f) (1f-k*1.42f) * (if(stage==0) 24 else 163)
                            else (1f-k)*74f
                setPixel(0,y, rgba(if(k<.46f) colors[stage] else colors[(stage+1)%3],(alpha*strength).toInt()))
            }
        }
    }
    private val glow = Bitmap.createBitmap(64,64,Bitmap.Config.ARGB_8888).apply {
        for (y in 0..63) for (x in 0..63) {
            val r = sqrt((x-32f)*(x-32f)+(y-32f)*(y-32f))/32f
            val v = max(0f,1f-r)
            setPixel(x,y,rgba(spark,(v*v*158).toInt()))
        }
    }
    private val aura = RectF()
    private var start = 0.0
    private var before = 0f
    private var target = 0f
    private var burst = -5000.0
    private var grade = 0
    private var strike = -5000.0
    private var keyX = 0f
    private var pitch = 60
    private var intensity = 0f
    // A musical phrase can span several taps. Retain the lights of earlier
    // keys instead of teleporting the glow to the most recent note.
    private class Light {
        var start = -5000.0
        var lane = 0
        var strength = 0f
        var pitch = 0f
        var color = 0
    }
    private val lights = Array(8) { Light() }
    private var lastKey = 0
    private val shaft = Bitmap.createBitmap(26,64,Bitmap.Config.ARGB_8888).apply {
        for (x in 0..25) for (y in 0..63) {
            val side = 1f - abs(x-12.5f)/13f
            val beam = if (x==1 || x==24 || x==12) .91f else .16f + .44f * side
            setPixel(x,y,rgba(light, (beam * sin(y/64.0*Math.PI) * 145).toInt()))
        }
    }
    private val beamBounds = RectF()

    fun skyBlend(ms: Double): Int {
        val progress = mix(ms)
        // Move from day into dusk, or from night toward first light.
        return ((if (p.dark) 142 else 205) * progress * (2f-progress)).toInt()
    }

    private fun rgba(rgb: Int, a: Int) = (rgb and 0xffffff) or (a.coerceIn(0,255) shl 24)
    private fun mix(ms: Double): Float {
        val t = ((ms - start)/320.0).toFloat().coerceIn(0f,1f)
        return before + (target-before) * t * t * (3 - 2*t)
    }

    fun hit(ms: Double, count: Int, total: Int, stars: Int, lane: Int, note: Int, velocity: Int) {
        if (count != lastKey) {
            before = mix(ms)
            target = count.toFloat()/total
            start = ms
            lastKey = count
            val flare = lights[count and 7]
            flare.start = ms
            flare.lane = lane
            flare.pitch = ((note-35)/55f).coerceIn(0f,1f)
            flare.strength = .53f + velocity/270f
            flare.color = when (lane) {
                0 -> light
                1 -> spark
                2 -> middle
                else -> finale
            }
        }
        strike = ms
        keyX = lane * 52f + 26
        pitch = note
        intensity = .4f + velocity/212f
        if (stars > grade) {
            grade = stars
            burst = ms
        }
    }

    private fun Canvas.pixel(x: Float, y: Float, w: Int, h: Int, color: Int) {
        paint.color = color
        val l = round(x)
        val t = round(y)
        drawRect(l,t,l+w,t+h,paint)
    }
    private fun Canvas.star(x: Float,y: Float,n: Int,c: Int) {
        pixel(x-n,y,2*n+1,1,c)
        pixel(x,y-n,1,2*n+1,c)
    }
    private fun Canvas.cloud(x: Float, y: Float, n: Int, c: Int) {
        pixel(x,y,20*n,2*n,c)
        pixel(x+3*n,y-2*n,14*n,2*n,c)
        pixel(x+6*n,y-4*n,7*n,2*n,c)
        pixel(x-6*n,y+3*n,8*n,n,c)
    }
    private fun Canvas.comet(x: Float,y: Float,alpha: Int) {
        for(i in 0..8) pixel(x+i*3,y-i*2,4,1,rgba(light,alpha*(9-i)/12))
        star(x,y,2,rgba(white,alpha))
    }

    private fun Canvas.lightTrails(h: Float, ms: Double) {
        for (l in lights) {
            val t = ((ms-l.start)/1020).toFloat()
            if (t < 0f || t >= 1f) continue
            val a = (1-t) * l.strength
            val x = l.lane * 52f + 26
            val y = h*(.69f - (.32f + .31f*l.pitch) * t*(2-t))
            beamBounds.set(x-25,y-h*.33f,x+25,y+h*.19f)
            paint.alpha = (a*240).toInt()
            drawBitmap(shaft,null,beamBounds,paint)
            // Rising motes fan out of each played lane. Pitch controls height.
            for (j in -2..2) {
                val px = x+j*(6f+12f*t)
                val py = y - 16 + 8*j*j - (j and 1)*t*28
                val c = rgba(l.color,(235*a).toInt())
                pixel(px-1,py,3,7,c)
                star(px,py,if(j==0) 4 else 2,rgba(white,(225*a).toInt()))
            }
            val spread = 8f+t*83f
            for (dir in -1..1 step 2) {
                pixel(x+dir*spread-9,h*.82f-t*15,18,2,rgba(l.color,(a*209).toInt()))
                pixel(x+dir*spread-4,h*.82f-t*15+4,8,1,rgba(white,(a*182).toInt()))
            }
        }
    }

    fun paint(canvas: Canvas, h: Float, ms: Double) = with(canvas) {
        val progress = mix(ms)
        val sec = (ms * .001).toFloat()
        val stage = min(1,(progress*2).toInt())
        val f = progress*2-stage
        sky.set(0f,0f,208f,h)
        paint.alpha = ((1-f)*255).toInt()
        drawBitmap(skies[stage],null,sky,paint)
        if(f>0f) {
            paint.alpha = (f*255).toInt()
            drawBitmap(skies[stage+1],null,sky,paint)
        }
        lightTrails(h,ms)

        // A struck high note lights a higher part of the sky. A missed row has no pulse.
        val age = ((ms-strike)/570.0).toFloat()
        if (age >= 0f && age < 1f) {
            val y = h*(.69f-((pitch-36)/84f).coerceIn(0f,1f)*.45f-age*.14f)
            val r = 44+age*90
            aura.set(keyX-r,y-r,keyX+r,y+r)
            paint.alpha = (240*intensity*(1f-age)).toInt()
            drawBitmap(glow,null,aura,paint)
            for (i in 0..3) {
                val x = keyX + (i-1.5f)*(8+age*8)
                pixel(x,y-age*25+(i%2)*10,1,6,rgba(white,(155*(1f-age)).toInt()))
            }
        }
        if (scene==0 || scene==2) {
            val c = rgba(if(p.dark) light else white, if(p.dark) 30 else 148)
            for(i in 0..3) {
                val x = (sec*(4+i)+i*69+progress*48)%270-45
                cloud(x,h*(.12f+.089f*i),1+i%2,c)
            }
        }
        if (scene==4) {
            val phase = sec % 5.2f
            if (phase < 1.65f) comet(220-phase*142,phase*89+12,165)
        }
        if (scene==3) {
            // Moving pools of light along the rails.
            for(i in 0..4) {
                val x = (sec*73+i*53)%280-44
                pixel(x,h-53+i%2*4,25,1,rgba(0xffe6ad,145))
                pixel(x+12,h-53+i%2*4,10,1,rgba(white,180))
            }
        }

        val n = 16+(progress*15).roundToInt()
        for(i in 0 until n) {
            val depth = 1+i%2
            val phase = i*2.39f
            val wind = sin(phase+sec*(.65f+.19f*depth))
            val x = 7+(83*i)%193 + wind*7
            val y = (i*119f+sec*(10+4*depth))%h
            val alpha = (110+79*wind).toInt()
            when(scene) {
                0 -> star(x,h-y,depth,rgba(if(p.dark) white else spark,alpha))
                1 -> { // Petals rotate from edge-on to face-on.
                    pixel(x,y,depth+1,depth,rgba(0xff6694,155))
                    pixel(x+wind*depth,y-depth,depth+1,depth,rgba(0xffb6cf,205))
                }
                2 -> {
                    pixel(x-2,h-y-2,5,5,rgba(0xdfff77,alpha/4))
                    pixel(x,h-y,2,2,rgba(0xffe784,alpha+52))
                }
                3 -> pixel(x,h-y,depth,depth+1,rgba(0xffb553,alpha))
                4 -> star(x,(i*79f)%h,depth,rgba(if (i%2==0) light else white,alpha))
                else -> {
                    val snow = rgba(if (p.dark) white else 0x7ec5ff,alpha+50)
                    if(i%4==0) star(x,y,2,snow) else pixel(x,y,depth,depth,snow)
                }
            }
        }
        val dt = ((ms-burst)/1150).toFloat()
        if(dt in 0f..1f) {
            for (j in 0 until 16) {
                val angle = j * .3926991f
                val radius = (20 + 83*dt)*(if (j%2 == 0) 1f else .68f)
                star(104+cos(angle)*radius, h*.35f+sin(angle)*radius+dt*21,2,
                    rgba(if(j%2==0) white else spark,(235*(1-dt)).toInt()))
            }
            for(i in 0..grade) {
                val local = dt-i*.085f
                if(local>0f) comet(217-local*275+i*22,20+h*i*.12f+local*150,(220*(1-local)).toInt())
            }
        }
        paint.alpha = 255
    }
}
