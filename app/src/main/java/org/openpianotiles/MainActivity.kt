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
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.*
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import org.openpianotiles.core.Phase
import kotlinx.coroutines.delay

// Shared portrait width for the pixel layout. The four play lanes use window fractions.
internal const val UI_WIDTH = 424

class MainActivity : ComponentActivity() {
    private val model by viewModels<PianoModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        volumeControlStream = android.media.AudioManager.STREAM_MUSIC
        setContent {
            val prefs = model.settings
            val dark = prefs.mode == 1 || (prefs.mode == 2 && isSystemInDarkTheme())
            val colors = palettes[prefs.scene + if (dark) 6 else 0]
            SideEffect {
                val bars = WindowCompat.getInsetsController(window, window.decorView)
                bars.isAppearanceLightStatusBars = !dark
                bars.isAppearanceLightNavigationBars = !dark
            }
            val playing = model.game != null
            DisposableEffect(playing) {
                val bars = WindowCompat.getInsetsController(window, window.decorView)
                val types = WindowInsetsCompat.Type.systemBars()
                val oldMode = window.attributes.preferredDisplayModeId
                if (playing) {
                    // Pick the fastest native-resolution mode through 120 Hz.
                    // Restore the window preference on leaving the playfield.
                    val screen = window.decorView.display
                    if (screen != null) {
                        val current = screen.mode
                        val mode = screen.supportedModes.filter {
                            it.physicalWidth == current.physicalWidth &&
                            it.physicalHeight == current.physicalHeight && it.refreshRate <= 120.5f
                        }.maxByOrNull { it.refreshRate }
                        if (mode != null && mode.refreshRate >= 80f && current.refreshRate <= 120.5f)
                            window.attributes = window.attributes.apply { preferredDisplayModeId = mode.modeId }
                    }
                    bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    bars.hide(types)
                }
                onDispose {
                    if (playing) {
                        window.attributes = window.attributes.apply { preferredDisplayModeId = oldMode }
                        bars.show(types)
                        bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_DEFAULT
                    }
                }
            }
            val safe = if (playing) Modifier else Modifier.windowInsetsPadding(WindowInsets.safeDrawing).imePadding()
            BoxWithConstraints(Modifier.fillMaxSize().background(colors.bg).then(safe),contentAlignment=Alignment.Center) {
                val px = (constraints.maxWidth.toFloat() / UI_WIDTH).coerceAtMost(LocalDensity.current.density*1.35f)
                CompositionLocalProvider(LocalPalette provides colors, LocalDensity provides Density(px, 1f),
                    LocalEffects provides prefs.effects) {
                    Box(if (playing) Modifier.fillMaxSize() else Modifier.width(UI_WIDTH.dp).fillMaxHeight()) { App(model) }
                }
            }
        }
    }
    override fun onStart() { super.onStart(); model.show() }
    override fun onPause() { model.game?.pause(); super.onPause() }
    override fun onStop() { model.hide(); super.onStop() }
}

