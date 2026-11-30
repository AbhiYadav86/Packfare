package com.packfare.app.ui.components

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import com.packfare.app.domain.Scene
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.foundation.isSystemInDarkTheme
import com.packfare.app.ui.theme.pageColor
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** A faded wallpaper photo of a famous destination, tagged with the kind of scene it shows. */
class WallpaperPhoto(val title: String, val scene: Scene, val image: ImageBitmap)

/**
 * Open-licence destination photos for the wallpaper, from India and around the world. They come from
 * Wikipedia's page images (Wikimedia Commons: public domain or Creative Commons), are downloaded once, then
 * cached on the phone and refreshed every couple of weeks. With nothing downloaded yet (offline first run)
 * the drawn [SceneFallback] stands in.
 */
object DestinationPhotos {
    /** Wikipedia page titles, grouped by the kind of scene they show. Pages without a photo are skipped. */
    private val titles: Map<Scene, List<String>> = mapOf(
        Scene.OLDTOWN to listOf("Taj Mahal", "Hawa Mahal", "Prague", "Old Town Square (Prague)", "Fez, Morocco", "Registan"),
        Scene.TEMPLES to listOf("Angkor Wat", "Konark Sun Temple", "Fushimi Inari-taisha", "Wat Arun", "Harmandir Sahib", "Borobudur"),
        Scene.COAST to listOf("Amalfi Coast", "Ha Long Bay", "Copacabana, Rio de Janeiro", "Table Mountain", "Kerala backwaters"),
        Scene.ISLAND to listOf("Santorini", "Bora Bora", "Baa Atoll", "Phi Phi Islands", "Tanah Lot"),
        Scene.CITY to listOf("Marina Bay Sands", "Tokyo Skytree", "Victoria Harbour", "Sydney Opera House", "Burj Khalifa", "Grand Palace"),
        Scene.MOUNTAINS to listOf("Pangong Tso", "Matterhorn", "Mount Fuji", "Valley of Flowers National Park", "Torres del Paine National Park", "Machu Picchu"),
        Scene.DESERT to listOf("Jaisalmer Fort", "Petra", "Wadi Rum", "Pyramids of Giza", "Thar Desert"),
        Scene.COUNTRYSIDE to listOf("Munnar", "Tuscany", "Hobbiton Movie Set", "Cotswolds", "Cliffs of Moher"),
    )
    private const val REFRESH_MS = 14L * 24 * 3600 * 1000
    private const val UA = "Packfare/0.22 (Android travel budget app; contact: packfare.app)"

    private fun dir(context: Context) = File(context.cacheDir, "wallpapers").apply { mkdirs() }

    /** Cached photos, downloading first when there are none or they're stale. Optionally only some scenes. */
    suspend fun load(context: Context, only: Set<Scene>? = null): List<WallpaperPhoto> = withContext(Dispatchers.IO) {
        val d = dir(context)
        val existing = d.listFiles { f -> f.extension == "jpg" }.orEmpty()
        val stale = existing.isEmpty() || existing.minOf { it.lastModified() } < System.currentTimeMillis() - REFRESH_MS
        if (stale) runCatching { download(d) }
        val all = d.listFiles { f -> f.extension == "jpg" }.orEmpty().sortedBy { it.name }.mapNotNull { f ->
            val scene = runCatching { Scene.valueOf(f.nameWithoutExtension.substringBefore("__")) }.getOrNull() ?: return@mapNotNull null
            if (only != null && scene !in only) return@mapNotNull null
            runCatching {
                val opts = BitmapFactory.Options().apply { inPreferredConfig = android.graphics.Bitmap.Config.RGB_565 }
                BitmapFactory.decodeFile(f.path, opts)?.let {
                    WallpaperPhoto(f.nameWithoutExtension.substringAfter("__").replace('_', ' '), scene, it.asImageBitmap())
                }
            }.getOrNull()
        }
        // Mix the scenes so neighbours differ: one from each scene in turn.
        val byScene = all.groupBy { it.scene }.values.map { it.shuffled().toMutableList() }
        buildList {
            while (byScene.any { it.isNotEmpty() }) byScene.forEach { l -> if (l.isNotEmpty()) add(l.removeAt(0)) }
        }
    }

