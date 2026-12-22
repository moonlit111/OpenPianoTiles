package org.openpianotiles

import android.content.Context
import android.graphics.*
import android.os.Build
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils.blendARGB
import org.openpianotiles.core.Phase
import org.openpianotiles.core.Play
import org.openpianotiles.core.Tile
import kotlin.math.*

class Board(context: Context, private val game: Game, p: Palette) : View(context) {
    private val paint = Paint().apply { isFilterBitmap = false }
    private val stages = intArrayOf(R.drawable.stage_sky, R.drawable.stage_bloom, R.drawable.stage_grove,
        R.drawable.stage_rail, R.drawable.stage_night, R.drawable.stage_ice,
        R.drawable.stage_sky_dark, R.drawable.stage_bloom_dark, R.drawable.stage_grove_dark,
        R.drawable.stage_rail_dark, R.drawable.stage_night_dark, R.drawable.stage_ice_dark)
    private fun art(night: Boolean) = pixelBitmap(resources,stages[game.settings.scene + if (night) 6 else 0])
    private val backdrop = art(p.dark)
    private val opposite = if (game.settings.effects) art(!p.dark) else null
    private var stageHeight = 1f
    private val rail = p.secondary.toArgb()
    private val scene = if (game.settings.effects) SceneMotion(game.settings.scene, p) else null
    private var clearedAt = 0L
    private val frame = RectF()
    private lateinit var keyImage: Bitmap
    private val keyRect = RectF()
    private val dark = p.dark
    private val hot = p.hot.toArgb()
    private val base = p.mist.toArgb()
    private val body = if (dark) 0xff100c23.toInt() else 0xff17223e.toInt()
    private val edge = if (dark) hot else 0xff141934.toInt()
    private val rim = if (dark) 0xff6952ad.toInt() else 0xff445373.toInt()
    private val gradient = IntArray(12) { i ->
        (rail and 0xffffff) or ((12 + (11-i)*6) shl 24)
    }
    private val played = if (dark) 0xe63b3c47.toInt() else 0xe6474b53.toInt()
    private val particles = if (game.settings.effects) KeyParticles(hot,rail) else null
    private var warningAt = -1000L
    private var pointers = 0
    private var nextTone = 0
    private var struckAt = 0.0
    private var drawnAt = 0L

    init {
        isClickable = true
        keepScreenOn = true
        contentDescription = "四轨演奏区"
        if (Build.VERSION.SDK_INT >= 35) requestedFrameRate = 120f
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val i = event.actionIndex
        val id = event.getPointerId(i)
        when(event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                if (event.actionMasked == MotionEvent.ACTION_DOWN) pointers = 0
                val flag = 1 shl id
                if (pointers and flag != 0) return true
                pointers = pointers or flag
                val y = event.getY(i)
                val tile = game.tap(event.getX(i) / width, y / height, event.eventTime,drawnAt)
                if (tile == null && game.play.warning) warningAt = event.eventTime
                if (tile != null) {
                    struckAt = game.play.struckAt(game.count-1)
                    if (game.settings.haptics) performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                }
                if (tile != null && scene != null) {
                    val lane = tile.lane
                    val lead = tile.tones.first()
                    nextTone = 1
                    scene.hit(struckAt,game.count,game.play.total,game.play.rating,
                        lane,lead.pitch,lead.velocity)
                    particles?.strike(event.getX(i) * 208f / width, y * 208f / width,
                        event.eventTime, lead.velocity)
                    warningAt = -1000L
                }
                invalidate()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> pointers = pointers and (1 shl id).inv()
            MotionEvent.ACTION_CANCEL -> {
                pointers = 0
                game.pause()
            }
        }
        return true
    }

