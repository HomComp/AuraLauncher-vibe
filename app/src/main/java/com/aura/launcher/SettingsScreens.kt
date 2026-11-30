package com.aura.launcher

import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import coil.compose.AsyncImage
import kotlinx.coroutines.*
import org.json.JSONObject
import java.net.URL
import java.net.URLEncoder

@Composable fun SettingsScreen(prefs: Prefs, onOnline: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val cs = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    var thumbs by remember { mutableStateOf(listOf<Pair<String, Bitmap>>()) }
    LaunchedEffect(Unit) {
        thumbs = withContext(Dispatchers.IO) {
            val b = Wallpapers.bundled(ctx)
            if (b.isNotEmpty()) b.map { "asset:$it" to Bitmap.createScaledBitmap(Wallpapers.load(ctx, "asset:$it"), 180, 340, true) }
            else (0..3).map { "proc:$it" to Bitmap.createScaledBitmap(Wallpapers.procedural(it), 180, 340, true) }
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch { prefs.wallpaper = Wallpapers.import(ctx, uri); Toast.makeText(ctx, "Обои применены 🎨", Toast.LENGTH_SHORT).show() }
    }
    var cityInput by remember { mutableStateOf(prefs.city) }
    var cityMsg by remember { mutableStateOf("") }
    LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item { Text("Обои", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = cs.onBackground) }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(thumbs) { (ref, bmp) ->
                    Box(Modifier.size(90.dp, 170.dp).clip(RoundedCornerShape(16.dp))
                        .border(if (prefs.wallpaper == ref || (prefs.wallpaper.isEmpty() && ref == thumbs.first().first)) 3.dp else 0.dp, cs.primary, RoundedCornerShape(16.dp))
                        .clickable { prefs.wallpaper = ref }) {
                        Image(bmp.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    }
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) { Icon(Icons.Rounded.AddPhotoAlternate, null); Spacer(Modifier.width(6.dp)); Text("Свои обои") }
                OutlinedButton(onClick = onOnline) { Icon(Icons.Rounded.CloudDownload, null); Spacer(Modifier.width(6.dp)); Text("Из интернета") }
            }
        }
        item { Text("Оформление", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = cs.onBackground) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("auto" to "Авто", "light" to "Светлая", "dark" to "Тёмная").forEach { (v, l) ->
                    FilterChip(prefs.themeMode == v, { prefs.themeMode = v }, { Text(l) })
                }
            }
        }
        item { Row(verticalAlignment = Alignment.CenterVertically) { Text("Цвет системы из обоев (Material You)", Modifier.weight(1f), color = cs.onBackground); Switch(prefs.autoColor, { prefs.autoColor = it }) } }
        if (!prefs.autoColor) item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf("#5B8CFF", "#8B5CF6", "#EC4899", "#22D3EE", "#34D399", "#F59E0B", "#EF4444").forEach { c ->
                    Box(Modifier.size(36.dp).clip(CircleShape).background(Color(android.graphics.Color.parseColor(c)))
                        .border(if (prefs.accent == c) 3.dp else 0.dp, cs.onBackground, CircleShape)
                        .clickable { prefs.accent = c })
                }
            }
        }
        item { Text("Анимация запуска приложений", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = cs.onBackground) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("zoom" to "Зум", "spring" to "Пружина", "slide" to "Сдвиг", "fade" to "Затухание").forEach { (v, l) ->
                    FilterChip(prefs.anim == v, { prefs.anim = v }, { Text(l) })
                }
            }
        }
        item { Text("Как в OriginOS / ColorOS / Realme UI — влияет и на встроенные приложения, и на обычные.", fontSize = 12.sp, color = cs.onBackground.copy(0.6f)) }
        item { Row(verticalAlignment = Alignment.CenterVertically) { Text("24-часовой формат", Modifier.weight(1f), color = cs.onBackground); Switch(prefs.clock24, { prefs.clock24 = it }) } }
        item { Text("Погода", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = cs.onBackground) }
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(cityInput, { cityInput = it }, Modifier.weight(1f), singleLine = true, label = { Text("Город") })
                Button(onClick = { scope.launch {
                    val r = WeatherApi.geocode(cityInput)
                    if (r != null) { prefs.lat = r.first; prefs.lon = r.second; prefs.city = r.third; cityMsg = "✓ " + r.third } else cityMsg = "Не найдено"
                } }) { Text("OK") }
            }
        }
        if (cityMsg.isNotEmpty()) item { Text(cityMsg, color = cs.primary, fontSize = 13.sp) }
        item { Text("Aura Launcher • Android 13+ • обои и цвет — всё твоё ✨", fontSize = 12.sp, color = cs.onBackground.copy(0.5f)) }
    }
}

data class WpItem(val thumb: String, val full: String)

@Composable fun OnlineWallpapers(prefs: Prefs) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var q by remember { mutableStateOf("anime scenery") }
    var items by remember { mutableStateOf<List<WpItem>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    suspend fun search() {
        busy = true
        items = withContext(Dispatchers.IO) {
            try {
                val url = "https://wallhaven.cc/api/v1/search?q=${URLEncoder.encode(q, "UTF-8")}&categories=010&purity=100&sorting=toplist&atleast=720x1280"
                val j = JSONObject(URL(url).openStream().bufferedReader().use { it.readText() })
                val arr = j.getJSONArray("data")
                (0 until minOf(arr.length(), 24)).map { val o = arr.getJSONObject(it); WpItem(o.getJSONObject("thumbs").getString("large"), o.getString("path")) }
            } catch (e: Exception) { emptyList() }
        }
        busy = false
    }
    LaunchedEffect(Unit) { search() }
    Column(Modifier.fillMaxSize().padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(q, { q = it }, Modifier.weight(1f), singleLine = true, label = { Text("Поиск (anime, evangelion, snow…)") })
            Button(onClick = { scope.launch { search() } }, enabled = !busy) { Text(if (busy) "…" else "Найти") }
        }
        Spacer(Modifier.height(10.dp))
        Text("Нажми на обои — применятся, цвет системы подстроится.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onBackground.copy(0.6f))
        Spacer(Modifier.height(8.dp))
        LazyVerticalGrid(GridCells.Fixed(3), modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(items) { wp ->
                AsyncImage(wp.thumb, null, Modifier.aspectRatio(0.62f).clip(RoundedCornerShape(14.dp)).clickable {
                    scope.launch {
                        Toast.makeText(ctx, "Скачиваю…", Toast.LENGTH_SHORT).show()
                        prefs.wallpaper = Wallpapers.download(ctx, wp.full)
                        Toast.makeText(ctx, "Готово 🎨", Toast.LENGTH_SHORT).show()
                    }
                }, contentScale = ContentScale.Crop)
            }
        }
    }
}
