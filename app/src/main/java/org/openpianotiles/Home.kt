package org.openpianotiles

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import androidx.compose.ui.semantics.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.geometry.Offset
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween

@Composable
private fun Tab(id: Int, text: String, selected: Boolean, click: () -> Unit) {
    val p = theme
    val progress = animateFloatAsState(if(selected) 1f else 0f, tween(if(LocalEffects.current) 160 else 0), label="tab")
    Row(Modifier.height(56.dp).action(text,click).drawBehind {
        val w = size.width * progress.value
        drawRect(p.accent, Offset((size.width-w)/2,size.height-4.dp.toPx()),
            androidx.compose.ui.geometry.Size(w,4.dp.toPx()))
    }.padding(horizontal=3.dp), verticalAlignment=Alignment.CenterVertically) {
        Icon(id,19, if(selected) p.accent else p.muted)
        Space(5)
        Label(text,20, if(selected) p.ink else p.muted)
    }
}

@Composable
fun SongRow(song: Song, play: (Song) -> Unit, small: Boolean = false) {
    val p = theme
    Column(Modifier.fillMaxWidth().padding(horizontal=if(small) 0.dp else 19.dp)) {
        Row(Modifier.fillMaxWidth().height(if(small) 60.dp else 65.dp)
            .action("演奏 "+song.title) { play(song) }, verticalAlignment = Alignment.CenterVertically) {
            Picture(covers[song.cover],Modifier.size(if(small) 43.dp else 46.dp).border(2.dp,p.line))
            Space(10)
            Column(Modifier.weight(1f)) {
                Label(song.title, if(small) 18 else 19)
                Gap(2)
                val info = if (song.id.startsWith("echo_") && song.artist.endsWith(" · Piano Echoes"))
                    song.artist.substringBefore(" · ") + " · 钢琴"
                    else song.artist
                Label(info,15,p.muted)
            }
            Space(5)
            Stars(song.best,if (small) 15 else 16)
            Space(13)
            Icon(R.drawable.ic_play,17,p.accent)
            Space(4)
        }
        Line()
    }
}

@Composable
private fun AlbumStrip(shelves: List<Shelf>, chosen: Shelf, change: (Int) -> Unit, play: (Song) -> Unit) {
    val p = theme
    LazyRow(Modifier.fillMaxWidth().arrive(), contentPadding = PaddingValues(horizontal=19.dp, vertical=12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(shelves, key = { it.album.id }) { shelf ->
            val a = shelf.album
            val selected = a == chosen.album
            Column(Modifier.width(86.dp).action(a.title) { change(a.id) },
                horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(86.dp).background(if(selected) p.accent else p.border).padding(4.dp)) {
                    Picture(covers[a.cover], Modifier.fillMaxSize())
                    if (selected) Box(Modifier.align(Alignment.BottomEnd).background(p.secondary)
                        .border(2.dp,p.line).padding(5.dp)) { Icon(R.drawable.ic_check,14,p.line) }
                }
                Gap(5)
                Label(a.title,14,if(selected) p.accent else p.ink)
            }
        }
    }
    Column(Modifier.padding(horizontal=19.dp).arrive(chosen.album.id).background(p.card).border(3.dp,p.line)
        .padding(horizontal=11.dp, vertical=9.dp)) {
        Row(horizontalArrangement=Arrangement.spacedBy(5.dp)) {
            repeat(16) { n -> Box(Modifier.weight(1f).height(5.dp).background(if (n%2 == 0) p.deep else p.muted)) }
        }
        Gap(6)
        Row(Modifier.height(53.dp),verticalAlignment=Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Label(chosen.album.title,20)
                Gap(4)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Label("${chosen.songs.size} 首曲目",16,p.muted)
                    Space(13)
                    Icon(R.drawable.ic_rating,18)
                    Space(4)
                    Label("${chosen.songs.sumOf { it.best }} / ${chosen.songs.size*3}",16,p.muted)
                }
            }
            Button("演奏",R.drawable.ic_play,{play(chosen.songs.first())},Modifier.width(94.dp),true,44,18)
        }
    }
}