    private fun Canvas.box(x: Float, y: Float, w: Float, h: Float, color: Int) {
        paint.color = color
        drawRect(x,y,x+w,y+h,paint)
    }
    private fun makeKey(height: Int): Bitmap {
        val image = Bitmap.createBitmap(50,height,Bitmap.Config.ARGB_8888)
        val h = height.toFloat()
        with(Canvas(image)) {
            box(2f,0f,46f,h,edge)
            box(0f,2f,50f,h-4,edge)
            box(1f,2f,48f,h-4,body)
            box(2f,1f,46f,h-2,body)
            box(2f,2f,46f,2f,rim)
        }
        return image
    }

    private fun Canvas.tile(lane: Int, top: Float, bottom: Float, first: Boolean, accent: Int) {
        val x = lane * 52f + 1
        keyRect.set(x,top,x+50,bottom)
        paint.alpha = 255
        drawBitmap(keyImage,null,keyRect,paint)
        if (first) box(x+2,bottom-4,46f,3f,accent)
    }

    private fun Canvas.playIcon(lane: Int, center: Float, bounce: Float) {
        val x = lane * 52f + 22 + bounce
        for (i in 0..5) box(x+2*i,center-8+1.5f*i,2f,16-3f*i,hot)
    }

    private fun Canvas.ribbon(tile: Tile, top: Float, bottom: Float, color: Int, iconY: Float?) {
        val x = tile.lane * 52f + 1
        val h = bottom-top
        box(x+2,top,46f,h,edge)
        box(x,top+2,50f,h-4,edge)
        box(x+2,top+2,46f,h-4,body)
        val band = (h-4)/gradient.size
        for (i in gradient.indices) box(x+2,top+2+i*band,46f,band,gradient[i])
        box(x+2,top+2,46f,2f,color)
        box(x+3,bottom-6,44f,4f,color)
        // Anchor stripes to the moving key and skip the off-screen length.
        val stripe = (color and 0xffffff) or 0x79000000
        var y = bottom - 15f
        if (y > stageHeight) y -= ceil((y-stageHeight)/14f)*14f
        while (y > max(top+10,-2f)) {
            if (iconY == null || abs(y+1-iconY) > 14f) box(x+11,y,28f,2f,stripe)
            y -= 14f
        }
    }

    private fun Canvas.pressed(lane: Int, top: Float, bottom: Float, fade: Float) {
        if (fade <= 0f) return
        val x = lane * 52f + 3
        val fill = (played and 0xffffff) or (((played ushr 24)*fade).toInt() shl 24)
        // Non-overlapping steps keep the translucent fill even at the corners.
        box(x+2,top,42f,2f,fill)
        box(x,top+2,46f,bottom-top-4,fill)
        box(x+2,bottom-2,42f,2f,fill)
    }

    // Precompute once per board. The forest's green is its secondary accent.
    private class RibbonColors(p: Palette) {
        private val forest = p.art == R.drawable.pic_grove || p.art == R.drawable.pic_grove_dark
        private val light = (if (forest) p.secondary else p.hot).toArgb()
        private val deep = (if (forest) p.secondShade else p.deep).toArgb()
        private val shadow = blendARGB(deep,0xff1c1038.toInt(),.19f)
        val bands = IntArray(14) { i -> blendARGB(shadow,light,i*.042f) }
        val fill = light and 0xffffff
        val rim = shadow and 0xffffff
        val crest = blendARGB(light,Color.WHITE,.45f)
        val middle = blendARGB(light,Color.WHITE,.25f)
        val lower = blendARGB(light,Color.WHITE,.12f)
        val glint = blendARGB(light,Color.WHITE,.85f)
    }
    private val ribbonColors = RibbonColors(p)

