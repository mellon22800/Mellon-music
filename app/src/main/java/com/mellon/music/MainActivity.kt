package com.mellon.music

import android.Manifest
import android.app.DownloadManager
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URLEncoder
import java.net.URL

private data class Track(
    val id: String,
    val title: String,
    val artist: String,
    val uri: Uri,
    val downloadUrl: String? = null,
    val license: String? = null
)
private enum class Tab(val title: String) {
    HOME("Главная"), SEARCH("Поиск"), LIBRARY("Моя музыка"), WAVE("Моя волна"), SETTINGS("Настройки")
}
private enum class Skin(val title: String) {
    DARK("Minimal Dark"), GLASS("Liquid Glass"), FAMM("Famm Edition")
}
private data class Palette(
    val bg: Color, val surface: Color, val raised: Color, val accent: Color,
    val secondary: Color, val text: Color, val muted: Color
)
private fun palette(s: Skin) = when (s) {
    Skin.DARK -> Palette(Color(0xFF080B12), Color(0xFF121925), Color(0xFF202C3C), Color(0xFFC5F477), Color(0xFF7ED9C7), Color(0xFFF4F7FA), Color(0xFF8995A7))
    Skin.GLASS -> Palette(Color(0xFF0D0B19), Color(0xB82B2440), Color(0xD9423659), Color(0xFFC4A5FF), Color(0xFF83D8F3), Color(0xFFFFF8FF), Color(0xFFB8ADC9))
    Skin.FAMM -> Palette(Color(0xFF160D19), Color(0xC52D1B32), Color(0xE34B2C4B), Color(0xFFFF91CB), Color(0xFFBDA0FF), Color(0xFFFFF3FA), Color(0xFFD0B6CC))
}

class MainActivity : ComponentActivity() {
    private lateinit var player: ExoPlayer
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        player = ExoPlayer.Builder(this).build()
        setContent { MellonApp(player) }
    }
    override fun onDestroy() {
        player.release()
        super.onDestroy()
    }
}

