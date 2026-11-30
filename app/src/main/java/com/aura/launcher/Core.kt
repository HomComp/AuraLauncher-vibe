package com.aura.launcher

import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.graphics.*
import android.net.Uri
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.core.graphics.drawable.toBitmap
import androidx.palette.graphics.Palette
import kotlinx.coroutines.*
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.roundToInt
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

// ---------- Настройки (реактивные) ----------
class Prefs(ctx: Context) {
    private val sp = ctx.getSharedPreferences("aura", Context.MODE_PRIVATE)
    private fun str(key: String, def: String) = object : ReadWriteProperty<Any?, String> {
        val s = mutableStateOf(sp.getString(key, def) ?: def)
        override fun getValue(t: Any?, p: KProperty<*>) = s.value
        override fun setValue(t: Any?, p: KProperty<*>, v: String) { s.value = v; sp.edit().putString(key, v).apply() }
    }
    private fun bool(key: String, def: Boolean) = object : ReadWriteProperty<Any?, Boolean> {
        val s = mutableStateOf(sp.getBoolean(key, def))
        override fun getValue(t: Any?, p: KProperty<*>) = s.value
        override fun setValue(t: Any?, p: KProperty<*>, v: Boolean) { s.value = v; sp.edit().putBoolean(key, v).apply() }
    }
    var wallpaper by str("wp", "")
    var themeMode by str("theme", "auto")
    var autoColor by bool("autoColor", true)
    var accent by str("accent", "#5B8CFF")
    var anim by str("anim", "zoom")
    var clock24 by bool("clock24", true)
    var city by str("city", "Когалым")
    var lat by str("lat", "62.26")
    var lon by str("lon", "74.48")
    var musicUris by str("music", "[]")
    var notes by str("notes", "[]")
}

// ---------- Цветовая схема из обоев ----------
fun mix(a: Color, b: Color, t: Float): Color = Color(
    red = a.red * (1 - t) + b.red * t,
    green = a.green * (1 - t) + b.green * t,
    blue = a.blue * (1 - t) + b.blue * t)

fun schemeFrom(seed: Int, dark: Boolean): ColorScheme {
    val s = Color(seed)
    val black = Color.Black; val white = Color.White
    val bg = if (dark) mix(s, black, 0.90f) else mix(s, white, 0.93f)
    val surface = if (dark) mix(s, black, 0.86f) else mix(s, white, 0.97f)
    val onBg = if (dark) mix(s, white, 0.92f) else mix(s, black, 0.85f)
    val primary = if (dark) mix(s, white, 0.45f) else mix(s, black, 0.10f)
    val cont = mix(primary, bg, if (dark) 0.72f else 0.80f)
    val onCont = if (dark) mix(s, white, 0.80f) else mix(s, black, 0.55f)
    val secondary = if (dark) mix(s, white, 0.60f) else mix(s, black, 0.30f)
    val cont2 = mix(secondary, bg, 0.75f)
    val outline = mix(onBg, bg, 0.55f)
    return if (dark) darkColorScheme(primary = primary, onPrimary = bg, primaryContainer = cont,
        onPrimaryContainer = onCont, secondary = secondary, secondaryContainer = cont2,
        background = bg, onBackground = onBg, surface = surface, onSurface = onBg,
        surfaceVariant = cont, onSurfaceVariant = onCont, outline = outline)
    else lightColorScheme(primary = primary, onPrimary = white, primaryContainer = cont,
        onPrimaryContainer = onCont, secondary = secondary, secondaryContainer = cont2,
        background = bg, onBackground = onBg, surface = surface, onSurface = onBg,
        surfaceVariant = cont, onSurfaceVariant = onCont, outline = outline)
}