    // The key moves down beneath a rounded front near the tap. The reveal
    // advances in key coordinates even after the finger has lifted.
    private fun Canvas.litRibbon(lane: Int, top: Float, bottom: Float, contact: Float, age: Float) {
        val x = lane*52f + 1
        val advance = min(stageHeight*.115f, (bottom-top)*.23f)
        val rise = if (particles == null) 1f else (age/125f).coerceIn(0f,1f)
        val front = round(contact - advance * rise*(2-rise)).coerceAtMost(bottom-4)
        val remaining = front-top
        val fade = if (remaining >= 0f) 1f else (1f+remaining/(stageHeight*.16f)).coerceIn(.18f,1f)
        val alpha = (fade*255).roundToInt() shl 24
        val colors = ribbonColors
        val fill = alpha or colors.fill
        save()
        clipRect(x,top,x+50,bottom)
        if (remaining > 0f) {
            val band = (bottom-top)/colors.bands.size
            for (j in colors.bands.indices) {
                val y = top+j*band
                if (y >= front) break
                if (y+band < 0) continue
                box(x,y,50f,min(front,top+(j+1)*band)-y,colors.bands[j])
            }
        }
        val baseY = max(front,top)
        box(x,baseY,50f,bottom-baseY,fill)
        val rim = ((100*fade).toInt() shl 24) or colors.rim
        box(x,top,2f,bottom-top,rim)
        box(x+48,top,2f,bottom-top,rim)
        if (remaining >= 0f) {
            // Pixel steps across the crest. Use a soft highlight only where
            // the advancing face meets the still unplayed section.
            for (j in 0 until 12) {
                val dx = abs(2*j-11)
                val y = front + dx*dx/24 - 5
                box(x+1+j*4,y,4f,6f,colors.crest)
                box(x+1+j*4,y+6,4f,4f,colors.middle)
                box(x+1+j*4,y+10,4f,6f,colors.lower)
                if (dx <= 5) box(x+1+j*4,y,4f,1f,colors.glint)
            }
        }
        restore()
        if (remaining > 0f) particles?.sustain(this,x+25,front,age)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) = prepare(w,h)

    private fun prepare(w: Int, hPixels: Int) {
        if (w <= 0 || hPixels <= 0) return
        game.play.setViewport(hPixels)
        val h = hPixels * 208f / w
        stageHeight = h
        // Keep the entire 208 px panorama. Extra height comes from the
        // painted sky, always anchored to the landscape at the bottom.
        val scale = max(1f, h / backdrop.height)
        val left = (208f - backdrop.width*scale)*.5f
        frame.set(left,h-backdrop.height*scale,208f-left,h)
        keyImage = makeKey(max(1,(stageHeight * Play.HEIGHT).roundToInt()))
    }

