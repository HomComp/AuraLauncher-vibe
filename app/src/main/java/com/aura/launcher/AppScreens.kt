package com.aura.launcher

import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*
import org.json.JSONArray
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

// ---------- Часы + секундомер ----------
@Composable fun ClockApp(prefs: Prefs) {
    val cs = MaterialTheme.colorScheme
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) { while (true) { now = LocalDateTime.now(); delay(1000) } }
    var running by remember { mutableStateOf(false) }
    var elapsed by remember { mutableStateOf(0L) }
    var laps by remember { mutableStateOf(listOf<String>()) }
    LaunchedEffect(running) { while (running) { delay(30); elapsed += 30 } }
    fun fmt(ms: Long): String { val t = ms / 10; return String.format(Locale.US, "%02d:%02d.%02d", t / 6000, (t / 100) % 60, t % 100) }
    Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(30.dp))
        Text(now.format(DateTimeFormatter.ofPattern(if (prefs.clock24) "HH:mm" else "hh:mm", Locale("ru"))),
            fontSize = 88.sp, fontWeight = FontWeight.Black, color = cs.primary)
        Text(now.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale("ru"))), fontSize = 17.sp, color = cs.onBackground.copy(0.7f))
        Spacer(Modifier.height(40.dp))
        Surface(shape = RoundedCornerShape(26.dp), color = cs.primaryContainer) {
            Column(Modifier.fillMaxWidth().padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Секундомер", fontSize = 13.sp, color = cs.onPrimaryContainer.copy(0.7f))
                Text(fmt(elapsed), fontSize = 44.sp, fontWeight = FontWeight.Bold, color = cs.onPrimaryContainer)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = { running = !running }) { Text(if (running) "Пауза" else "Старт") }
                    OutlinedButton(onClick = { if (running) laps = laps + fmt(elapsed) }) { Text("Круг") }
                    OutlinedButton(onClick = { running = false; elapsed = 0; laps = emptyList() }) { Text("Сброс") }
                }
                laps.takeLast(4).forEach { Text(it, fontSize = 14.sp, color = cs.onPrimaryContainer.copy(0.8f)) }
            }
        }
    }
}

// ---------- Музыка ----------
object Player {
    var mp: MediaPlayer? = null
    var onReady: (Int) -> Unit = {}
    fun play(ctx: android.content.Context, uri: Uri) {
        mp?.release()
        mp = MediaPlayer().apply {
            setDataSource(ctx, uri)
            setOnPreparedListener { onReady(duration); start() }
            prepareAsync()
        }
    }
    fun release() { mp?.release(); mp = null }
}

@Composable fun MusicApp(prefs: Prefs) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val cs = MaterialTheme.colorScheme
    var uris by remember { mutableStateOf(JSONArray(prefs.musicUris).let { a -> (0 until a.length()).map { Uri.parse(a.getString(it)) } }) }
    var idx by remember { mutableStateOf(-1) }
    var playing by remember { mutableStateOf(false) }
    var pos by remember { mutableStateOf(0) }
    var dur by remember { mutableStateOf(1) }
    var titles by remember { mutableStateOf(mapOf<Uri, String>()) }
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { list ->
        if (list.isNotEmpty()) {
            list.forEach { ctx.contentResolver.takePersistableUriPermission(it, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            uris = list; prefs.musicUris = JSONArray(list.map { it.toString() }).toString()
        }
    }
    LaunchedEffect(uris) {
        val m = withContext(Dispatchers.IO) {
            uris.associateWith { u -> try {
                MediaMetadataRetriever().run { setDataSource(ctx, u); val t = extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE); release(); t ?: u.lastPathSegment ?: "Трек" }
            } catch (e: Exception) { "Трек" } }
        }; titles = m
    }
    LaunchedEffect(idx) { if (idx in uris.indices) { Player.onReady = { d -> dur = d.coerceAtLeast(1); playing = true }; Player.play(ctx, uris[idx]); pos = 0 } }
    LaunchedEffect(playing) { while (playing) { delay(400); pos = Player.mp?.currentPosition ?: 0
        if (dur > 1 && pos >= dur - 400 && Player.mp?.isPlaying == false) idx = (idx + 1) % uris.size } }
    DisposableEffect(Unit) { onDispose { Player.release() } }
    Column(Modifier.fillMaxSize().padding(20.dp)) {
        Surface(shape = RoundedCornerShape(26.dp), color = cs.primaryContainer, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Rounded.MusicNote, null, tint = cs.onPrimaryContainer, modifier = Modifier.size(52.dp))
                Spacer(Modifier.height(8.dp))
                Text(if (idx in uris.indices) titles[uris[idx]] ?: "Трек" else "Ничего не играет",
                    fontSize = 17.sp, fontWeight = FontWeight.Bold, color = cs.onPrimaryContainer, maxLines = 1)
                Slider(pos.toFloat(), { Player.mp?.seekTo(it.toInt()); pos = it.toInt() },
                    valueRange = 0f..dur.toFloat(), colors = SliderDefaults.colors(thumbColor = cs.onPrimaryContainer, activeTrackColor = cs.onPrimaryContainer))
                Row(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { if (uris.isNotEmpty()) idx = (idx - 1 + uris.size) % uris.size }) { Icon(Icons.Rounded.SkipPrevious, null, tint = cs.onPrimaryContainer, modifier = Modifier.size(34.dp)) }
                    FilledIconButton(onClick = {
                        if (idx < 0 && uris.isNotEmpty()) idx = 0
                        else { val m = Player.mp ?: return@FilledIconButton; if (m.isPlaying) { m.pause(); playing = false } else { m.start(); playing = true } }
                    }, modifier = Modifier.size(60.dp)) { Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, modifier = Modifier.size(32.dp)) }
                    IconButton(onClick = { if (uris.isNotEmpty()) idx = (idx + 1) % uris.size }) { Icon(Icons.Rounded.SkipNext, null, tint = cs.onPrimaryContainer, modifier = Modifier.size(34.dp)) }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Button(onClick = { picker.launch(arrayOf("audio/*")) }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Rounded.Add, null); Spacer(Modifier.width(6.dp)); Text("Добавить треки") }
        Spacer(Modifier.height(8.dp))
        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            itemsIndexed(uris) { i, u ->
                Surface(shape = RoundedCornerShape(14.dp), color = if (i == idx) cs.secondaryContainer else cs.surfaceVariant.copy(0.5f),
                    modifier = Modifier.fillMaxWidth().clickable { idx = i }) {
                    Text(titles[u] ?: "Трек", Modifier.padding(14.dp), maxLines = 1, color = cs.onSurface)
                }
            }
        }
    }
}