@Composable
private fun MellonApp(player: ExoPlayer) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var tab by remember { mutableStateOf(Tab.HOME) }
    var skin by remember { mutableStateOf(Skin.GLASS) }
    var localTracks by remember { mutableStateOf(emptyList<Track>()) }
    var remoteTracks by remember { mutableStateOf(emptyList<Track>()) }
    var history by remember { mutableStateOf(emptyList<Track>()) }
    var current by remember { mutableStateOf<Track?>(null) }
    var playing by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    var searchMessage by remember { mutableStateOf("Поиск по открытой музыкальной библиотеке Internet Archive.") }
    var downloads by remember { mutableIntStateOf(0) }
    val c = palette(skin)

    fun scan() {
        val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST)
        val found = mutableListOf<Track>()
        context.contentResolver.query(collection, projection, "\${MediaStore.Audio.Media.IS_MUSIC} != 0", null, "\${MediaStore.Audio.Media.TITLE} ASC")?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                found += Track("local:$id", cursor.getString(titleCol) ?: "Без названия",
                    cursor.getString(artistCol) ?: "Неизвестный исполнитель",
                    android.content.ContentUris.withAppendedId(collection, id))
            }
        }
        localTracks = found
    }

    val permission = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) scan() else Toast.makeText(context, "Без доступа к аудио библиотеку не просканировать", Toast.LENGTH_SHORT).show()
    }

    fun play(track: Track) {
        current = track
        player.setMediaItem(MediaItem.fromUri(track.uri))
        player.prepare()
        player.play()
        playing = true
        history = (listOf(track) + history.filterNot { it.id == track.id }).take(20)
    }

    fun searchMusic() {
        if (query.isBlank() || searching) return
        searching = true
        remoteTracks = emptyList()
        searchMessage = "Ищем открытые записи и проверяем условия лицензии…"
        scope.launch {
            val result = withContext(Dispatchers.IO) { searchArchive(query.trim()) }
            remoteTracks = result
            searchMessage = if (result.isEmpty()) "Ничего подходящего не найдено. Попробуй другое название или исполнителя."
                else "Найдено: \${result.size}. Доступны записи с открытой лицензией."
            searching = false
        }
    }

    fun download(track: Track) {
        val url = track.downloadUrl
        if (url == null || track.license.isNullOrBlank()) {
            Toast.makeText(context, "Для этой записи нет подтверждённого разрешения на скачивание", Toast.LENGTH_LONG).show()
            return
        }
        try {
            val safeName = ("\${track.artist} - \${track.title}").replace(Regex("""[\\/:*?"<>|]"""), "_").take(100) + ".mp3"
            val request = DownloadManager.Request(Uri.parse(url))
                .setTitle(track.title)
                .setDescription("Mellon Music · открытая лицензия")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setAllowedOverMetered(true)
                .setDestinationInExternalPublicDir(Environment.DIRECTORY_MUSIC, "Mellon Music/$safeName")
            val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            manager.enqueue(request)
            downloads++
            Toast.makeText(context, "Добавлено в загрузки · Музыка/Mellon Music", Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            Toast.makeText(context, "Не удалось начать загрузку: \${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    MaterialTheme(colorScheme = darkColorScheme(
        primary = c.accent, secondary = c.secondary, background = c.bg, surface = c.surface,
        onPrimary = Color(0xFF11151B), onSurface = c.text
    )) {
        Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(c.bg, c.bg, c.surface)))) {
            TopBar(c, skin) { tab = Tab.SETTINGS }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when (tab) {
                    Tab.HOME -> LazyColumn(contentPadding = PaddingValues(bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(17.dp)) {
                        item { Hero(c) }
                        item {
                            Row(Modifier.padding(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                                QuickTile("Моя музыка", "Файлы на устройстве", Icons.Default.LibraryMusic, c, Modifier.weight(1f)) { tab = Tab.LIBRARY }
                                QuickTile("Открыть поиск", "Новые треки", Icons.Default.Explore, c, Modifier.weight(1f)) { tab = Tab.SEARCH }
                            }
                        }
                        item { SectionTitle("Недавно слушал", c, "ИСТОРИЯ") }
                        if (history.isEmpty()) item { EmptyPanel("Здесь будет твоя история", "Запусти любой трек — он появится в этом списке.", Icons.Default.History, c) }
                        else items(history.take(5), key = { it.id }) { track -> TrackRow(track, c, current?.id == track.id && playing, { play(track) }, null) }
                        item { SectionTitle("Твоя коллекция", c, "НА УСТРОЙСТВЕ") }
                        item { StatStrip(localTracks.size, downloads, c) }
                    }
                    Tab.SEARCH -> LazyColumn(contentPadding = PaddingValues(bottom = 18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        item { SectionTitle("Поиск музыки", c, "DISCOVER") }
                        item {
                            Column(Modifier.padding(horizontal = 18.dp).clip(RoundedCornerShape(23.dp))
                                .background(Brush.linearGradient(listOf(c.raised, c.surface))).padding(16.dp)) {
                                Text("Найди то, что хочется слушать", color = c.text, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.height(12.dp))
                                OutlinedTextField(
                                    value = query, onValueChange = { query = it },
                                    modifier = Modifier.fillMaxWidth(),
                                    placeholder = { Text("Трек или исполнитель", color = c.muted) },
                                    leadingIcon = { Icon(Icons.Default.Search, null, tint = c.accent) },
                                    trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Default.Close, null) } },
                                    singleLine = true, shape = RoundedCornerShape(16.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = c.accent, unfocusedBorderColor = c.muted.copy(alpha = .35f),
                                        focusedTextColor = c.text, unfocusedTextColor = c.text, cursorColor = c.accent
                                    )
                                )
                                Spacer(Modifier.height(10.dp))
                                Button(onClick = { searchMusic() }, enabled = query.isNotBlank() && !searching,
                                    modifier = Modifier.fillMaxWidth().height(49.dp), shape = RoundedCornerShape(15.dp)) {
                                    if (searching) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                                    else Icon(Icons.Default.Search, null)
                                    Spacer(Modifier.width(8.dp)); Text(if (searching) "Ищем…" else "Найти музыку")
                                }
                                Text("Источник: Internet Archive · открытые лицензии", color = c.muted, fontSize = 11.sp, modifier = Modifier.padding(top = 10.dp))
                            }
                        }
                        item { Text(searchMessage, color = c.muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 20.dp)) }
                        items(remoteTracks, key = { it.id }) { track ->
                            RemoteTrackCard(track, c, current?.id == track.id && playing, { play(track) }, { download(track) })
                        }
                    }
                    Tab.LIBRARY -> LazyColumn(contentPadding = PaddingValues(bottom = 18.dp)) {
                        item { SectionTitle("Моя музыка", c, "ON DEVICE") }
                        item {
                            Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(onClick = {
                                    if (ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED) scan()
                                    else permissionLauncher.launch(permission)
                                }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(14.dp)) {
                                    Icon(Icons.Default.Refresh, null); Spacer(Modifier.width(7.dp)); Text("Обновить")
                                }
                                OutlinedButton(onClick = { tab = Tab.SEARCH }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(14.dp)) {
                                    Icon(Icons.Default.Add, null); Spacer(Modifier.width(5.dp)); Text("Найти")
                                }
                            }
                        }
                        item { Text("\${localTracks.size} треков на устройстве", color = c.muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)) }
                        if (localTracks.isEmpty()) item { EmptyPanel("Библиотека пока пуста", "Нажми «Обновить», чтобы найти аудиофайлы на телефоне.", Icons.Default.LibraryMusic, c) }
                        items(localTracks, key = { it.id }) { track -> TrackRow(track, c, current?.id == track.id && playing, { play(track) }, null) }
                    }
                    Tab.WAVE -> LazyColumn(contentPadding = PaddingValues(bottom = 18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        item { SectionTitle("Моя волна", c, "YOUR MIX") }
                        item { WaveHero(c) }
                        item { EmptyPanel("Волна набирает форму", "История прослушиваний уже собирается. Следующий этап — рекомендации по любимым жанрам, исполнителям и пропускам.", Icons.Default.GraphicEq, c) }
                        item { Text("Прослушиваний в истории: \${history.size}", color = c.muted, modifier = Modifier.padding(horizontal = 20.dp)) }
                    }
                    Tab.SETTINGS -> LazyColumn(contentPadding = PaddingValues(bottom = 18.dp)) {
                        item { SectionTitle("Настройки", c, "PERSONALIZE") }
                        item { Text("Внешний вид", color = c.muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 20.dp)) }
                        items(Skin.values()) { option ->
                            val pc = palette(option)
                            Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 5.dp).clip(RoundedCornerShape(17.dp))
                                .background(if (skin == option) c.raised else c.surface).clickable { skin = option }.padding(15.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(Brush.linearGradient(listOf(pc.accent, pc.secondary))))
                                Spacer(Modifier.width(13.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(option.title, color = c.text, fontWeight = FontWeight.SemiBold)
                                    Text(when(option) { Skin.DARK -> "Чистый тёмный интерфейс"; Skin.GLASS -> "Прозрачность и мягкие свечения"; Skin.FAMM -> "Розово-фиолетовый стиль" }, color = c.muted, fontSize = 11.sp)
                                }
                                if (skin == option) Icon(Icons.Default.CheckCircle, null, tint = c.accent)
                            }
                        }
                        item { SectionTitle("Музыка и данные", c, "LIBRARY") }
                        item { SettingLine(Icons.Default.DownloadDone, "Загрузки", "$downloads добавлено за сессию", c) }
                        item { SettingLine(Icons.Default.Security, "Лицензии", "Скачивание только разрешённых записей", c) }
                        item { SettingLine(Icons.Default.Equalizer, "Эквалайзер", "Следующий этап разработки", c) }
                        item { SettingLine(Icons.Default.Lyrics, "Тексты песен", "Синхронизация — следующий этап", c) }
                        item { Text("MELLON MUSIC  ·  0.3.0", color = c.muted, fontSize = 11.sp, modifier = Modifier.padding(22.dp)) }
                    }
                }
            }
            MiniPlayer(current, playing, c) {
                if (current != null) {
                    if (player.isPlaying) player.pause() else player.play()
                    playing = player.isPlaying
                }
            }
            NavigationBar(containerColor = c.bg.copy(alpha = .97f), tonalElevation = 0.dp) {
                Tab.values().forEach { item ->
                    val icon = when (item) {
                        Tab.HOME -> Icons.Default.Home
                        Tab.SEARCH -> Icons.Default.Search
                        Tab.LIBRARY -> Icons.Default.LibraryMusic
                        Tab.WAVE -> Icons.Default.GraphicEq
                        Tab.SETTINGS -> Icons.Default.Settings
                    }
                    NavigationBarItem(selected = tab == item, onClick = { tab = item },
                        icon = { Icon(icon, null) }, label = { Text(item.title, fontSize = 9.sp, maxLines = 1) },
                        colors = NavigationBarItemDefaults.colors(selectedIconColor = c.accent, selectedTextColor = c.accent,
                            unselectedIconColor = c.muted, unselectedTextColor = c.muted, indicatorColor = c.raised))
                }
            }
        }
    }
}

