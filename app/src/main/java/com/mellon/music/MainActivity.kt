package com.mellon.music

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer

private data class Track(val id: Long, val title: String, val artist: String, val uri: android.net.Uri)
private enum class Tab(val title: String) { HOME("Главная"), SEARCH("Поиск"), LIBRARY("Моя музыка"), WAVE("Моя волна"), SETTINGS("Настройки") }
private enum class Skin(val title: String) { DARK("Minimal Dark"), GLASS("Liquid Glass"), FAMM("Famm Edition") }
private data class Colors(val bg: Color, val panel: Color, val raised: Color, val accent: Color, val text: Color, val muted: Color)
private fun colors(s: Skin) = when(s) {
    Skin.DARK -> Colors(Color(0xFF090B10), Color(0xFF151922), Color(0xFF202735), Color(0xFFB9F36B), Color(0xFFF4F5F7), Color(0xFF929BAA))
    Skin.GLASS -> Colors(Color(0xFF10101D), Color(0xAA29253D), Color(0xCC403653), Color(0xFFBDA1FF), Color(0xFFFFF8FF), Color(0xFFB8ADC9))
    Skin.FAMM -> Colors(Color(0xFF1B101C), Color(0xCC38243A), Color(0xFF53324F), Color(0xFFFF91CA), Color(0xFFFFF2FA), Color(0xFFD0B5CA))
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val player = ExoPlayer.Builder(this).build()
        setContent { MellonApp(player) }
    }
    override fun onDestroy() { super.onDestroy() }
}

@Composable
private fun MellonApp(player: ExoPlayer) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var tab by remember { mutableStateOf(Tab.HOME) }
    var skin by remember { mutableStateOf(Skin.DARK) }
    var tracks by remember { mutableStateOf(emptyList<Track>()) }
    var current by remember { mutableStateOf<Track?>(null) }
    var playing by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    val c = colors(skin)

    fun scan() {
        val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST)
        val found = mutableListOf<Track>()
        context.contentResolver.query(collection, projection, "${MediaStore.Audio.Media.IS_MUSIC} != 0", null, "${MediaStore.Audio.Media.TITLE} ASC")?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                found += Track(id, cursor.getString(titleCol) ?: "Без названия", cursor.getString(artistCol) ?: "Неизвестный исполнитель",
                    android.content.ContentUris.withAppendedId(collection, id))
            }
        }
        tracks = found
    }
    val permission = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted -> if (granted) scan() }

    fun play(track: Track) {
        current = track
        player.setMediaItem(MediaItem.fromUri(track.uri))
        player.prepare()
        player.play()
        playing = true
    }

    MaterialTheme(colorScheme = darkColorScheme(primary = c.accent, background = c.bg, surface = c.panel, onSurface = c.text)) {
        Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(c.bg, c.bg, c.panel)))) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 17.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("MELLON", color = c.text, fontSize = 22.sp, fontWeight = FontWeight.Black, letterSpacing = 3.sp)
                    Text("M U S I C", color = c.accent, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
                }
                IconButton(onClick = { tab = Tab.SETTINGS }) { Icon(Icons.Default.Tune, null, tint = c.muted) }
                Box(Modifier.size(38.dp).clip(CircleShape).background(c.raised), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.GraphicEq, null, tint = c.accent)
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when (tab) {
                    Tab.HOME -> LazyColumn(contentPadding = PaddingValues(bottom = 18.dp)) {
                        item { Hero(c, "Музыка — без лишних движений", "Твоя коллекция, поиск и открытия в одном месте.") }
                        item { Heading("Быстрый доступ", c) }
                        item {
                            Row(Modifier.padding(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                ActionTile("Моя музыка", "Локальная коллекция", Icons.Default.LibraryMusic, c, Modifier.weight(1f)) { tab = Tab.LIBRARY }
                                ActionTile("Моя волна", "Твой музыкальный вкус", Icons.Default.GraphicEq, c, Modifier.weight(1f)) { tab = Tab.WAVE }
                            }
                        }
                        item { Heading("Недавно прослушано", c) }
                        item { EmptyState("История пока пуста", "Запущенные треки будут появляться здесь.", c) }
                    }
                    Tab.SEARCH -> Column {
                        Heading("Найди свой следующий трек", c)
                        OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth().padding(horizontal = 18.dp),
                            placeholder = { Text("Название, исполнитель, альбом") }, leadingIcon = { Icon(Icons.Default.Search, null) },
                            singleLine = true, shape = RoundedCornerShape(18.dp))
                        Spacer(Modifier.height(16.dp))
                        EmptyState("Онлайн-каталоги — следующий этап", "Подключим легальные каталоги и источники с доступным воспроизведением.", c)
                    }
                    Tab.LIBRARY -> Column {
                        Heading("Твоя коллекция", c)
                        Row(Modifier.padding(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(onClick = { if (ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED) scan() else permissionLauncher.launch(permission) }) {
                                Icon(Icons.Default.Refresh, null); Spacer(Modifier.width(7.dp)); Text("Сканировать")
                            }
                            OutlinedButton(onClick = { tab = Tab.SEARCH }) { Icon(Icons.Default.Add, null); Text("Найти музыку") }
                        }
                        if (tracks.isEmpty()) EmptyState("Пока нет треков", "Нажми «Сканировать», чтобы найти аудио на телефоне.", c)
                        else LazyColumn(contentPadding = PaddingValues(bottom = 10.dp)) {
                            items(tracks) { track ->
                                Row(Modifier.fillMaxWidth().clickable { play(track) }.padding(horizontal = 18.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.size(46.dp).clip(RoundedCornerShape(12.dp)).background(c.raised), contentAlignment = Alignment.Center) { Icon(Icons.Default.MusicNote, null, tint = c.accent) }
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(track.title, color = c.text, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                        Text(track.artist, color = c.muted, fontSize = 12.sp, maxLines = 1)
                                    }
                                    Icon(if (current?.id == track.id && playing) Icons.Default.Equalizer else Icons.Default.PlayArrow, null, tint = c.accent)
                                }
                            }
                        }
                    }
                    Tab.WAVE -> Column {
                        Heading("Моя волна", c)
                        Hero(c, "Слушай — и она учится", "В будущем рекомендации будут учитывать прослушивания, пропуски и похожесть треков.")
                        EmptyState("Нужно немного истории", "Система начнёт собирать предпочтения после прослушиваний.", c)
                    }
                    Tab.SETTINGS -> Column {
                        Heading("Оформление", c)
                        Skin.values().forEach { option ->
                            Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 5.dp).clip(RoundedCornerShape(15.dp))
                                .background(if (skin == option) c.raised else c.panel).clickable { skin = option }.padding(15.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(colors(option).accent))
                                Spacer(Modifier.width(13.dp)); Text(option.title, color = c.text, modifier = Modifier.weight(1f))
                                if (skin == option) Icon(Icons.Default.CheckCircle, null, tint = c.accent)
                            }
                        }
                        Heading("Плеер и данные", c)
                        Text("Эквалайзер · История · Тексты · Обложки · Офлайн-сохранение", color = c.muted, modifier = Modifier.padding(horizontal = 20.dp))
                        Text("Mellon Music · 0.2.0", color = c.muted, fontSize = 11.sp, modifier = Modifier.padding(20.dp))
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 5.dp).clip(RoundedCornerShape(17.dp)).background(c.raised).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(40.dp).clip(RoundedCornerShape(11.dp)).background(c.panel), contentAlignment = Alignment.Center) { Icon(Icons.Default.Album, null, tint = c.accent) }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(current?.title ?: "Mellon Music", color = c.text, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    Text(current?.artist ?: "Выбери трек в своей библиотеке", color = c.muted, fontSize = 10.sp, maxLines = 1)
                }
                IconButton(onClick = { if (current != null) { if (player.isPlaying) player.pause() else player.play(); playing = player.isPlaying } }, enabled = current != null) {
                    Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, null, tint = c.accent)
                }
            }
            NavigationBar(containerColor = c.bg, tonalElevation = 0.dp) {
                Tab.values().forEach { item ->
                    val icon = when(item) { Tab.HOME -> Icons.Default.Home; Tab.SEARCH -> Icons.Default.Search; Tab.LIBRARY -> Icons.Default.LibraryMusic; Tab.WAVE -> Icons.Default.GraphicEq; Tab.SETTINGS -> Icons.Default.Settings }
                    NavigationBarItem(selected = tab == item, onClick = { tab = item }, icon = { Icon(icon, null) },
                        label = { Text(item.title, fontSize = 9.sp, maxLines = 1) },
                        colors = NavigationBarItemDefaults.colors(selectedIconColor = c.accent, selectedTextColor = c.accent, unselectedIconColor = c.muted, unselectedTextColor = c.muted, indicatorColor = c.raised))
                }
            }
        }
    }
}

