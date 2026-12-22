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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import kotlin.math.roundToInt
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import org.openpianotiles.core.Difficulty

internal val Difficulty.label get() = when (this) {
    Difficulty.EASY -> "简单"
    Difficulty.STANDARD -> "标准"
    Difficulty.HARD -> "困难"
    Difficulty.EXPERT -> "专家"
}

@Composable
private fun DifficultySetting(current: Difficulty, select: (Difficulty) -> Unit) {
    val p = theme
    Row(Modifier.fillMaxWidth().height(36.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(R.drawable.ic_list,18,p.accent)
        Space(7)
        Label("谱面难度",19)
        Spacer(Modifier.weight(1f))
        Label("合并阈值 ${current.mergeMs} ms",16,p.accent)
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        for (level in Difficulty.entries) {
            val active = current == level
            Box(Modifier.weight(1f).height(41.dp)
                .semantics { selected = active }
                .action("难度 · ${level.label}，合并阈值 ${level.mergeMs} 毫秒") { select(level) }
                .pixelBox(if (active) p.hot else p.card,p.line,if (active) p.deep else null),
                contentAlignment = Alignment.Center) {
                Label(level.label,17,if (active) p.line else p.muted)
            }
        }
    }
}

@Composable
fun SettingsPanel(settings: Settings, change: (Settings) -> Unit, close: () -> Unit) {
    val p = theme
    val latest by rememberUpdatedState(settings)
    PopupFrame(close) {
        Head("游戏设置", R.drawable.ic_gear,close)
        Gap(5)
        Column(Modifier.weight(1f,fill=false).verticalScroll(rememberScrollState())) {
            Row(Modifier.fillMaxWidth().background(p.line).padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                listOf("浅色","深色","系统").forEachIndexed { i, s ->
                    val active = settings.mode == i
                    val ink = if(active) p.line else p.muted
                    Row(Modifier.weight(1f).height(41.dp).action(s) {change(settings.copy(mode=i))}
                        .pixelBox(if(active) p.hot else p.card,p.line,if(active) p.deep else null),
                        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        Icon(listOf(R.drawable.ic_sun,R.drawable.ic_moon,R.drawable.ic_auto)[i],18,ink)
                        Space(5)
                        Label(s,18,ink)
                    }
                }
            }
            Gap(6)
            repeat(2) { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    repeat(3) { column ->
                        val i = row * 3 + column
                        val active = settings.scene == i
                        Column(Modifier.weight(1f).action(scenes[i]) { change(settings.copy(scene=i)) }
                            .background(if(active) p.secondary else p.card)
                            .border(2.dp,if(active) p.secondary else p.border).padding(2.dp),
                            horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.fillMaxWidth().height(44.dp).clipToBounds()) {
                                Picture(palettes[i+if(p.dark) 6 else 0].art,
                                    Modifier.fillMaxWidth().requiredHeight(101.dp))
                                if (active) Box(Modifier.align(Alignment.TopEnd).background(p.secondary).padding(5.dp)) {
                                    Icon(R.drawable.ic_check,15,p.line)
                                }
                            }
                            Gap(3)
                            Label(scenes[i],16,if(active) p.line else p.ink)
                            Gap(3)
                        }
                    }
                }
                Gap(5)
            }
            Column(Modifier.fillMaxWidth().pixelBox(p.card,p.border).padding(horizontal=14.dp,vertical=8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(R.drawable.ic_audio,18, p.accent)
                    Space(7)
                    Label("琴音音量",19)
                    Spacer(Modifier.weight(1f))
                    Label("${settings.volume}%",19,p.accent)
                }
                Row(Modifier.fillMaxWidth().height(40.dp).semantics {
                    contentDescription = "琴音音量"
                    setProgress { change(settings.copy(volume=it.roundToInt().coerceIn(0,100))); true }
                    progressBarRangeInfo = ProgressBarRangeInfo(settings.volume.toFloat(),0f..100f,19)
                }.pointerInput(Unit) {
                    awaitEachGesture {
                        var down = awaitFirstDown()
                        while(true) {
                            val v = (down.position.x / size.width * 20).roundToInt().coerceIn(0,20)*5
                            if (v != latest.volume) change(latest.copy(volume=v))
                            down.consume()
                            val event = awaitPointerEvent()
                            down = event.changes.firstOrNull { it.id == down.id && it.pressed } ?: break
                        }
                    }
                }.padding(vertical=7.dp).background(p.line).padding(3.dp),
                    horizontalArrangement=Arrangement.spacedBy(2.dp)) {
                    repeat(20) { k ->
                        val on = k * 5 < settings.volume
                        Column(Modifier.weight(1f).fillMaxHeight().background(if(on) p.secondary else p.faint.copy(.43f)),
                            verticalArrangement = Arrangement.Bottom) {
                            if(on) Box(Modifier.fillMaxWidth().height(4.dp).background(p.secondShade))
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().height(42.dp),verticalAlignment = Alignment.CenterVertically) {
                    Icon(R.drawable.ic_list,18,p.accent)
                    Space(7)
                    Label("钢琴余音",19)
                    Spacer(Modifier.weight(1f))
                    listOf("短","自然","长").forEachIndexed { i, label ->
                        val on = settings.resonance == i
                        Box(Modifier.width(54.dp).height(36.dp)
                            .action("余音 · "+label) { change(settings.copy(resonance=i)) }
                            .pixelBox(if(on) p.secondary else p.card,p.line,if(on) p.secondShade else null),
                            contentAlignment=Alignment.Center) {
                            Label(label,16,if (on) p.line else p.muted)
                        }
                    }
                }
                Gap(3)
                Line()
                RateSetting("音乐速度",speeds,settings.speed) { change(settings.copy(speed=it)) }
                RateSetting("画面速度",scrollSpeeds,settings.scroll) { change(settings.copy(scroll=it)) }
                Label("每首曲子匀速下落，调整画面倍率不影响音乐",14,p.muted)
                Gap(5)
                Line()
                DifficultySetting(settings.difficulty) { change(settings.copy(difficulty=it)) }
                PreferenceSwitch("节拍对齐", R.drawable.ic_list, settings.alignBeats) {
                    change(settings.copy(alignBeats=!settings.alignBeats))
                }
                Label("微调点击时机，关闭后保留原节奏",14,p.muted)
                Gap(4)
                PreferenceSwitch("密集段减键", R.drawable.ic_speed, settings.assist) {
                    change(settings.copy(assist=!settings.assist))
                }
                Line()
                PreferenceSwitch("击键触感", R.drawable.ic_audio, settings.haptics) {
                    change(settings.copy(haptics=!settings.haptics))
                }
                PreferenceSwitch("动态背景与特效", R.drawable.ic_star, settings.effects) {
                    change(settings.copy(effects=!settings.effects))
                }
            }
        }
        Gap(7)
        Button("完成",R.drawable.ic_check,close,Modifier.fillMaxWidth(),true,45,21)
    }
}

@Composable
private fun PreferenceSwitch(label: String, icon: Int, checked: Boolean, toggle: () -> Unit) {
    val p = theme
    Row(Modifier.fillMaxWidth().height(44.dp).action(label,toggle), verticalAlignment=Alignment.CenterVertically) {
        Icon(icon,18,p.accent)
        Space(7)
        Label(label,19)
        Spacer(Modifier.weight(1f))
        val knob = animateFloatAsState(if(checked) 31f else 0f,tween(150),label=label)
        Box(Modifier.size(67.dp,36.dp).pixelBox(if(checked) p.secondShade else p.faint,p.line)
            .padding(3.dp).semantics { stateDescription = if(checked) "开" else "关" }) {
            Box(Modifier.size(30.dp).graphicsLayer { translationX = knob.value.dp.toPx() }
                .background(Color(0xfffff7e5)).border(2.dp,p.line))
        }
    }
}

@Composable
private fun RateSetting(name: String, rates: List<Float>, index: Int, change: (Int) -> Unit) {
    val p = theme
    Row(Modifier.height(44.dp),verticalAlignment=Alignment.CenterVertically) {
        Icon(R.drawable.ic_speed,18,p.accent)
        Space(7)
        Label(name,19)
        Spacer(Modifier.weight(1f))
        Button("",R.drawable.ic_minus,{if(index>0) change(index-1)},
            Modifier.width(40.dp).alpha(if(index==0) .45f else 1f),height=39,name="${name}减速")
        Label("${rates[index]} ×",17,modifier=Modifier.width(76.dp),align=TextAlign.Center)
        Button("",R.drawable.ic_plus,{if(index<rates.lastIndex) change(index+1)},
            Modifier.width(40.dp).alpha(if(index==rates.lastIndex) .45f else 1f),height=39,name="${name}加速")
    }
}