    private fun download(d: File) {
        val sceneOf = titles.flatMap { (sc, l) -> l.map { it.lowercase() to sc } }.toMap()
        val all = titles.values.flatten()
        for (batch in all.chunked(20)) {
            val q = "https://en.wikipedia.org/w/api.php?action=query&format=json&formatversion=2&prop=pageimages" +
                "&piprop=thumbnail&pithumbsize=900&redirects=1&titles=" + URLEncoder.encode(batch.joinToString("|"), "UTF-8")
            val body = httpGet(q)?.toString(Charsets.UTF_8) ?: continue
            val root = JSONObject(body).optJSONObject("query") ?: continue
            val pages = root.optJSONArray("pages") ?: continue
            // Redirects/normalisations change the returned title; map them back to the title we asked for.
            val back = hashMapOf<String, String>()
            root.optJSONArray("normalized")?.let { n -> for (i in 0 until n.length()) n.getJSONObject(i).let { back[it.optString("to").lowercase()] = it.optString("from").lowercase() } }
            root.optJSONArray("redirects")?.let { n -> for (i in 0 until n.length()) n.getJSONObject(i).let { back[it.optString("to").lowercase()] = it.optString("from").lowercase() } }
            for (i in 0 until pages.length()) {
                val p = pages.getJSONObject(i)
                val src = p.optJSONObject("thumbnail")?.optString("source").orEmpty()
                if (src.isBlank()) continue
                val title = p.optString("title")
                val asked = generateSequence(title.lowercase()) { back[it] }.take(4).firstOrNull { it in sceneOf } ?: continue
                val scene = sceneOf.getValue(asked)
                val name = title.replace(Regex("[^A-Za-z0-9 ]"), "").trim().replace(' ', '_')
                if (name.isBlank()) continue
                val bytes = httpGet(src) ?: continue
                File(d, "${scene.name}__$name.jpg").writeBytes(bytes)
            }
        }
    }

    private fun httpGet(url: String): ByteArray? {
        val c = URL(url).openConnection() as HttpURLConnection
        return try {
            c.setRequestProperty("User-Agent", UA)
            c.connectTimeout = 10_000
            c.readTimeout = 15_000
            if (c.responseCode == 200) c.inputStream.use { it.readBytes() } else null
        } finally {
            c.disconnect()
        }
    }
}

/**
 * Faded destination photos from around the world that cross-fade slowly, for the Home tab. The page colour and
 * the compass are drawn once behind the whole app by [PageBackdrop]; this layer only adds the photos (or, with
 * no photos downloaded yet, a quiet drawn scene), plus one line of credit.
 */
@Composable
fun HomeBackdrop(modifier: Modifier = Modifier, scenes: Set<Scene>? = null) {
    val context = LocalContext.current
    var photos by remember { mutableStateOf<List<WallpaperPhoto>>(emptyList()) }
    var loaded by remember { mutableStateOf(false) }
    var index by remember { mutableIntStateOf(0) }
    val bg = pageColor(isSystemInDarkTheme())

    LaunchedEffect(scenes) {
        photos = DestinationPhotos.load(context, scenes)
        loaded = true
    }
    val count = if (photos.isNotEmpty()) photos.size else Scene.entries.size
    LaunchedEffect(count) {
        while (count > 1) {
            delay(9_000)
            index = (index + 1) % count
        }
    }

    Box(modifier.fillMaxSize()) {
        if (photos.isNotEmpty()) {
            Crossfade(targetState = index % photos.size, animationSpec = tween(2500), label = "photo") { i ->
                Image(
                    bitmap = photos[i].image,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().alpha(0.22f),
                )
            }
            // Wash the photo toward the page colour so cards and text stay readable.
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(listOf(bg.copy(alpha = 0.5f), bg.copy(alpha = 0.1f), bg.copy(alpha = 0.7f))),
                ),
            )
            Text(
                photos[index % photos.size].title + " · photo: Wikimedia Commons, open licence",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f),
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 92.dp),
            )
        } else if (loaded) {
            Crossfade(targetState = Scene.entries[index % Scene.entries.size], animationSpec = tween(2500), label = "scene") { sc ->
                SceneFallback(sc, MaterialTheme.colorScheme.primary.copy(alpha = 0.14f), MaterialTheme.colorScheme.tertiary.copy(alpha = 0.18f), Modifier.fillMaxSize())
            }
        }
    }
}