private suspend fun searchArchive(term: String): List<Track> = withContext(Dispatchers.IO) {
    try {
        val safe = term.replace("\"", "").replace(":", " ")
        val encoded = URLEncoder.encode("mediatype:audio AND (title:$safe OR creator:$safe)", "UTF-8")
        val searchUrl = "https://archive.org/advancedsearch.php?q=$encoded&fl[]=identifier,title,creator&rows=14&page=1&output=json"
        val response = JSONObject(readUrl(searchUrl)).getJSONObject("response").getJSONArray("docs")
        val records = (0 until response.length()).map { i ->
            val doc = response.getJSONObject(i)
            Triple(doc.optString("identifier"), doc.optString("title"), doc.optString("creator", "Неизвестный исполнитель"))
        }.filter { it.first.isNotBlank() }
        kotlinx.coroutines.coroutineScope {
            records.map { (id, title, creator) ->
                async {
                    try {
                        val metadata = JSONObject(readUrl("https://archive.org/metadata/$id"))
                        val meta = metadata.optJSONObject("metadata") ?: JSONObject()
                        val license = meta.optString("licenseurl", meta.optString("rights", ""))
                        val normalized = license.lowercase()
                        val allowed = normalized.contains("creativecommons.org/licenses/") ||
                            normalized.contains("creativecommons.org/publicdomain/") ||
                            normalized.contains("public domain")
                        if (!allowed) return@async null
                        val files = metadata.optJSONArray("files") ?: return@async null
                        var audioName: String? = null
                        for (j in 0 until files.length()) {
                            val file = files.optJSONObject(j) ?: continue
                            val name = file.optString("name")
                            val format = file.optString("format").lowercase()
                            if (name.endsWith(".mp3", true) && !name.contains("_meta")) {
                                audioName = name
                                break
                            }
                            if (audioName == null && (format.contains("ogg") || format.contains("mp3"))) audioName = name
                        }
                        val fileName = audioName ?: return@async null
                        val encodedName = URLEncoder.encode(fileName, "UTF-8").replace("+", "%20")
                        val fileUrl = "https://archive.org/download/$id/$encodedName"
                        Track("archive:$id", title.ifBlank { id }, creator, Uri.parse(fileUrl), fileUrl, license)
                    } catch (_: Exception) { null }
                }
            }.awaitAll().filterNotNull()
        }
    } catch (_: Exception) {
        emptyList()
    }
}

