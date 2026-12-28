package com.example.familytracker.data.device

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.net.URL

object ProfilePhotoProcessor {

    private const val TARGET_SIZE_PX = 160
    private const val JPEG_QUALITY = 76
    private const val DATA_URI_PREFIX = "data:image/jpeg;base64,"

    private val bitmapCache = LruCache<String, ImageBitmap>(32)

    /**
     * Loads a gallery photo URI, center-crops to a square, resizes to 160x160,
     * and encodes as a compact (~8-14 KB) base64 JPEG data URI so it stores cleanly
     * in Supabase Postgres without requiring Cloud Storage.
     */
    suspend fun encodeGalleryUriToDataUri(context: Context, uri: Uri): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: error("Could not read selected image.")

                // First decode bounds to downsample safely for large camera photos
                val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, boundsOpts)
                val minSide = minOf(boundsOpts.outWidth, boundsOpts.outHeight).coerceAtLeast(1)
                var sampleSize = 1
                while (minSide / (sampleSize * 2) >= TARGET_SIZE_PX) {
                    sampleSize *= 2
                }

                val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts)
                    ?: error("Unsupported image format.")

                // Center-crop square
                val cropSize = minOf(decoded.width, decoded.height)
                val startX = (decoded.width - cropSize) / 2
                val startY = (decoded.height - cropSize) / 2
                val square = Bitmap.createBitmap(decoded, startX, startY, cropSize, cropSize)
                val scaled = Bitmap.createScaledBitmap(square, TARGET_SIZE_PX, TARGET_SIZE_PX, true)

                val out = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
                val encoded = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)

                val dataUri = "$DATA_URI_PREFIX$encoded"
                bitmapCache.put(dataUri.hashCode().toString(), scaled.asImageBitmap())

                if (square !== decoded) square.recycle()
                decoded.recycle()

                dataUri
            }
        }

    /**
     * Decodes a cached base64 data URI or fetches an HTTPS avatar URL (e.g. Google profile photo)
     * into an ImageBitmap with in-memory LRU caching.
     */
    suspend fun decodeToImageBitmap(photoUrl: String?): ImageBitmap? {
        if (photoUrl.isNullOrBlank()) return null
        val cacheKey = photoUrl.hashCode().toString()
        bitmapCache.get(cacheKey)?.let { return it }

        val bmp = withContext(Dispatchers.IO) {
            runCatching {
                val bytes = if (photoUrl.startsWith("data:image", ignoreCase = true)) {
                    val base64Part = photoUrl.substringAfter("base64,", "")
                    if (base64Part.isBlank()) return@runCatching null
                    Base64.decode(base64Part, Base64.DEFAULT)
                } else if (photoUrl.startsWith("http://") || photoUrl.startsWith("https://")) {
                    URL(photoUrl).openStream().use { it.readBytes() }
                } else {
                    return@runCatching null
                }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
            }.getOrNull()
        }

        if (bmp != null) {
            bitmapCache.put(cacheKey, bmp)
        }
        return bmp
    }
}