@Composable
fun Home(library: Library, albums: Boolean, setAlbums: (Boolean) -> Unit, chosen: Int, change: (Int) -> Unit,
         panel: (String) -> Unit, play: (Song) -> Unit, pick: () -> Unit, scroll: LazyListState) {
    val p = theme
    val shelf = library.shelves.firstOrNull { it.album.id == chosen } ?: library.shelves.firstOrNull()
    val list = if (albums && shelf != null) shelf.songs else library.songs
    val albumScroll = rememberLazyListState()
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal=13.dp), verticalAlignment=Alignment.CenterVertically) {
            Tab(R.drawable.ic_list,"曲库", !albums) { setAlbums(false) }
            Space(10)
            Tab(R.drawable.ic_album,"专辑",albums) { setAlbums(true) }
            Spacer(Modifier.weight(1f))
            Row(Modifier.height(46.dp).action("我的星星") { panel("record") }.padding(horizontal=6.dp),
                verticalAlignment=Alignment.CenterVertically) {
                Icon(R.drawable.ic_rating,19)
                Space(4)
                Label("${library.songs.sumOf { it.best }}",16,p.ink)
            }
            Box(Modifier.size(44.dp).action("搜索曲库") { panel("search") },
                contentAlignment=Alignment.Center) { Icon(R.drawable.ic_search,20,p.ink) }
            Button("MIDI",R.drawable.ic_plus,pick,Modifier.width(85.dp),height=40,font=16,name="导入 MIDI")
            Box(Modifier.size(44.dp).action("游戏设置") { panel("settings") },
                contentAlignment=Alignment.Center) { Icon(R.drawable.ic_gear,23) }
        }
        Line()
        LazyColumn(Modifier.fillMaxSize(), state = if (albums) albumScroll else scroll) {
            if (albums && shelf != null) item("albums") { AlbumStrip(library.shelves,shelf,change,play) }
            items(list, key={ it.id }) { song ->
                val album = shelf?.album
                val row = if (albums && album != null && album.id < 0 && album.cover != song.cover)
                    song.copy(cover = album.cover) else song
                SongRow(row,play)
            }
            item { Gap(10) }
        }
    }
}

@Composable
fun LibraryPanel(library: Library, record: Boolean, close: () -> Unit, play: (Song) -> Unit) {
    val p = theme
    var query by remember { mutableStateOf("") }
    val results = library.songs.filter {
        if (record) it.best > 0 else it.title.contains(query.trim(),true) || it.artist.contains(query.trim(),true)
    }
    PopupFrame(close) {
        Head(if (record) "我的星星" else "搜索曲库", if (record) R.drawable.ic_rating else R.drawable.ic_search,close)
        Gap(12)
        if (record) {
            Row(Modifier.fillMaxWidth().background(p.card).padding(15.dp),verticalAlignment = Alignment.CenterVertically) {
                Icon(R.drawable.ic_rating,29)
                Space(9)
                Label("${library.songs.sumOf { it.best }} / ${library.songs.size*3}",24)
                Spacer(Modifier.weight(1f))
                Label("三星  ${results.count { it.best == 3 }} 首",17,p.accent)
            }
        } else {
            BasicTextField(query,{query=it}, Modifier.fillMaxWidth().background(p.card)
                .border(2.dp,p.accent).padding(12.dp), singleLine = true,
                textStyle = TextStyle(p.ink,19.sp,fontFamily=pixel), cursorBrush=SolidColor(p.ink),
                decorationBox = { field ->
                    Box { if(query.isEmpty()) Label("输入曲名或作者",18,p.muted)
                        field() }
                })
        }
        Gap(8)
        if(results.isEmpty()) {
            Gap(24)
            Label(if(record) "演奏到三分之一就能获得第一颗星" else "没有找到曲目",16,p.muted)
            Gap(24)
        } else LazyColumn(Modifier.heightIn(max = 474.dp)) {
            items(results, key = {it.id}) { SongRow(it,play,true) }
        }
    }
}