private fun readUrl(address: String): String {
    val connection = URL(address).openConnection() as HttpURLConnection
    connection.connectTimeout = 10000
    connection.readTimeout = 15000
    connection.setRequestProperty("User-Agent", "MellonMusic/0.3 Android")
    return try {
        connection.inputStream.bufferedReader().use { it.readText() }
    } finally { connection.disconnect() }
}

@Composable
private fun TopBar(c: Palette, skin: Skin, openSettings: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 21.dp, end = 15.dp, top = 14.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(42.dp).clip(RoundedCornerShape(14.dp)).background(Brush.linearGradient(listOf(c.accent, c.secondary))), contentAlignment = Alignment.Center) {
            Icon(Icons.Default.GraphicEq, null, tint = c.bg, modifier = Modifier.size(25.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("MELLON", color = c.text, fontSize = 19.sp, fontWeight = FontWeight.Black, letterSpacing = 3.sp)
            Text("M U S I C   ·   \${skin.title.uppercase()}", color = c.accent, fontSize = 8.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
        }
        IconButton(onClick = openSettings) { Icon(Icons.Default.Tune, null, tint = c.muted) }
    }
}

@Composable
private fun Hero(c: Palette) {
    Box(Modifier.fillMaxWidth().padding(horizontal = 17.dp).height(205.dp).clip(RoundedCornerShape(28.dp))
        .background(Brush.linearGradient(listOf(c.raised, c.surface, c.bg)))) {
        Box(Modifier.size(190.dp).offset(x = 215.dp, y = (-42).dp).clip(CircleShape).background(c.accent.copy(alpha = .09f)))
        Box(Modifier.size(115.dp).align(Alignment.BottomEnd).offset(x = (-22).dp, y = 28.dp).clip(CircleShape).background(c.secondary.copy(alpha = .12f)))
        Column(Modifier.align(Alignment.CenterStart).padding(22.dp)) {
            Text("YOUR SOUND. YOUR SPACE.", color = c.accent, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
            Spacer(Modifier.height(13.dp))
            Text("Музыка без\nграниц.", color = c.text, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 34.sp)
            Spacer(Modifier.height(8.dp))
            Text("Собирай. Открывай. Слушай.", color = c.muted, fontSize = 12.sp)
        }
        Box(Modifier.align(Alignment.BottomEnd).padding(18.dp).size(52.dp).clip(CircleShape)
            .background(c.accent.copy(alpha = .13f)), contentAlignment = Alignment.Center) {
            Icon(Icons.Default.Waves, null, tint = c.accent, modifier = Modifier.size(28.dp))
        }
    }
}

@Composable
private fun WaveHero(c: Palette) {
    val transition = rememberInfiniteTransition(label = "wave")
    val rotation by transition.animateFloat(0f, 360f, infiniteRepeatable(tween(16000, easing = FastOutSlowInEasing), RepeatMode.Restart), label = "vinyl")
    Row(Modifier.padding(horizontal = 18.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp))
        .background(Brush.linearGradient(listOf(c.raised, c.surface))).padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(92.dp).rotate(rotation).clip(CircleShape).background(Brush.radialGradient(listOf(c.accent, c.secondary, c.bg))), contentAlignment = Alignment.Center) {
            Box(Modifier.size(29.dp).clip(CircleShape).background(c.bg), contentAlignment = Alignment.Center) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(c.accent))
            }
        }
        Spacer(Modifier.width(17.dp))
        Column {
            Text("MELLON WAVE", color = c.accent, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.7.sp)
            Spacer(Modifier.height(6.dp))
            Text("Твой вкус.\nТвоя частота.", color = c.text, fontSize = 20.sp, fontWeight = FontWeight.Bold, lineHeight = 23.sp)
        }
    }
}