@Composable private fun Heading(title: String, c: Colors) {
    Text(title, color = c.text, fontSize = 23.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 13.dp))
}
@Composable private fun Hero(c: Colors, title: String, subtitle: String) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp).clip(RoundedCornerShape(25.dp))
        .background(Brush.linearGradient(listOf(c.raised, c.panel, c.bg))).padding(22.dp).animateContentSize()) {
        Text("YOUR SOUND. YOUR SPACE.", color = c.accent, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
        Spacer(Modifier.height(14.dp)); Text(title, color = c.text, fontSize = 25.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 30.sp)
        Spacer(Modifier.height(8.dp)); Text(subtitle, color = c.muted, fontSize = 13.sp, lineHeight = 19.sp)
    }
}
@Composable private fun ActionTile(title: String, subtitle: String, icon: androidx.compose.ui.graphics.vector.ImageVector, c: Colors, modifier: Modifier, click: () -> Unit) {
    Column(modifier.clip(RoundedCornerShape(19.dp)).background(c.panel).clickable { click() }.padding(15.dp)) {
        Icon(icon, null, tint = c.accent, modifier = Modifier.size(25.dp)); Spacer(Modifier.height(20.dp))
        Text(title, color = c.text, fontWeight = FontWeight.Bold); Text(subtitle, color = c.muted, fontSize = 11.sp)
    }
}
@Composable private fun EmptyState(title: String, subtitle: String, c: Colors) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp).clip(RoundedCornerShape(20.dp)).background(c.panel).padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Icons.Default.Headphones, null, tint = c.accent, modifier = Modifier.size(31.dp)); Spacer(Modifier.height(9.dp))
        Text(title, color = c.text, fontWeight = FontWeight.Bold); Spacer(Modifier.height(5.dp))
        Text(subtitle, color = c.muted, fontSize = 12.sp)
    }
}
