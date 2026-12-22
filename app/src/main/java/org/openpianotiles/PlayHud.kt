package org.openpianotiles

import androidx.compose.animation.core.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.*

private val starWidths = intArrayOf(1,1,3,3,5,9,13,9,5,3,3,1,1)

@Composable
private fun ProgressStar(index: Int, earned: Boolean, progress: State<Float>, motion: Boolean) {
    val glint = remember { Animatable(1f) }
    LaunchedEffect(earned,motion) {
        if (earned && motion) {
            glint.snapTo(0f)
            glint.animateTo(1f,tween(490,easing=LinearEasing))
        } else glint.snapTo(1f)
    }
    // Cache a four-point, stepped silhouette. Clip only the gold layer as
    // progress changes so quick hits don't restart the whole star animation.
    Spacer(Modifier.size(23.dp).drawWithCache {
        val unit = size.width/15f
        val path = Path().apply {
            for (i in starWidths.indices) {
                val right = (15+starWidths[i])*.5f*unit
                if (i==0) moveTo(right,unit) else lineTo(right,(i+1)*unit)
                lineTo(right,(i+2)*unit)
            }
            for (i in starWidths.indices.reversed()) {
                val left = (15-starWidths[i])*.5f*unit
                lineTo(left,(i+2)*unit)
                lineTo(left,(i+1)*unit)
            }
            close()
        }
        val gold = Brush.verticalGradient(listOf(Color(0xfffff3ad),Color(0xffffcf48),Color(0xfff38d22)))
        val border = Stroke(unit*1.6f)
        onDrawBehind {
            val t = glint.value
            val light = if (t < 1f) sin(PI*t).toFloat() else 0f
            val pop = if (t < .68f) sin(PI*t/.68).toFloat() else 0f
            val fill = (progress.value*3-index).coerceIn(0f,1f)
            scale(1f+.6f*pop) {
                drawPath(path,Color(0xff3a294c),style=border)
                drawPath(path,Color(0xff827f9f))
                if (fill > 0f) clipRect(right=size.width*fill) {
                    drawPath(path,gold)
                }
                if (light > 0) drawPath(path,Color.White,alpha=light)
            }
            if (light > 0f) {
                val distance = size.width*(.43f+.48f*t)
                for (i in 0..3) {
                    val x = if ((i and 1) == 0) distance else -distance
                    val y = if (i < 2) distance else -distance
                    val c = center + Offset(x,y)*.77f
                    drawLine(Color.White,c-Offset(unit*2,0f),c+Offset(unit*2,0f),unit,alpha=light)
                    drawLine(Color(0xffffdc61),c-Offset(0f,unit*2),c+Offset(0f,unit*2),unit,alpha=light)
                }
            }
        }
    })
}

@Composable
private fun KeyCount(count: Int, motion: Boolean) {
    val bounce = remember { Animatable(0f) }
    LaunchedEffect(count,motion) {
        // Restart on each hit, including fast runs where the last jump is still settling.
        if (count > 0 && motion) {
            bounce.snapTo(.38f)
            bounce.animateTo(0f,keyframes {
                durationMillis = 175
                .38f at 0 using LinearOutSlowInEasing
                1f at 45 using FastOutSlowInEasing
                -.13f at 130 using LinearOutSlowInEasing
                0f at 175
            })
        } else bounce.snapTo(0f)
    }
    Box(Modifier.graphicsLayer {
        val jump = bounce.value
        scaleX = 1f + jump*.13f
        scaleY = 1f + jump*.20f
        translationY = -jump * 7.dp.toPx()
    },contentAlignment=Alignment.Center) {
        val size = if (count >= 10000) 30 else 38
        val text = count.toString()
        BasicText(text,Modifier.clearAndSetSemantics {},style=TextStyle(Color(0xff432342),size.sp,fontFamily=pixel,
            drawStyle=Stroke(3.4f*androidx.compose.ui.platform.LocalDensity.current.density),
            shadow=Shadow(Color(0xff48263e),Offset(0f,4f))))
        Label(text,size,Color(0xffff8255))
    }
}

@Composable
internal fun Hud(g: Game) {
    val count = g.count
    val motion = g.settings.effects
    val progress = animateFloatAsState(count.toFloat()/g.play.total,
        tween(if (count == 0 || !motion) 0 else 100),label="progress")
    Column(Modifier.fillMaxWidth()
        .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
        .padding(top=10.dp),horizontalAlignment=Alignment.CenterHorizontally) {
        Box(Modifier.height(46.dp),contentAlignment=Alignment.Center) { KeyCount(count,motion) }
        Row(Modifier.semantics { contentDescription = "${g.play.rating} 颗星" },
            horizontalArrangement=Arrangement.spacedBy(5.dp)) {
            repeat(3) { i -> ProgressStar(i,i < g.play.rating,progress,motion) }
        }
    }
}
