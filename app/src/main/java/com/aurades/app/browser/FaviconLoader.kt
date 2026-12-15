package com.aurades.app.browser

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.net.URI
import java.util.concurrent.TimeUnit

/**
 * Pure, unit-testable URL & monogram helpers for fetching high-resolution website favicons.
 */
object FaviconUrlHelper {

    fun extractHost(pageUrl: String): String? {
        val trimmed = pageUrl.trim()
        if (trimmed.isEmpty()) return null
        return try {
            val withScheme = if (trimmed.contains("://")) trimmed else "https://$trimmed"
            val host = URI(withScheme).host?.lowercase()?.trimEnd('.')
            host?.takeIf { it.isNotBlank() && it.contains('.') }
        } catch (_: Exception) {
            null
        }
    }

    fun buildGoogleFaviconUrl(pageUrl: String): String? {
        val host = extractHost(pageUrl) ?: return null
        return "https://www.google.com/s2/favicons?domain=$host&sz=128"
    }

    fun extractInitialLetter(title: String?, url: String): String {
        val titleChar = title?.trim()?.firstOrNull { it.isLetterOrDigit() }
        if (titleChar != null) return titleChar.uppercaseChar().toString()

        val host = extractHost(url)
            ?.removePrefix("www.")
            ?.removePrefix("m.")
        val hostChar = host?.firstOrNull { it.isLetterOrDigit() }
        return hostChar?.uppercaseChar()?.toString() ?: "W"
    }
}

/**
 * Lightweight two-tier (in-memory [LruCache] + app cache directory) asynchronous website favicon loader.
 */
object FaviconCache {

    private val memoryCache = LruCache<String, Bitmap>(96)

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    fun getMemoryCached(pageUrl: String): Bitmap? {
        val host = FaviconUrlHelper.extractHost(pageUrl) ?: return null
        return memoryCache.get(host)
    }

    suspend fun loadFavicon(context: Context, pageUrl: String): Bitmap? {
        val host = FaviconUrlHelper.extractHost(pageUrl) ?: return null
        memoryCache.get(host)?.let { return it }

        return withContext(Dispatchers.IO) {
            val cacheDir = File(context.applicationContext.cacheDir, "favicons").apply { mkdirs() }
            val safeFileName = host.replace(Regex("""[^a-z0-9._-]"""), "_") + ".png"
            val diskFile = File(cacheDir, safeFileName)

            // 1. Check disk cache
            if (diskFile.exists() && diskFile.length() > 32L) {
                try {
                    val decoded = BitmapFactory.decodeFile(diskFile.absolutePath)
                    if (decoded != null && decoded.width >= 12) {
                        memoryCache.put(host, decoded)
                        return@withContext decoded
                    }
                } catch (_: Exception) {
                    // Refetch if corrupt
                }
            }

            // 2. Fetch crisp 128px favicon from Google S2 endpoint
            val faviconUrl = FaviconUrlHelper.buildGoogleFaviconUrl(pageUrl) ?: return@withContext null
            try {
                val req = Request.Builder()
                    .url(faviconUrl)
                    .header("User-Agent", "AuraPodPro/1.0")
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@withContext null
                    val bytes = resp.body?.bytes() ?: return@withContext null
                    if (bytes.size < 32 || bytes.size > 512 * 1024) return@withContext null
                    val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                        ?: return@withContext null
                    if (decoded.width < 12) return@withContext null
                    try {
                        diskFile.writeBytes(bytes)
                    } catch (_: Exception) {
                        // Disk write optional
                    }
                    memoryCache.put(host, decoded)
                    decoded
                }
            } catch (_: Exception) {
                null
            }
        }
    }
}

/**
 * Renders the real cached website favicon with a crisp initial-letter monogram fallback when offline.
 */
@Composable
fun WebsiteFavicon(
    url: String,
    title: String?,
    accentColor: Color,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    cornerRadius: Dp = 7.dp
) {
    val context = LocalContext.current
    var bitmap by remember(url) { mutableStateOf(FaviconCache.getMemoryCached(url)) }

    LaunchedEffect(url) {
        if (bitmap == null) {
            bitmap = FaviconCache.loadFavicon(context, url)
        }
    }

    val shape = RoundedCornerShape(cornerRadius)
    val loaded = bitmap
    if (loaded != null) {
        Image(
            bitmap = loaded.asImageBitmap(),
            contentDescription = title,
            contentScale = ContentScale.Crop,
            modifier = modifier
                .size(size)
                .clip(shape)
                .background(Color.White.copy(alpha = 0.08f))
        )
    } else {
        val initial = remember(title, url) {
            FaviconUrlHelper.extractInitialLetter(title, url)
        }
        Box(
            modifier = modifier
                .size(size)
                .clip(shape)
                .background(accentColor.copy(alpha = 0.22f)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = initial,
                color = Color.White,
                fontSize = (size.value * 0.50f).sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