    override fun onDraw(canvas: Canvas) {
        if (!::keyImage.isInitialized) return
        val now = drawingTime.takeIf { it > 0 } ?: SystemClock.uptimeMillis()
        drawnAt = now
        game.tick(now)
        val play = game.play
        val t = play.time(now)
        val failed = play.phase == Phase.MISSED || play.phase == Phase.WRONG
        val failAge = if (failed && game.settings.effects) (now-game.failureAt).coerceAtLeast(0)
                      else Game.FAILURE_MS
        // Rewind only the drawing. Sound, judgment and score stay frozen.
        val position = play.chart.position(t)
        val pos = if (failed) {
            val target = play.chart.position(play.current!!.time.toDouble())
            val u = (failAge.toDouble()/Game.REWIND_MS).coerceIn(0.0,1.0)
            position + (target-position)*u*u*(3-2*u)
        } else position
        val ready = play.phase == Phase.READY
        val running = play.phase == Phase.PLAYING
        val h = stageHeight
        val size = h * Play.HEIGHT
        if (scene != null) {
            if (play.phase == Phase.CLEAR && clearedAt == 0L) clearedAt = now
            if (running && play.count > 0) {
                val tile = play.chart.tiles[play.count-1]
                while (nextTone < tile.tones.size && tile.tones[nextTone].offset <= t-struckAt) {
                    val tone = tile.tones[nextTone++]
                    if (tone.offset > 0) {
                        scene.hit(t,play.count,play.total,play.rating,tile.lane,tone.pitch,tone.velocity)
                    }
                }
            }
        }
        val bounce = if (ready && game.settings.effects) round(2f*sin((now%1150)*.005464f)) else 0f
        val warn = if (play.warning) ((now - warningAt) / 280f).coerceIn(0f,1f) else 1f
        val accent = if (warn < 1f) 0xffff776c.toInt() else hot
        canvas.save()
        canvas.clipRect(0,0,width,height)
        canvas.scale(width / 208f, width / 208f)
        val tail = if (clearedAt > 0) (now-clearedAt).coerceIn(0L,1550L) else 0L
        // Static pixel textures stay on the GPU. Animate only the blend and
        // overlays, using the same display frame time as the moving keys.
        canvas.drawColor(base)
        paint.alpha = if (dark) 209 else 204
        canvas.drawBitmap(backdrop,null,frame,paint)
        if (scene != null && opposite != null) {
            paint.alpha = scene.skyBlend(t + tail)
            if (paint.alpha > 0) canvas.drawBitmap(opposite,null,frame,paint)
            scene.paint(canvas,frame.bottom,t + tail)
        }
        canvas.drawColor(if (dark) 0x11aeb5ff else 0x26ffffff)
        for(i in 1..3) canvas.box(i*52f-.5f,0f,1f,h,if(dark) 0x37b99ae4 else 0x305b688f)
        canvas.clipRect(0f,0f,208f,h)
        val target = h * Play.STRIKE
        if (!failed && warn < 1f && game.settings.effects) canvas.translate(sin(warn*19f)*2f*(1-warn),0f)
        // Stop at the first fully scrolled trail, regardless of tap density.
        for (k in play.count-1 downTo game.firstInRun) {
            if (failed || ready) break
            val tile = play.chart.tiles[k]
            val bottom = play.bottom(tile,pos)*h
            val top = play.top(tile,pos)*h
            if (top >= h) break
            val age = ((t-play.struckAt(k))/game.speed).toFloat() + tail
            if (tile.isLong) {
                canvas.litRibbon(tile.lane,top,bottom,play.contact(k)*h,age)
            } else {
                val fade = if (game.settings.effects) ((220f-age)/180f).coerceIn(0f,1f) else 1f
                canvas.pressed(tile.lane,top,bottom,fade)
            }
        }
        for(k in play.count until play.total) {
            val b = play.chart.tiles[k]
            val bottom = play.bottom(b,pos)*h
            if(bottom <= 0) break
            val first = k == play.count
            val top = play.top(b,pos)*h
            val center = bottom-min(size,bottom-top)*.5f
            if (b.isLong) canvas.ribbon(b,top,bottom,if (first) accent else rail,if (first && ready) center else null)
            else canvas.tile(b.lane,top,bottom,first,accent)
            if (first && ready) canvas.playIcon(b.lane,center,bounce)
            if (first && failed) {
                val pulse = ((failAge-Game.REWIND_MS)/210f).coerceIn(0f,1f)
                val alpha = 72 + (110*sin(PI*pulse)).toInt()
                canvas.box(b.lane*52f+2,top+2,48f,bottom-top-5,(alpha shl 24) or 0xff5958)
            }
            if (first && running) {
                if (top >= h-5) canvas.box(b.lane*52f+2,h-5,48f,5f,accent)
                val distance = abs(center-target) / size
                if (distance < .5f && target in top..bottom) {
                    val w = 3f + (1f-2f*distance)*5f
                    canvas.box(b.lane*52f,target-2,w,4f,hot)
                    canvas.box(b.lane*52f+52-w,target-2,w,4f,hot)
                }
            }
        }
        if (running || clearedAt > 0L) particles?.draw(canvas,now)
        canvas.restore()
        paint.alpha = 255
        if (running || game.rewinding || (clearedAt > 0L && tail < 1550L)) postInvalidateOnAnimation()
        else if (ready && game.settings.effects) postInvalidateDelayed(65)

    }
}
