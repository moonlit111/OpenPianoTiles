package org.openpianotiles

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import androidx.compose.ui.semantics.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.animation.core.*
import android.content.res.Resources
import android.graphics.BitmapFactory
import android.graphics.Bitmap
import android.util.SparseArray
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily

val pixel = FontFamily(Font(R.font.fusion))
val theme: Palette @Composable get() = LocalPalette.current
val LocalEffects = staticCompositionLocalOf { true }

// These are a finite set of tiny nodpi sprites, shared by Compose and the playfield.
private val sprites = SparseArray<Bitmap>()
fun pixelBitmap(res: Resources, id: Int): Bitmap = sprites[id]
    ?: BitmapFactory.decodeResource(res,id).also { sprites.put(id,it) }

@Composable
fun Modifier.arrive(key: Any = Unit, distance: Int = 12, delay: Int = 0, pop: Boolean = false): Modifier {
    if (!LocalEffects.current) return this
    val progress = remember(key) { Animatable(0f) }
    LaunchedEffect(progress) { progress.animateTo(1f, tween(210,delay,FastOutSlowInEasing)) }
    return graphicsLayer {
        val t = progress.value
        alpha = .25f + .75f*t
        translationY = distance.dp.toPx() * (1f-t)
        if (pop) {
            scaleX = 1f + (1f-t) * (1f-t) * (2.4f*t-.42f)
            scaleY = scaleX
        }
    }
}

@Composable
fun Label(text: String, size: Int, color: Color = theme.ink, modifier: Modifier = Modifier,
          shadow: Shadow? = null, lines: Int = 1, align: TextAlign = TextAlign.Start) {
    BasicText(text, modifier, style = TextStyle(color, size.sp, fontFamily = pixel,
        shadow = shadow, textAlign = align), maxLines = lines, overflow = TextOverflow.Ellipsis)
}

@Composable
fun Picture(id: Int, modifier: Modifier, tint: Color? = null) {
    val resources = LocalContext.current.resources
    val image = remember(id) { pixelBitmap(resources,id).asImageBitmap() }
    Image(image, null, modifier, contentScale = ContentScale.FillBounds,
        colorFilter = tint?.let { ColorFilter.tint(it) }, filterQuality = FilterQuality.None)
}
@Composable
fun Icon(id: Int, size: Int, tint: Color? = null) = Picture(id, Modifier.size(size.dp), tint)

@Composable
fun Stars(n: Int, size: Int = 19, animate: Boolean = false) {
    Row(Modifier.semantics { contentDescription = "$n 颗星" }, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        repeat(3) { index ->
            if (index >= n) Icon(R.drawable.ic_empty, size, theme.faint)
            else if (!animate) Icon(R.drawable.ic_rating,size)
            else key(index) {
                Picture(R.drawable.ic_rating, Modifier.size(size.dp)
                    .arrive(distance=8,delay=if (size>25) 90+index*85 else 0,pop=true))
            }
        }
    }
}

@Composable
fun Modifier.action(name: String, click: () -> Unit): Modifier {
    val interactions = remember { MutableInteractionSource() }
    val down by interactions.collectIsPressedAsState()
    val moving = LocalEffects.current
    val press = animateFloatAsState(if(down) 1f else 0f, tween(if (down) 50 else 120),label="press")
    return this.semantics { contentDescription = name }
        .clickable(interactions, null, role = Role.Button, onClick = click)
        .graphicsLayer {
            val amount = press.value
            alpha = 1f-.22f*amount
            if (moving) {
                scaleX = 1f-.032f*amount
                scaleY = scaleX
                translationY = 2.dp.toPx()*amount
            }
        }
}

// Step each corner by two screen pixels in the design grid.
fun Modifier.pixelBox(fill: Color, edge: Color, shade: Color? = null) = drawBehind {
    val u = 2.6.dp.toPx()
    fun band(color: Color, x: Float, y: Float, right: Float, bottom: Float) {
        drawRect(color, Offset(x,y), Size(size.width - x - right, size.height - y - bottom))
    }
    fun plate(c: Color, d: Float) {
        band(c, d + 2*u, d, d + 2*u, d)
        band(c, d + u, d + u, d + u, d + u)
        band(c, d, d + 2*u, d, d + 2*u)
    }
    plate(edge, 0f)
    plate(fill, u)
    if (shade != null) {
        band(Color.White.copy(.47f), 3*u, u, 3*u, size.height - u*2.35f)
        band(shade, 3*u, size.height - u*2.65f, 3*u, u)
        band(shade, 2*u, size.height - u*3.65f, 2*u, u*2.4f)
    }
}

@Composable
fun Button(text: String, icon: Int, click: () -> Unit, modifier: Modifier = Modifier,
           primary: Boolean = false, height: Int = 45, font: Int = 18,
           name: String = text, danger: Boolean = false) {
    val p = theme
    val fill = if (danger) Color(0xffffa29a) else if (primary) p.hot else p.secondary
    val shade = if (danger) Color(0xffd95360) else if (primary) p.deep else p.secondShade
    Row(modifier.height(height.dp).action(name, click).pixelBox(fill,p.line,shade)
        .padding(horizontal = if (text.isEmpty()) 9.dp else 12.dp).padding(bottom = 3.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
        if (icon != 0) Icon(icon, if (text.isEmpty()) font else font-2, p.line)
        if (text.isNotEmpty()) {
            if (icon != 0) Spacer(Modifier.width(5.dp))
            Label(text, font, p.line)
        }
    }
}

@Composable
fun PopupFrame(close: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val p = theme
    val source = remember { MutableInteractionSource() }
    Box(Modifier.fillMaxSize().background(Color(0xb0090b24)).clickable(source,null,onClick = close)
        .padding(horizontal = 15.dp, vertical = 12.dp), contentAlignment = Alignment.Center) {
        Column(Modifier.fillMaxWidth().arrive(distance=20).clickable(remember { MutableInteractionSource() }, null) {}
            .background(p.bg).border(3.dp, p.line).padding(4.dp).border(2.dp, p.secondary)
            .padding(5.dp).border(2.dp, p.card).padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally, content = content)
    }
}

@Composable
fun Head(title: String, icon: Int, close: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(47.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, 25, if (icon == R.drawable.ic_rating || icon == R.drawable.ic_gear) null else theme.accent)
        Spacer(Modifier.width(7.dp))
        Label(title, 25, modifier = Modifier.weight(1f))
        Button("", R.drawable.ic_close, close, Modifier.width(39.dp), height=39, name="关闭", danger=true)
    }
}
@Composable fun Gap(height: Int) = Spacer(Modifier.height(height.dp))
@Composable fun Space(width: Int) = Spacer(Modifier.width(width.dp))
@Composable fun Line() = Box(Modifier.fillMaxWidth().height(1.dp).background(theme.border))
