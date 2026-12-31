package com.mellon.music

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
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

private enum class AppTab(val label: String) {
    Home("Главная"), Search("Поиск"), Library("Моя музыка"),
    Wave("Моя волна"), Settings("Настройки")
}

private enum class AppTheme(val title: String) {
    Minimal("Minimal Dark"), Glass("Liquid Glass"), Famm("Famm Edition")
}

private data class Palette(
    val background: Color,
    val surface: Color,
    val elevated: Color,
    val accent: Color,
    val secondary: Color,
    val text: Color,
    val muted: Color
)

private fun palette(theme: AppTheme) = when (theme) {
    AppTheme.Minimal -> Palette(
        Color(0xFF101114), Color(0xFF191B20), Color(0xFF24262D),
        Color(0xFFB8F36B), Color(0xFF7C8795), Color(0xFFF4F4F5), Color(0xFF9297A1)
    )
    AppTheme.Glass -> Palette(
        Color(0xFF171522), Color(0xFF29243A), Color(0xFF39304E),
        Color(0xFFB99AFF), Color(0xFF77C9D7), Color(0xFFF7F1FF), Color(0xFFB5AFC2)
    )
    AppTheme.Famm -> Palette(
        Color(0xFF211523), Color(0xFF38243A), Color(0xFF50324F),
        Color(0xFFFF8FCB), Color(0xFFB99BFF), Color(0xFFFFF2FA), Color(0xFFD0B6CC)
    )
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MellonMusicApp() }
    }
}

