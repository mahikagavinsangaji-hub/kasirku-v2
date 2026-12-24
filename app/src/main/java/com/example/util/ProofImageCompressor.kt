package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

data class CompressedProofImage(
    val bytes: ByteArray,
    val mimeType: String,
    val fileName: String,
    val width: Int,
    val height: Int
)

/**
 * Mengompres foto bukti pembayaran di perangkat sebelum dikirim ke server hosting.
 * Sisi terpanjang dibatasi maksimal 1280 px & format WebP kualitas 72 sehingga hemat kuota
 * serta meminimalkan pemakaian disk server (gambar tidak pernah disimpan sebagai BLOB di DB).
 */
object ProofImageCompressor {
    private const val MAX_EDGE_PX = 1280
    private const val QUALITY = 72
    private const val MAX_RAW_BYTES = 15 * 1024 * 1024 // batas aman decode lokal

    suspend fun compressFromUri(
        context: Context,
        uri: Uri,
        maxEdgePx: Int = MAX_EDGE_PX,
        quality: Int = QUALITY
    ): CompressedProofImage = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val rawBytes = resolver.openInputStream(uri)?.use { input ->
            val buf = ByteArrayOutputStream()
            val chunk = ByteArray(16 * 1024)
            var total = 0
            while (true) {
                val read = input.read(chunk)
                if (read <= 0) break
                total += read
                if (total > MAX_RAW_BYTES) {
                    throw IllegalArgumentException("Ukuran gambar terlalu besar (maks. 15 MB).")
                }
                buf.write(chunk, 0, read)
            }
            buf.toByteArray()
        } ?: throw IllegalArgumentException("Gagal membaca gambar bukti pembayaran.")

        // Baca dimensi terlebih dahulu agar hemat RAM
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            throw IllegalArgumentException("Format file gambar tidak valid.")
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxEdgePx)
        }
        val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts)
            ?: throw IllegalArgumentException("Gambar bukti pembayaran tidak dapat diproses.")

        val oriented = applyExifOrientation(decoded, rawBytes)
        val resized = scaleDownIfNeeded(oriented, maxEdgePx)

        // Ratakan transparansi ke latar putih agar screenshot struk tetap tajam & hemat ukuran
        val flattened = Bitmap.createBitmap(resized.width, resized.height, Bitmap.Config.ARGB_8888)
        Canvas(flattened).apply {
            drawColor(Color.WHITE)
            drawBitmap(resized, 0f, 0f, null)
        }

        val output = ByteArrayOutputStream()
        val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Bitmap.CompressFormat.WEBP_LOSSY
        } else {
            @Suppress("DEPRECATION")
            Bitmap.CompressFormat.WEBP
        }
        val ok = flattened.compress(format, quality.coerceIn(45, 90), output)
        val finalMime: String
        val finalExt: String
        if (ok && output.size() > 0) {
            finalMime = "image/webp"
            finalExt = "webp"
        } else {
            output.reset()
            flattened.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(45, 90), output)
            finalMime = "image/jpeg"
            finalExt = "jpg"
        }

        val width = flattened.width
        val height = flattened.height
        if (flattened !== resized) flattened.recycle()
        if (resized !== oriented) resized.recycle()
        if (oriented !== decoded) oriented.recycle()
        decoded.recycle()

        CompressedProofImage(
            bytes = output.toByteArray(),
            mimeType = finalMime,
            fileName = "proof_${System.currentTimeMillis()}.$finalExt",
            width = width,
            height = height
        )
    }

    private fun calculateInSampleSize(width: Int, height: Int, maxEdge: Int): Int {
        var sample = 1
        var longest = max(width, height)
        while (longest / 2 >= maxEdge) {
            sample *= 2
            longest /= 2
        }
        return sample
    }

    private fun applyExifOrientation(bitmap: Bitmap, rawBytes: ByteArray): Bitmap {
        val orientation = runCatching {
            ExifInterface(rawBytes.inputStream()).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val degrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (degrees == 0f) return bitmap

        val matrix = Matrix().apply { postRotate(degrees) }
        return runCatching {
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        }.getOrDefault(bitmap)
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxEdge: Int): Bitmap {
        val longest = max(bitmap.width, bitmap.height)
        if (longest <= maxEdge) return bitmap
        val ratio = maxEdge.toFloat() / longest.toFloat()
        val dstW = (bitmap.width * ratio).roundToInt().coerceAtLeast(1)
        val dstH = (bitmap.height * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, dstW, dstH, true)
    }
}