// ---------- Заметки ----------
@Composable fun NotesApp(prefs: Prefs) {
    val cs = MaterialTheme.colorScheme
    var notes by remember { mutableStateOf(JSONArray(prefs.notes).let { a -> (0 until a.length()).map { a.getString(it) } }) }
    var editing by remember { mutableStateOf<String?>(null) }
    fun save(l: List<String>) { notes = l; prefs.notes = JSONArray(l).toString() }
    Box(Modifier.fillMaxSize().padding(16.dp)) {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            itemsIndexed(notes) { i, n ->
                Surface(shape = RoundedCornerShape(18.dp), color = cs.primaryContainer, modifier = Modifier.fillMaxWidth().clickable { editing = n }) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(n, Modifier.weight(1f), color = cs.onPrimaryContainer, maxLines = 4)
                        IconButton(onClick = { save(notes.toMutableList().also { it.removeAt(i) }) }) { Icon(Icons.Rounded.Delete, null, tint = cs.onPrimaryContainer) }
                    }
                }
            }
        }
        FloatingActionButton(onClick = { editing = "" }, Modifier.align(Alignment.BottomEnd), containerColor = cs.primary) { Icon(Icons.Rounded.Add, null) }
    }
    if (editing != null) {
        var text by remember { mutableStateOf(editing!!) }
        AlertDialog(onDismissRequest = { editing = null },
            confirmButton = { TextButton(onClick = { save(notes.filter { it != editing } + text); editing = null }) { Text("Сохранить") } },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Отмена") } },
            title = { Text("Заметка") }, text = { OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth().height(160.dp)) })
    }
}

// ---------- Калькулятор ----------
private class Parser(val s: String) {
    var i = 0
    fun e(): Double { var v = t(); while (i < s.length && (s[i] == '+' || s[i] == '-')) { val o = s[i++]; val r = t(); v = if (o == '+') v + r else v - r }; return v }
    fun t(): Double { var v = f(); while (i < s.length && (s[i] == '*' || s[i] == '/')) { val o = s[i++]; val r = f(); v = if (o == '*') v * r else v / r }; return v }
    fun f(): Double {
        if (i < s.length && s[i] == '(') { i++; val v = e(); i++; return v }
        if (i < s.length && s[i] == '-') { i++; return -f() }
        val st = i; while (i < s.length && (s[i].isDigit() || s[i] == '.')) i++
        return s.substring(st, i).toDouble()
    }
}
fun calcEval(s: String): Double = try { Parser(s.replace(" ", "")).e() } catch (e: Exception) { Double.NaN }

@Composable fun CalcApp() {
    val cs = MaterialTheme.colorScheme
    var expr by remember { mutableStateOf("") }
    val res = if (expr.isBlank()) "" else calcEval(expr).let { if (it.isNaN()) "…" else if (it == it.toLong().toDouble()) it.toLong().toString() else it.toString() }
    Column(Modifier.fillMaxSize().padding(20.dp)) {
        Surface(shape = RoundedCornerShape(22.dp), color = cs.primaryContainer, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(22.dp), horizontalAlignment = Alignment.End) {
                Text(expr.ifBlank { "0" }, fontSize = 30.sp, color = cs.onPrimaryContainer, maxLines = 2)
                Text(res, fontSize = 40.sp, fontWeight = FontWeight.Black, color = cs.onPrimaryContainer, maxLines = 1)
            }
        }
        Spacer(Modifier.height(14.dp))
        val rows = listOf(listOf("C", "(", ")", "⌫"), listOf("7", "8", "9", "÷"), listOf("4", "5", "6", "×"), listOf("1", "2", "3", "−"), listOf("0", ".", "=", "+"))
        rows.forEach { row ->
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { b ->
                    val accent = b in listOf("=", "+", "−", "×", "÷")
                    Button(onClick = {
                        when (b) {
                            "C" -> expr = ""; "⌫" -> expr = expr.dropLast(1)
                            "=" -> if (res.isNotEmpty() && res != "…") expr = res
                            else -> expr += when (b) { "÷" -> "/"; "×" -> "*"; "−" -> "-"; else -> b }
                        }
                    }, modifier = Modifier.weight(1f).height(58.dp), shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = if (accent) cs.primary else cs.surfaceVariant,
                            contentColor = if (accent) cs.onPrimary else cs.onSurface)) { Text(b, fontSize = 21.sp) }
                }
            }
        }
    }
}
