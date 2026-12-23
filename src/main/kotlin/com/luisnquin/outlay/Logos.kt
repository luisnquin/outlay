package com.luisnquin.outlay

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.ImageDecoder
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.ColorUtils
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import java.text.Normalizer
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

val SLUG = Regex("[a-z0-9-]+")

private const val MAX_BYTES = 5_000_000
private const val ICON_SIZE = 192

class Logo(val image: ImageBitmap, val light: Boolean, val full: Boolean)

private fun String.slug() = Normalizer.normalize(trim().lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}"), "").replace(Regex("[^a-z0-9]+"), "-")

object Logos {
    private val cache = ConcurrentHashMap<String, Logo>()
    private val missing = ConcurrentHashMap.newKeySet<String>()
    private var slugs = emptyList<String>()

    fun custom(context: Context, slug: String) = File(context.filesDir, "icons/$slug")

    fun find(context: Context, name: String): Logo? {
        val words = name.slug().split("-").filter { it.isNotEmpty() }
        return words.indices.map { words.dropLast(it).joinToString("-") }.firstNotNullOfOrNull { load(context, it) ?: load(context, "banco-$it") }
    }

    @Throws(IOException::class)
    suspend fun download(context: Context, url: String): String? {
        val address = "https://" + url.trim().substringAfter("://")
        val slug = "url-" + Integer.toHexString(address.hashCode())
        val saved = withContext(Dispatchers.IO) {
            val bitmap = fetch(address)?.let(::decode) ?: return@withContext false
            val file = custom(context, slug)
            file.parentFile?.mkdirs()
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        cache.remove(slug)
        expect(slug)
        return slug.takeIf { saved }
    }

    private fun fetch(address: String): ByteArray? {
        val connection = URL(address).openConnection() as HttpURLConnection
        connection.connectTimeout = 10_000
        connection.readTimeout = 10_000
        connection.setRequestProperty("User-Agent", "Outlay")
        try {
            if (connection.responseCode != 200) throw IOException("HTTP ${connection.responseCode}")
            val bytes = ByteArrayOutputStream()
            val buffer = ByteArray(16_384)
            connection.inputStream.use { input ->
                while (bytes.size() <= MAX_BYTES) {
                    val count = input.read(buffer)
                    if (count < 0) return bytes.toByteArray()
                    bytes.write(buffer, 0, count)
                }
            }
            return null
        } finally {
            connection.disconnect()
        }
    }

    private fun decode(bytes: ByteArray): Bitmap? = try {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(ByteBuffer.wrap(bytes))) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val scale = ICON_SIZE.toFloat() / maxOf(info.size.width, info.size.height)
            if (scale < 1) decoder.setTargetSize(maxOf(1, (info.size.width * scale).toInt()), maxOf(1, (info.size.height * scale).toInt()))
        }
    } catch (_: ImageDecoder.DecodeException) {
        // ignored: the file is not an image, which the editor reports on null; network errors still reach it
        null
    }

    fun expect(slug: String) = missing.remove(slug)

    private fun load(context: Context, slug: String): Logo? = cache[slug] ?: run {
        if (slug in missing) return null
        val bitmap = open(context, slug)?.use(BitmapFactory::decodeStream)
        if (bitmap == null) {
            missing += slug
            return null
        }
        Logo(bitmap.asImageBitmap(), bitmap.isLight(), bitmap.isFull()).also { cache[slug] = it }
    }

    private fun open(context: Context, slug: String): InputStream? = try {
        custom(context, slug).takeIf { it.exists() }?.inputStream() ?: context.assets.open("icons/$slug.webp")
    } catch (_: FileNotFoundException) {
        // ignored: no icon has this name, so the caller draws the placeholder; other read errors still throw
        null
    }

    private fun Bitmap.isFull() = width == height && listOf(0, width - 1).all { x -> listOf(0, height - 1).all { y -> Color.alpha(getPixel(x, y)) == 255 } }

    private fun Bitmap.isLight(): Boolean {
        val pixels = IntArray(width * height).also { getPixels(it, 0, width, 0, 0, width, height) }
        val solid = pixels.filter { Color.alpha(it) > 128 }
        return solid.isNotEmpty() && solid.all { ColorUtils.calculateLuminance(it) > 0.7 }
    }

    fun search(context: Context, query: String): List<String> {
        val wanted = query.slug()
        if (wanted.length < 2) return emptyList()
        if (slugs.isEmpty()) {
            val own = File(context.filesDir, "icons").list().orEmpty().toList()
            slugs = (own + context.assets.list("icons").orEmpty().map { it.removeSuffix(".webp") }).distinct()
        }
        return slugs.filter { wanted in it }.sortedWith(compareBy({ !it.startsWith(wanted) }, { it.length })).take(20)
    }

    fun title(slug: String) = slug.split("-").joinToString(" ") { it.replaceFirstChar(Char::uppercase) }
}