/** A quiet drawn scene for when no photo is available offline: mountains, coast, dunes, skyline, domes, hills. */
@Composable
fun SceneFallback(scene: Scene, ink: Color, accent: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val base = h * 0.86f
        fun ridge(y: Float, amp: Float, step: Float, col: Color, phase: Float = 0f) {
            val path = Path().apply {
                moveTo(0f, h)
                lineTo(0f, y)
                var x = 0f
                var up = true
                while (x <= w + step) {
                    lineTo(x, if (up) y - amp * (0.6f + 0.4f * sin(x / w * 7f + phase)) else y)
                    up = !up
                    x += step
                }
                lineTo(w, h); close()
            }
            drawPath(path, col)
        }
        drawCircle(accent, w * 0.09f, Offset(w * 0.78f, h * 0.62f))
        when (scene) {
            Scene.MOUNTAINS -> { ridge(base - h * 0.10f, h * 0.20f, w * 0.22f, ink, 0f); ridge(base, h * 0.12f, w * 0.17f, ink, 2f) }
            Scene.COAST, Scene.ISLAND -> {
                for (k in 0 until 4) {
                    val y = base - h * 0.02f * k
                    val wave = Path().apply {
                        moveTo(0f, y)
                        var x = 0f
                        while (x < w) { quadraticBezierTo(x + w * 0.06f, y - h * 0.012f, x + w * 0.12f, y); x += w * 0.12f }
                    }
                    drawPath(wave, ink, style = Stroke(2.5.dp.toPx()))
                }
                if (scene == Scene.ISLAND) {
                    val trunk = Path().apply { moveTo(w * 0.30f, base - h * 0.02f); quadraticBezierTo(w * 0.33f, base - h * 0.10f, w * 0.30f, base - h * 0.16f) }
                    drawPath(trunk, ink, style = Stroke(4.dp.toPx(), cap = StrokeCap.Round))
                    for (a in listOf(-40f, 10f, 60f, 150f)) {
                        rotate(a, pivot = Offset(w * 0.30f, base - h * 0.16f)) {
                            drawLine(ink, Offset(w * 0.30f, base - h * 0.16f), Offset(w * 0.30f, base - h * 0.20f), strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
                        }
                    }
                }
            }
            Scene.DESERT -> { ridge(base - h * 0.02f, h * 0.05f, w * 0.30f, ink, 1f); ridge(base + h * 0.03f, h * 0.04f, w * 0.25f, ink, 4f) }
            Scene.CITY -> {
                var x = 0f
                var i = 0
                while (x < w) {
                    val bw = w * (0.05f + 0.02f * (i % 3))
                    val bh = h * (0.08f + 0.05f * ((i * 7) % 5))
                    drawRect(ink, Offset(x, base - bh), androidx.compose.ui.geometry.Size(bw, bh + h * 0.14f))
                    x += bw + w * 0.01f
                    i++
                }
            }
            Scene.TEMPLES, Scene.OLDTOWN -> {
                for (k in 0 until 3) {
                    val cx = w * (0.22f + 0.28f * k)
                    val bw = w * 0.16f
                    val bh = h * (0.08f + 0.03f * (k % 2))
                    drawRect(ink, Offset(cx - bw / 2, base - bh), androidx.compose.ui.geometry.Size(bw, bh + h * 0.14f))
                    drawCircle(ink, bw / 2, Offset(cx, base - bh))
                    drawLine(ink, Offset(cx, base - bh - bw / 2), Offset(cx, base - bh - bw / 2 - h * 0.03f), strokeWidth = 3.dp.toPx())
                }
            }
            Scene.COUNTRYSIDE -> { ridge(base - h * 0.05f, h * 0.06f, w * 0.30f, ink, 0.5f); ridge(base + h * 0.02f, h * 0.05f, w * 0.24f, ink, 3f) }
        }
    }
}

/**
 * Solid page colour plus the friendly compass, painted once behind every screen. Screens use a
 * transparent theme background, so the compass shows through on all of them. It sits a little above
 * the middle, which is where the Scan a bill tile lives on Home.
 */
@Composable
fun PageBackdrop(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val scheme = MaterialTheme.colorScheme
    Box(modifier.fillMaxSize().background(pageColor(dark))) {
        CompassBackdrop(
            Modifier.fillMaxSize(),
            ink = scheme.primary.copy(alpha = if (dark) 0.16f else 0.17f),
            needle = scheme.tertiary.copy(alpha = if (dark) 0.34f else 0.40f),
            page = pageColor(dark),
        )
        content()
    }
}

/**
 * A vintage compass with a bit of personality: it swings its needle on arrival and wobbles to a
 * jaunty tilt, and the whole dial bobs gently. A dotted trail
 * and two sparkles keep it company. Decorative only; it never takes touches.
 */