@Composable
private fun App(model: PianoModel) {
    val ctx = LocalContext.current
    val game = model.game
    var panel by rememberSaveable { mutableStateOf("") }
    var albums by rememberSaveable { mutableStateOf(false) }
    var chosen by rememberSaveable { mutableIntStateOf(-4) }
    val scroll = rememberLazyListState()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) model.importSong(uri)
    }
    val close = { panel = "" }
    val play: (Song) -> Unit = { close(); model.select(it) }
    LaunchedEffect(model.message) {
        model.message?.let {
            Toast.makeText(ctx,it,Toast.LENGTH_LONG).show()
            model.message = null
        }
    }
    BackHandler(enabled = panel.isNotEmpty() || game != null || model.busy) {
        when {
            model.busy || game?.rewinding == true -> Unit
            panel.isNotEmpty() -> close()
            game?.phase == Phase.PLAYING -> game.pause()
            game?.phase == Phase.READY && game.count > 0 -> game.pause()
            game != null -> model.leave()
        }
    }

    if (game != null) {
        key(game) { GameScreen(game,model::leave,model::reconnect) }
    } else {
        val library by model.library.collectAsState()
        Home(library,albums,{albums=it},chosen,{chosen=it},{panel=it},play,
            {picker.launch(arrayOf("*/*"))},scroll)
        when(panel) {
            "settings" -> SettingsPanel(model.settings,model::apply,close)
            "search","record" -> LibraryPanel(library,panel=="record",close,play)
        }
    }
    if (model.busy || (game != null && game.handle == 0L && !game.audioFailed)) {
        var show by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { delay(190); show=true }
        Box(Modifier.fillMaxSize().background(if (show) Color(0x71111a36) else Color.Transparent).clickable(
            remember { androidx.compose.foundation.interaction.MutableInteractionSource() },null) {},
            contentAlignment = Alignment.Center) {
            if (show) Label(if (game == null && model.library.value.songs.isEmpty()) "正在加载曲库" else "正在准备演奏",21,
                modifier = Modifier.pixelBox(theme.bg,theme.line).padding(20.dp))
        }
    }
}

@Composable
private fun GameScreen(g: Game, leave: () -> Unit, connect: () -> Unit) {
    val p = theme
    val paused = g.phase == Phase.PAUSED
    val won = g.phase == Phase.CLEAR
    val ready = g.phase == Phase.READY
    key(g.play,p.art) {
        AndroidView(factory = { Board(it,g,p) }, modifier = Modifier.fillMaxSize(),
            update = { g.phase; it.invalidate() })
    }
    key(g.play) { Hud(g) }
    if (g.audioFailed) {
        PopupFrame(leave) {
            Label("音频设备不可用",25)
            Gap(12)
            Label("请检查音频输出后重新连接",17,p.muted)
            Gap(20)
            Button("重新连接",R.drawable.ic_audio,{g.pause(); connect()},Modifier.fillMaxWidth(),true)
            Gap(10)
            Button("返回曲库",R.drawable.ic_list,leave,Modifier.fillMaxWidth())
        }
    } else if (!ready && g.phase != Phase.PLAYING && !g.rewinding) {
        val canContinue = g.play.canContinue
        PopupFrame({ if (paused) g.resume() else if (!canContinue) leave() }) {
            val title = when(g.phase) {
                Phase.PAUSED -> "演奏暂停"
                Phase.MISSED -> "漏掉黑块"
                Phase.WRONG -> "点错琴块"
                else -> "演奏完成"
            }
            Gap(6)
            Label(title,29)
            Gap(9)
            Label(g.song.title,19,p.muted)
            Gap(18)
            Stars(g.play.rating,45,true)
            Gap(13)
            Label("${g.chart.difficulty.label} · ${g.count} / ${g.play.total} 块",21)
            Gap(6)
            Label(when {
                won -> "全部完成，获得三星"
                canContinue -> "从第 ${g.count+1} 块接着弹，保留星星"
                !paused -> "本局继续机会已用完"
                else -> "历史最佳  ${g.best} 星"
            },16,p.muted)
            Gap(21)
            if(paused) {
                Button("继续演奏",R.drawable.ic_play,g::resume,Modifier.fillMaxWidth(),true,52,21)
                Gap(8)
            } else if (canContinue) {
                Button("继续演奏 · 剩 ${g.play.continuesLeft} 次",R.drawable.ic_play,g::continueRun,
                    Modifier.fillMaxWidth(),true,52,21)
                Gap(8)
            }
            Button("重新演奏",R.drawable.ic_play,g::retry,Modifier.fillMaxWidth(),!paused && !canContinue,50,20)
            Gap(8)
            Button("返回曲库",R.drawable.ic_list,leave,Modifier.fillMaxWidth(),height=50,font=20)
        }
    }
}