// ---------- Обои ----------
object Wallpapers {
    val procNames = listOf("Rei • Blue", "Neon Maids", "Monochrome", "Snow Fox")
    private val grads = listOf(
        intArrayOf(0xFF1E3A8A.toInt(), 0xFF3B82F6.toInt(), 0xFF93C5FD.toInt()),
        intArrayOf(0xFF2E1065.toInt(), 0xFFA21CAF.toInt(), 0xFFF0ABFC.toInt()),
        intArrayOf(0xFF09090B.toInt(), 0xFF3F3F46.toInt(), 0xFFA1A1AA.toInt()),
        intArrayOf(0xFF1E3A5F.toInt(), 0xFF7DA7D9.toInt(), 0xFFEAF4FF.toInt()))
    fun bundled(ctx: Context): List<String> = try {
        ctx.assets.list("wallpapers")?.filter { it.endsWith(".jpg") || it.endsWith(".png") || it.endsWith(".webp") }?.sorted() ?: emptyList()
    } catch (e: Exception) { emptyList() }
    fun procedural(i: Int): Bitmap {
        val b = Bitmap.createBitmap(720, 1440, Bitmap.Config.ARGB_8888)
        val c = Canvas(b); val g = grads[i % 4]
        c.drawRect(0f, 0f, 720f, 1440f, Paint().apply {
            shader = LinearGradient(0f, 0f, 720f, 1440f, g, null, Shader.TileMode.CLAMP) })
        return b
    }
    suspend fun load(ctx: Context, ref: String): Bitmap = withContext(Dispatchers.IO) {
        try {
            when {
                ref.startsWith("file:") -> decodeFile(ref.removePrefix("file:"))
                ref.startsWith("asset:") -> ctx.assets.open("wallpapers/" + ref.removePrefix("asset:")).use { BitmapFactory.decodeStream(it) }
                ref.startsWith("proc:") -> procedural(ref.removePrefix("proc:").toInt())
                else -> { val l = bundled(ctx); if (l.isNotEmpty()) ctx.assets.open("wallpapers/" + l[0]).use { BitmapFactory.decodeStream(it) } else procedural(0) }
            } ?: procedural(0)
        } catch (e: Exception) { procedural(0) }
    }
    private fun decodeFile(path: String): Bitmap? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, o)
        var s = 1; while (o.outWidth / s > 1600 || o.outHeight / s > 1600) s *= 2
        return BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = s })
    }
    suspend fun import(ctx: Context, uri: Uri): String = withContext(Dispatchers.IO) {
        val f = File(ctx.filesDir, "wp_${System.currentTimeMillis()}.jpg")
        ctx.contentResolver.openInputStream(uri)!!.use { inp -> f.outputStream().use { inp.copyTo(it) } }
        "file:" + f.absolutePath
    }
    suspend fun download(ctx: Context, url: String): String = withContext(Dispatchers.IO) {
        val f = File(ctx.filesDir, "online_${System.currentTimeMillis()}.jpg")
        URL(url).openStream().use { inp -> f.outputStream().use { inp.copyTo(it) } }
        "file:" + f.absolutePath
    }
    suspend fun seed(bmp: Bitmap): Int = withContext(Dispatchers.Default) {
        val p = Palette.from(bmp).maximumColorCount(16).generate()
        p.vibrantSwatch?.rgb ?: p.dominantSwatch?.rgb ?: 0xFF5B8CFF.toInt()
    }
}

// ---------- Погода (Open-Meteo, без ключа) ----------
data class Weather(val temp: Int, val city: String, val hi: Int, val lo: Int, val desc: String, val icon: ImageVector)
object WeatherApi {
    private fun get(url: String): String = (URL(url).openConnection() as HttpURLConnection).run {
        connectTimeout = 8000; readTimeout = 8000; inputStream.bufferedReader().use { it.readText() } }
    suspend fun fetch(lat: String, lon: String, city: String): Weather? = withContext(Dispatchers.IO) {
        try {
            val j = JSONObject(get("https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current_weather=true&daily=temperature_2m_max,temperature_2m_min&timezone=auto&forecast_days=1"))
            val cw = j.getJSONObject("current_weather"); val d = j.getJSONObject("daily")
            val code = cw.getInt("weathercode")
            Weather(cw.getDouble("temperature").roundToInt(), city,
                d.getJSONArray("temperature_2m_max").getDouble(0).roundToInt(),
                d.getJSONArray("temperature_2m_min").getDouble(0).roundToInt(), desc(code), icon(code))
        } catch (e: Exception) { null }
    }
    suspend fun geocode(name: String): Triple<String, String, String>? = withContext(Dispatchers.IO) {
        try {
            val j = JSONObject(get("https://geocoding-api.open-meteo.com/v1/search?name=${java.net.URLEncoder.encode(name, "UTF-8")}&count=1&language=ru"))
            val r = j.getJSONArray("results").getJSONObject(0)
            Triple(r.getDouble("latitude").toString(), r.getDouble("longitude").toString(), r.getString("name"))
        } catch (e: Exception) { null }
    }
    private fun desc(c: Int) = when (c) { 0 -> "Ясно"; 1, 2 -> "Малооблачно"; 3 -> "Облачно"; 45, 48 -> "Туман"; in 51..67 -> "Дождь"; in 71..77, 85, 86 -> "Снег"; in 80..82 -> "Ливень"; in 95..99 -> "Гроза"; else -> "Облачно" }
    private fun icon(c: Int): ImageVector = when (c) { 0 -> Icons.Rounded.WbSunny; 1, 2, 3 -> Icons.Rounded.Cloud; 45, 48 -> Icons.Rounded.Foggy; in 51..67, in 80..82 -> Icons.Rounded.Grain; in 71..77, 85, 86 -> Icons.Rounded.AcUnit; in 95..99 -> Icons.Rounded.Thunderstorm; else -> Icons.Rounded.Cloud }
}

// ---------- Список приложений и запуск с анимацией ----------
data class AppInfo(val label: String, val pkg: String, val icon: Bitmap)
suspend fun loadApps(ctx: Context): List<AppInfo> = withContext(Dispatchers.IO) {
    val pm = ctx.packageManager
    pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
        .filter { it.activityInfo.packageName != ctx.packageName }
        .map { AppInfo(it.loadLabel(pm).toString(), it.activityInfo.packageName, it.loadIcon(pm).toBitmap(96, 96)) }
        .distinctBy { it.pkg }.sortedBy { it.label.lowercase() }
}
fun launchApp(ctx: Context, app: AppInfo, anim: String) {
    val i = ctx.packageManager.getLaunchIntentForPackage(app.pkg) ?: return
    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    val enter = when (anim) { "spring" -> R.anim.enter_spring; "slide" -> R.anim.enter_slide; "fade" -> R.anim.enter_fade; else -> R.anim.enter_zoom }
    ctx.startActivity(i, ActivityOptions.makeCustomAnimation(ctx, enter, R.anim.launcher_exit).toBundle())
}