@Composable
fun CompassBackdrop(
    modifier: Modifier = Modifier,
    ink: Color,
    needle: Color,
    page: Color,
    centerYFraction: Float = 0.36f,
) {
    val swing = remember { Animatable(-70f) }
    LaunchedEffect(Unit) {
        // Overshoot and settle like a real needle finding north-ish, then drift gently.
        swing.animateTo(26f, spring(dampingRatio = 0.22f, stiffness = Spring.StiffnessVeryLow))
        while (true) {
            swing.animateTo(19f, tween(4500, easing = FastOutSlowInEasing))
            swing.animateTo(31f, tween(4500, easing = FastOutSlowInEasing))
        }
    }
    val inf = rememberInfiniteTransition(label = "compass")
    val bob by inf.animateFloat(
        initialValue = -3f, targetValue = 3f,
        animationSpec = infiniteRepeatable(tween(6000, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "bob",
    )
    val dash = PathEffect.dashPathEffect(floatArrayOf(2f, 14f))

    Canvas(modifier) {
        val c = Offset(size.width * 0.5f, size.height * centerYFraction)
        val r = min(size.width, size.height) * 0.38f
        val thin = 1.dp.toPx()

        // Dotted trail wandering in from the left, as if the compass had been somewhere.
        val trail = Path().apply {
            moveTo(-20f, c.y + r * 0.95f)
            cubicTo(size.width * 0.12f, c.y + r * 0.40f, size.width * 0.22f, c.y + r * 1.25f, c.x - r * 0.35f, c.y + r * 0.88f)
        }
        drawPath(trail, needle, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, pathEffect = dash))
        // ...and it ends at a little map pin.
        val pin = Offset(c.x - r * 0.35f, c.y + r * 0.88f)
        drawPath(
            Path().apply { moveTo(pin.x, pin.y); lineTo(pin.x - r * 0.05f, pin.y - r * 0.11f); lineTo(pin.x + r * 0.05f, pin.y - r * 0.11f); close() },
            needle,
        )
        drawCircle(needle, r * 0.06f, Offset(pin.x, pin.y - r * 0.15f))
        drawCircle(page, r * 0.022f, Offset(pin.x, pin.y - r * 0.15f))

        rotate(bob, pivot = c) {
            drawCircle(ink, r, c, style = Stroke(3.dp.toPx()))
            drawCircle(ink, r * 0.93f, c, style = Stroke(thin))
            drawCircle(ink, r * 0.64f, c, style = Stroke(thin))
            drawCircle(ink, r * 1.03f, c, style = Stroke(thin))        // outer bezel
            drawCircle(ink, r * 0.30f, c, style = Stroke(thin))
            drawCircle(ink, r * 0.185f, c, style = Stroke(thin, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3f, 6f))))
            // Little dots on the bezel at every 30 degrees.
            for (i in 0 until 12) {
                val a = Math.toRadians(i * 30.0 - 90.0)
                drawCircle(ink, 2.2.dp.toPx(), Offset(c.x + cos(a).toFloat() * r * 1.015f, c.y + sin(a).toFloat() * r * 1.015f))
            }
            // North marker (lubber triangle) on the bezel.
            drawPath(
                Path().apply { moveTo(c.x, c.y - r * 1.045f); lineTo(c.x - r * 0.04f, c.y - r * 1.10f); lineTo(c.x + r * 0.04f, c.y - r * 1.10f); close() },
                needle,
            )
            // Minor rose points between the main eight (16-point star).
            for (k in 0 until 8) {
                val a = Math.toRadians(k * 45.0 + 22.5 - 90.0)
                val side = Math.toRadians(k * 45.0 + 22.5)
                val len = r * 0.40f
                val w = r * 0.028f
                val tip = Offset(c.x + cos(a).toFloat() * len, c.y + sin(a).toFloat() * len)
                val l = Offset(c.x + cos(side).toFloat() * w, c.y + sin(side).toFloat() * w)
                val rr = Offset(c.x - cos(side).toFloat() * w, c.y - sin(side).toFloat() * w)
                drawPath(Path().apply { moveTo(tip.x, tip.y); lineTo(l.x, l.y); lineTo(rr.x, rr.y); close() }, ink.copy(alpha = ink.alpha * 0.8f))
            }

            for (i in 0 until 72) {
                val a = Math.toRadians(i * 5.0 - 90.0)
                val len = when { i % 6 == 0 -> r * 0.13f; i % 2 == 0 -> r * 0.07f; else -> r * 0.04f }
                val outer = r * 0.93f
                drawLine(
                    ink,
                    Offset(c.x + cos(a).toFloat() * (outer - len), c.y + sin(a).toFloat() * (outer - len)),
                    Offset(c.x + cos(a).toFloat() * outer, c.y + sin(a).toFloat() * outer),
                    strokeWidth = if (i % 6 == 0) 2.dp.toPx() else thin,
                )
            }
            for (k in 0 until 8) {
                val a = Math.toRadians(k * 45.0 - 90.0)
                val side = Math.toRadians(k * 45.0)
                val len = if (k % 2 == 0) r * 0.86f else r * 0.55f
                val w = if (k % 2 == 0) r * 0.07f else r * 0.045f
                val tip = Offset(c.x + cos(a).toFloat() * len, c.y + sin(a).toFloat() * len)
                val l = Offset(c.x + cos(side).toFloat() * w, c.y + sin(side).toFloat() * w)
                val rr = Offset(c.x - cos(side).toFloat() * w, c.y - sin(side).toFloat() * w)
                drawPath(Path().apply { moveTo(tip.x, tip.y); lineTo(l.x, l.y); lineTo(rr.x, rr.y); close() }, ink)
            }

            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.argb(
                    (ink.alpha * 255 * 1.6f).toInt().coerceAtMost(255),
                    (ink.red * 255).toInt(), (ink.green * 255).toInt(), (ink.blue * 255).toInt(),
                )
                textAlign = android.graphics.Paint.Align.CENTER
                textSize = r * 0.13f
                typeface = android.graphics.Typeface.create(android.graphics.Typeface.SERIF, android.graphics.Typeface.BOLD)
            }
            val lr = r * 1.12f
            val canvas = drawContext.canvas.nativeCanvas
            val dy = paint.textSize * 0.35f
            canvas.drawText("N", c.x, c.y - lr + dy, paint)
            canvas.drawText("S", c.x, c.y + lr + dy, paint)
            canvas.drawText("E", c.x + lr, c.y + dy, paint)
            canvas.drawText("W", c.x - lr, c.y + dy, paint)
            // Intercardinal letters and degree numerals, smaller and fainter.
            val small = android.graphics.Paint(paint).apply { textSize = r * 0.075f; alpha = (paint.alpha * 0.8f).toInt() }
            val sdy = small.textSize * 0.35f
            listOf("NE" to 45.0, "SE" to 135.0, "SW" to 225.0, "NW" to 315.0).forEach { (t, deg) ->
                val a = Math.toRadians(deg - 90.0)
                canvas.drawText(t, c.x + cos(a).toFloat() * r * 1.12f, c.y + sin(a).toFloat() * r * 1.12f + sdy, small)
            }
            val nums = android.graphics.Paint(small).apply { textSize = r * 0.052f; alpha = (paint.alpha * 0.6f).toInt() }
            val ndy = nums.textSize * 0.35f
            for (deg in 30..330 step 30) {
                if (deg % 90 == 0) continue
                val a = Math.toRadians(deg - 90.0)
                canvas.drawText("$deg", c.x + cos(a).toFloat() * r * 1.12f * 0.985f, c.y + sin(a).toFloat() * r * 1.12f * 0.985f + ndy, nums)
            }

            rotate(swing.value, pivot = c) {
                val half = r * 0.075f
                drawPath(Path().apply { moveTo(c.x, c.y - r * 0.74f); lineTo(c.x + half, c.y); lineTo(c.x - half, c.y); close() }, needle)
                drawPath(Path().apply { moveTo(c.x, c.y + r * 0.74f); lineTo(c.x + half, c.y); lineTo(c.x - half, c.y); close() }, ink)
            }

            // Brass-style hub: a ring around a jewel.
            val hub = r * 0.07f
            drawCircle(ink.copy(alpha = ink.alpha * 1.8f), hub, c)
            drawCircle(page, hub * 0.45f, c)
            drawCircle(ink.copy(alpha = ink.alpha * 1.8f), hub * 1.7f, c, style = Stroke(thin))
        }

        // Two sparkles.
        fun sparkle(p: Offset, s: Float, col: Color) {
            val path = Path().apply {
                moveTo(p.x, p.y - s); quadraticBezierTo(p.x, p.y, p.x + s, p.y)
                quadraticBezierTo(p.x, p.y, p.x, p.y + s); quadraticBezierTo(p.x, p.y, p.x - s, p.y)
                quadraticBezierTo(p.x, p.y, p.x, p.y - s); close()
            }
            drawPath(path, col)
        }
        sparkle(Offset(c.x + r * 1.02f, c.y - r * 0.92f), r * 0.11f, needle)
        sparkle(Offset(c.x - r * 1.08f, c.y - r * 0.55f), r * 0.07f, ink.copy(alpha = ink.alpha * 2f))
    }
}
