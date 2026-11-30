package com.aura.launcher

import android.graphics.Bitmap
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.pager.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val prefs = Prefs(this)
        setContent {
            val ctx = this
            var bmp by remember { mutableStateOf<Bitmap?>(null) }
            var seed by remember { mutableStateOf(0xFF5B8CFF.toInt()) }
            LaunchedEffect(prefs.wallpaper) {
                val b = Wallpapers.load(ctx, prefs.wallpaper); bmp = b; seed = Wallpapers.seed(b)
            }
            val dark = when (prefs.themeMode) { "light" -> false; "dark" -> true; else -> isSystemInDarkTheme() }
            val seedColor = if (prefs.autoColor) seed else android.graphics.Color.parseColor(prefs.accent)
            val scheme = remember(seedColor, dark) { schemeFrom(seedColor, dark) }
            MaterialTheme(colorScheme = scheme) {
                var screen by remember { mutableStateOf<String?>(null) }
                BackHandler(screen != null) { screen = null }
                AnimatedContent(screen, transitionSpec = { animSpec(prefs.anim) }, label = "nav") { s ->
                    when (s) {
                        "clock" -> AppScaffold("Часы", { screen = null }) { ClockApp(prefs) }
                        "music" -> AppScaffold("Музыка", { screen = null }) { MusicApp(prefs) }
                        "notes" -> AppScaffold("Заметки", { screen = null }) { NotesApp(prefs) }
                        "calc" -> AppScaffold("Калькулятор", { screen = null }) { CalcApp() }
                        "settings" -> AppScaffold("Настройки", { screen = null }) { SettingsScreen(prefs) { screen = "online" } }
                        "online" -> AppScaffold("Обои из сети", { screen = null }) { OnlineWallpapers(prefs) }
                        else -> Launcher(prefs, bmp) { screen = it }
                    }
                }
            }
        }
    }
}

fun animSpec(a: String): ContentTransform = when (a) {
    "spring" -> (scaleIn(initialScale = 0.8f, animationSpec = spring(0.65f, 420f)) + fadeIn(tween(200))) togetherWith (scaleOut(1.06f) + fadeOut(tween(180)))
    "slide" -> (slideInVertically(tween(280, easing = FastOutSlowInEasing)) { it / 7 } + fadeIn(tween(220))) togetherWith (slideOutVertically(tween(220)) { -it / 9 } + fadeOut(tween(180)))
    "fade" -> fadeIn(tween(240)) togetherWith fadeOut(tween(180))
    else -> (scaleIn(initialScale = 0.86f, animationSpec = tween(300, easing = FastOutSlowInEasing)) + fadeIn(tween(240))) togetherWith (scaleOut(1.05f) + fadeOut(tween(200)))
}

@Composable fun AppScaffold(title: String, onBack: () -> Unit, content: @Composable () -> Unit) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.Rounded.ArrowBack, null, tint = MaterialTheme.colorScheme.onBackground) }
                Text(title, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
            }
            Box(Modifier.weight(1f)) { content() }
        }
    }
}

@Composable fun Launcher(prefs: Prefs, bmp: Bitmap?, open: (String) -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var apps by remember { mutableStateOf<List<AppInfo>>(emptyList()) }
    LaunchedEffect(Unit) { apps = loadApps(ctx) }
    var weather by remember { mutableStateOf<Weather?>(null) }
    LaunchedEffect(prefs.lat, prefs.lon, prefs.city) {
        while (true) { weather = WeatherApi.fetch(prefs.lat, prefs.lon, prefs.city); delay(30 * 60 * 1000) }
    }
    Box(Modifier.fillMaxSize()) {
        if (bmp != null) Image(bmp.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background))
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Black.copy(0.35f), Color.Transparent, Color.Black.copy(0.40f)))))
        val pager = rememberPagerState { 2 }
        HorizontalPager(pager, Modifier.fillMaxSize()) { page ->
            if (page == 0) Home(prefs, weather, open) else Drawer(prefs, weather, apps)
        }
        Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(2) { i -> Box(Modifier.size(6.dp).clip(CircleShape).background(
                if (pager.currentPage == i) MaterialTheme.colorScheme.primary else Color.White.copy(0.4f))) }
        }
    }
}