@Composable
private fun SectionTitle(title: String, c: Palette, eyebrow: String) {
    Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 1.dp)) {
        Text(eyebrow, color = c.accent, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
        Spacer(Modifier.height(4.dp))
        Text(title, color = c.text, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
    }
}

@Composable
private fun QuickTile(title: String, subtitle: String, icon: ImageVector, c: Palette, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier.height(132.dp).clip(RoundedCornerShape(20.dp)).background(c.surface).clickable { onClick() }.padding(15.dp)) {
        Box(Modifier.size(37.dp).clip(RoundedCornerShape(12.dp)).background(c.raised), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = c.accent)
        }
        Spacer(Modifier.weight(1f))
        Text(title, color = c.text, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        Text(subtitle, color = c.muted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun EmptyPanel(title: String, subtitle: String, icon: ImageVector, c: Palette) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp).clip(RoundedCornerShape(21.dp))
        .background(c.surface).padding(21.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(48.dp).clip(RoundedCornerShape(16.dp)).background(c.raised), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = c.accent, modifier = Modifier.size(25.dp))
        }
        Spacer(Modifier.height(11.dp))
        Text(title, color = c.text, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(5.dp))
        Text(subtitle, color = c.muted, fontSize = 12.sp, lineHeight = 17.sp)
    }
}