@Composable
private fun MellonMusicApp() {
    var selectedTab by remember { mutableStateOf(AppTab.Home) }
    var selectedTheme by remember { mutableStateOf(AppTheme.Minimal) }
    var isPlaying by remember { mutableStateOf(false) }
    val colors = palette(selectedTheme)

    MaterialTheme(
        colorScheme = darkColorScheme(
            background = colors.background,
            surface = colors.surface,
            primary = colors.accent,
            onBackground = colors.text,
            onSurface = colors.text
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(colors.background, colors.background, colors.surface.copy(alpha = 0.75f))
                    )
                )
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 22.dp, end = 18.dp, top = 18.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("MELLON", color = colors.text, fontSize = 23.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
                    Text("MUSIC", color = colors.accent, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 4.sp)
                }
                IconButton(onClick = { selectedTab = AppTab.Settings }) {
                    Icon(Icons.Default.Tune, contentDescription = "Настройки", tint = colors.muted)
                }
                Box(
                    modifier = Modifier.size(38.dp).clip(CircleShape).background(colors.elevated),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Person, contentDescription = "Профиль", tint = colors.accent)
                }
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when (selectedTab) {
                    AppTab.Home -> HomeScreen(colors)
                    AppTab.Search -> SearchScreen(colors)
                    AppTab.Library -> LibraryScreen(colors)
                    AppTab.Wave -> WaveScreen(colors)
                    AppTab.Settings -> SettingsScreen(colors, selectedTheme) { selectedTheme = it }
                }
            }

            MiniPlayer(colors, isPlaying) { isPlaying = !isPlaying }

            NavigationBar(
                containerColor = colors.background.copy(alpha = 0.97f),
                contentColor = colors.text,
                tonalElevation = 0.dp
            ) {
                val icons = listOf(Icons.Default.Home, Icons.Default.Search, Icons.Default.LibraryMusic, Icons.Default.GraphicEq, Icons.Default.Settings)
                AppTab.values().forEachIndexed { index, tab ->
                    NavigationBarItem(
                        selected = selectedTab == tab,
                        onClick = { selectedTab = tab },
                        icon = { Icon(icons[index], contentDescription = tab.label) },
                        label = { Text(tab.label, fontSize = 9.sp, maxLines = 1) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = colors.accent,
                            selectedTextColor = colors.accent,
                            unselectedIconColor = colors.muted,
                            unselectedTextColor = colors.muted,
                            indicatorColor = colors.elevated
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun ScreenTitle(title: String, subtitle: String, colors: Palette) {
    Column(modifier = Modifier.padding(horizontal = 22.dp, vertical = 12.dp)) {
        Text(title, color = colors.text, fontSize = 27.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Text(subtitle, color = colors.muted, fontSize = 13.sp)
    }
}

@Composable
private fun HomeScreen(c: Palette) {
    LazyColumn(contentPadding = PaddingValues(bottom = 20.dp)) {
        item { ScreenTitle("Твоя музыка", "То, что хочется слушать сегодня.", c) }
        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                HomeTile("Продолжить", "Недавно слушал", Icons.Default.History, c, Modifier.weight(1f))
                HomeTile("Моя волна", "Подборка для тебя", Icons.Default.GraphicEq, c, Modifier.weight(1f))
            }
        }
        item {
            SectionHeader("Недавно прослушано", "История", c)
            EmptyPanel(Icons.Default.Headphones, "Здесь появятся твои треки", "Слушай музыку — Mellon Music сохранит историю.", c)
        }
        item {
            SectionHeader("Подобрано для тебя", "Обновляется со временем", c)
            Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PlaceholderAlbum("Твоя\\nподборка", c, Modifier.weight(1f))
                PlaceholderAlbum("Похожие\\nисполнители", c, Modifier.weight(1f))
                PlaceholderAlbum("Новые\\nоткрытия", c, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun HomeTile(title: String, subtitle: String, icon: androidx.compose.ui.graphics.vector.ImageVector, c: Palette, modifier: Modifier = Modifier) {
    Column(modifier.clip(RoundedCornerShape(18.dp)).background(c.surface).padding(14.dp)) {
        Icon(icon, contentDescription = null, tint = c.accent, modifier = Modifier.size(24.dp))
        Spacer(Modifier.height(22.dp))
        Text(title, color = c.text, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
        Text(subtitle, color = c.muted, fontSize = 11.sp)
    }
}

@Composable
private fun SectionHeader(title: String, action: String, c: Palette) {
    Row(Modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, top = 24.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = c.text, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        Text(action, color = c.accent, fontSize = 12.sp)
    }
}

@Composable
private fun EmptyPanel(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, subtitle: String, c: Palette) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).clip(RoundedCornerShape(18.dp)).background(c.surface).padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, contentDescription = null, tint = c.accent, modifier = Modifier.size(30.dp))
        Spacer(Modifier.height(10.dp))
        Text(title, color = c.text, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
        Text(subtitle, color = c.muted, fontSize = 12.sp)
    }
}

@Composable
private fun PlaceholderAlbum(title: String, c: Palette, modifier: Modifier = Modifier) {
    Column(modifier) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(14.dp)).background(c.elevated), contentAlignment = Alignment.Center) {
            Icon(Icons.Default.MusicNote, contentDescription = null, tint = c.accent, modifier = Modifier.size(32.dp))
        }
        Spacer(Modifier.height(7.dp))
        Text(title, color = c.text, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun SearchScreen(c: Palette) {
    var query by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize()) {
        ScreenTitle("Поиск", "Музыка из доступных источников в одном месте.", c)
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            placeholder = { Text("Трек, исполнитель или альбом") },
            leadingIcon = { Icon(Icons.Default.Search, null) },
            trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Default.Close, null) } },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = c.accent,
                unfocusedBorderColor = c.elevated,
                focusedTextColor = c.text,
                unfocusedTextColor = c.text,
                cursorColor = c.accent
            )
        )
        Spacer(Modifier.height(18.dp))
        EmptyPanel(Icons.Default.TravelExplore, "Поиск пока не подключён", "На следующем этапе добавим музыкальные каталоги.", c)
    }
}