@Composable fun Home(prefs: Prefs, weather: Weather?, open: (String) -> Unit) {
    val cs = MaterialTheme.colorScheme
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) { while (true) { now = LocalDateTime.now(); delay(1000) } }
    val ru = Locale("ru")
    val time = now.format(DateTimeFormatter.ofPattern(if (prefs.clock24) "HH:mm" else "hh:mm", ru))
    val date = now.format(DateTimeFormatter.ofPattern("d MMM, EEE", ru))
    val shadow = Shadow(Color.Black.copy(0.5f), Offset(0f, 2f), 10f)
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 24.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 28.dp), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(date, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Color.White, style = LocalTextStyle.current.copy(shadow = shadow))
                Text(time, fontSize = 92.sp, fontWeight = FontWeight.Black, color = Color.White, style = LocalTextStyle.current.copy(shadow = shadow))
            }
            if (weather != null) Surface(shape = RoundedCornerShape(22.dp), color = cs.primaryContainer.copy(alpha = 0.88f),
                modifier = Modifier.padding(top = 8.dp)) {
                Row(Modifier.padding(horizontal = 14.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(weather.icon, null, tint = cs.onPrimaryContainer, modifier = Modifier.size(20.dp))
                    Text("${weather.temp}°", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = cs.onPrimaryContainer)
                }
            }
        }
        Spacer(Modifier.weight(1f))
        val dock = listOf(
            Triple(Icons.Rounded.Schedule, "Часы", "clock"), Triple(Icons.Rounded.MusicNote, "Музыка", "music"),
            Triple(Icons.Rounded.EditNote, "Заметки", "notes"), Triple(Icons.Rounded.Calculate, "Калькулятор", "calc"),
            Triple(Icons.Rounded.Settings, "Настройки", "settings"))
        Row(Modifier.fillMaxWidth().padding(bottom = 18.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            dock.forEach { (icon, label, scr) ->
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clip(RoundedCornerShape(16.dp)).clickable { open(scr) }.padding(4.dp)) {
                    Box(Modifier.size(56.dp).clip(CircleShape).background(cs.primaryContainer.copy(alpha = 0.92f)), contentAlignment = Alignment.Center) {
                        Icon(icon, label, tint = cs.onPrimaryContainer, modifier = Modifier.size(26.dp))
                    }
                    Spacer(Modifier.height(5.dp))
                    Text(label, fontSize = 10.sp, color = Color.White, style = LocalTextStyle.current.copy(shadow = shadow))
                }
            }
        }
    }
}

@Composable fun Drawer(prefs: Prefs, weather: Weather?, apps: List<AppInfo>) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val cs = MaterialTheme.colorScheme
    var query by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(16.dp)) {
        if (weather != null) Surface(shape = RoundedCornerShape(26.dp), modifier = Modifier.fillMaxWidth()) {
            Box(Modifier.background(Brush.linearGradient(listOf(cs.primaryContainer, cs.secondaryContainer))).padding(20.dp)) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Rounded.LocationOn, null, tint = cs.onPrimaryContainer, modifier = Modifier.size(15.dp))
                        Text(weather.city, fontSize = 13.sp, color = cs.onPrimaryContainer)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${weather.temp}°", fontSize = 46.sp, fontWeight = FontWeight.Black, color = cs.onPrimaryContainer)
                        Spacer(Modifier.width(12.dp))
                        Icon(weather.icon, null, tint = cs.onPrimaryContainer, modifier = Modifier.size(34.dp))
                    }
                    Text("${weather.desc} • ${weather.hi}° / ${weather.lo}°", fontSize = 13.sp, color = cs.onPrimaryContainer.copy(0.85f))
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        TextField(query, { query = it }, Modifier.fillMaxWidth(), placeholder = { Text("Поиск приложений") },
            leadingIcon = { Icon(Icons.Rounded.Search, null) }, shape = RoundedCornerShape(20.dp), singleLine = true,
            colors = TextFieldDefaults.colors(focusedContainerColor = cs.surfaceVariant.copy(0.75f), unfocusedContainerColor = cs.surfaceVariant.copy(0.75f),
                focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent))
        Spacer(Modifier.height(12.dp))
        val filtered = apps.filter { it.label.contains(query, true) }
        LazyVerticalGrid(GridCells.Adaptive(82.dp), modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(filtered) { app ->
                Column(horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.clip(RoundedCornerShape(16.dp)).clickable { launchApp(ctx, app, prefs.anim) }.padding(6.dp)) {
                    Image(app.icon.asImageBitmap(), app.label, Modifier.size(54.dp).clip(RoundedCornerShape(14.dp)))
                    Spacer(Modifier.height(5.dp))
                    Text(app.label, fontSize = 11.sp, maxLines = 1, color = Color.White, style = LocalTextStyle.current.copy(shadow = Shadow(Color.Black.copy(0.6f), Offset(0f, 1f), 4f)))
                }
            }
        }
    }
}