@Composable
private fun TrackRow(track: Track, c: Palette, active: Boolean, onPlay: () -> Unit, onDownload: (() -> Unit)?) {
    Row(Modifier.fillMaxWidth().clickable { onPlay() }.padding(horizontal = 18.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Artwork(track.title, c, 48)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(track.title, color = c.text, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(track.artist, color = c.muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (onDownload != null) IconButton(onClick = onDownload) { Icon(Icons.Default.Download, null, tint = c.accent) }
        Icon(if (active) Icons.Default.Equalizer else Icons.Default.PlayArrow, null, tint = c.accent)
    }
}

@Composable
private fun RemoteTrackCard(track: Track, c: Palette, active: Boolean, onPlay: () -> Unit, onDownload: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp).clip(RoundedCornerShape(19.dp))
        .background(c.surface).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Artwork(track.title, c, 55)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(track.title, color = c.text, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(3.dp))
            Text(track.artist, color = c.muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("Открытая лицензия", color = c.accent, fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
        }
        IconButton(onClick = onPlay) { Icon(if (active) Icons.Default.Equalizer else Icons.Default.PlayArrow, null, tint = c.accent) }
        IconButton(onClick = onDownload) { Icon(Icons.Default.Download, null, tint = c.secondary) }
    }
}

@Composable
private fun Artwork(title: String, c: Palette, size: Int) {
    Box(Modifier.size(size.dp).clip(RoundedCornerShape(14.dp)).background(Brush.linearGradient(listOf(c.accent.copy(alpha = .85f), c.secondary, c.raised))), contentAlignment = Alignment.Center) {
        Text(title.take(1).uppercase(), color = c.bg, fontSize = (size / 2).sp, fontWeight = FontWeight.Black)
    }
}

@Composable
private fun StatStrip(trackCount: Int, downloads: Int, c: Palette) {
    Row(Modifier.padding(horizontal = 18.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(c.surface).padding(16.dp)) {
        Column(Modifier.weight(1f)) {
            Text("$trackCount", color = c.text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text("Треков", color = c.muted, fontSize = 11.sp)
        }
        Column(Modifier.weight(1f)) {
            Text("$downloads", color = c.text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text("Загрузок", color = c.muted, fontSize = 11.sp)
        }
    }
}

@Composable
private fun SettingLine(icon: ImageVector, title: String, subtitle: String, c: Palette) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 5.dp).clip(RoundedCornerShape(16.dp))
        .background(c.surface).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = c.accent)
        Spacer(Modifier.width(12.dp))
        Column {
            Text(title, color = c.text, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = c.muted, fontSize = 11.sp)
        }
    }
}

@Composable
private fun MiniPlayer(track: Track?, playing: Boolean, c: Palette, toggle: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 5.dp).clip(RoundedCornerShape(18.dp))
        .background(Brush.horizontalGradient(listOf(c.raised, c.surface))).padding(horizontal = 11.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Artwork(track?.title ?: "M", c, 41)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(track?.title ?: "Mellon Music", color = c.text, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(track?.artist ?: "Выбери, что послушать", color = c.muted, fontSize = 10.sp, maxLines = 1)
        }
        IconButton(onClick = toggle, enabled = track != null) {
            Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, null, tint = c.accent)
        }
    }
}