@Composable
private fun LibraryScreen(c: Palette) {
    Column {
        ScreenTitle("Моя музыка", "Твоя коллекция и офлайн-треки.", c)
        EmptyPanel(Icons.Default.LibraryMusic, "Библиотека пока пуста", "Добавляй музыку вручную или импортируй её с телефона.", c)
        SectionHeader("Твоя коллекция", "Создать", c)
        listOf("Плейлисты", "Сохранённые треки", "Альбомы", "Исполнители", "Музыка на устройстве").forEach { label ->
            Row(Modifier.fillMaxWidth().clickable { }.padding(horizontal = 22.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.FolderOpen, null, tint = c.accent)
                Spacer(Modifier.width(14.dp))
                Text(label, color = c.text, modifier = Modifier.weight(1f))
                Icon(Icons.Default.ChevronRight, null, tint = c.muted)
            }
        }
    }
}

@Composable
private fun WaveScreen(c: Palette) {
    Column {
        ScreenTitle("Моя волна", "Рекомендации, которые постепенно изучают твой вкус.", c)
        Box(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp).clip(RoundedCornerShape(22.dp))
                .background(Brush.linearGradient(listOf(c.elevated, c.surface))).padding(22.dp)
        ) {
            Column {
                Icon(Icons.Default.GraphicEq, null, tint = c.accent, modifier = Modifier.size(34.dp))
                Spacer(Modifier.height(14.dp))
                Text("Твоя музыкальная волна", color = c.text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Text("Система будет учитывать прослушивания, пропуски и похожесть композиций.", color = c.muted, fontSize = 13.sp)
                Spacer(Modifier.height(16.dp))
                Text("Персональные рекомендации появятся после накопления истории.", color = c.accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun SettingsScreen(c: Palette, selected: AppTheme, onThemeSelected: (AppTheme) -> Unit) {
    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
        item { ScreenTitle("Настройки", "Настрой Mellon Music под себя.", c) }
        item { SectionHeader("Оформление", "Тема приложения", c) }
        items(AppTheme.values()) { theme ->
            Row(
                Modifier.fillMaxWidth().clickable { onThemeSelected(theme) }.padding(horizontal = 20.dp, vertical = 9.dp)
                    .clip(RoundedCornerShape(15.dp)).background(if (selected == theme) c.elevated else c.surface)
                    .padding(15.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val swatch = palette(theme)
                Box(Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(Brush.linearGradient(listOf(swatch.accent, swatch.secondary))))
                Spacer(Modifier.width(13.dp))
                Text(theme.title, color = c.text, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                if (selected == theme) Icon(Icons.Default.CheckCircle, null, tint = c.accent)
            }
        }
        item { SectionHeader("Музыка", "Инструменты", c) }
        items(listOf("Эквалайзер", "История прослушивания", "Автопоиск обложек и текстов", "Импорт музыки с телефона", "Офлайн-загрузка")) { option ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.ChevronRight, null, tint = c.accent)
                Spacer(Modifier.width(10.dp))
                Text(option, color = c.text)
            }
        }
        item {
            Text("Mellon Music · 0.1.0", color = c.muted, fontSize = 11.sp, modifier = Modifier.padding(22.dp))
        }
    }
}

@Composable
private fun MiniPlayer(c: Palette, isPlaying: Boolean, onPlayPause: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 5.dp).clip(RoundedCornerShape(15.dp))
            .background(c.elevated).padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(38.dp).clip(RoundedCornerShape(9.dp)).background(c.surface), contentAlignment = Alignment.Center) {
            Icon(Icons.Default.MusicNote, null, tint = c.accent)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text("Ничего не играет", color = c.text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Text("Выбери свой первый трек", color = c.muted, fontSize = 10.sp)
        }
        IconButton(onClick = onPlayPause, enabled = false) {
            Icon(if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, null, tint = c.muted)
        }
        Icon(Icons.Default.QueueMusic, null, tint = c.muted, modifier = Modifier.padding(start = 3.dp, end = 3.dp))
    }
}
