package com.example.data.storage

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

private const val TAG = "ScreenshotVault"
private const val VAULT_DIR = "screenshots"
private const val MAX_DIMENSION_PX = 1440
private const val JPEG_QUALITY = 86

/**
 * Menyimpan salinan screenshot Facebook ke penyimpanan internal privat aplikasi
 * (`filesDir/screenshots/`) agar terpisah dari galeri foto pribadi pengguna.
 */
object ScreenshotVault {
    private fun ensureVaultDir(context: Context): File {
        val dir = File(context.applicationContext.filesDir, VAULT_DIR)
        if (!dir.exists()) {
            dir.mkdirs()
        }
        return dir
    }

    suspend fun saveBitmap(context: Context, bitmap: Bitmap): String = withContext(Dispatchers.IO) {
        val scaled = scaleDownIfNeeded(bitmap, MAX_DIMENSION_PX)
        val outFile = File(ensureVaultDir(context), "ss_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}.jpg")
        FileOutputStream(outFile).use { stream ->
            scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, stream)
        }
        if (scaled !== bitmap) {
            scaled.recycle()
        }
        outFile.absolutePath
    }

    suspend fun importFromUri(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
        try {
            val resolver = context.applicationContext.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            val sampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, MAX_DIMENSION_PX)
            val decodeOptions = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOptions)
            } ?: return@withContext null

            val savedPath = saveBitmap(context, decoded)
            decoded.recycle()
            savedPath
        } catch (e: Exception) {
            Log.e(TAG, "Gagal menyalin gambar dari URI ke brankas lokal", e)
            null
        }
    }

    suspend fun loadBitmapForAi(localPath: String, maxDim: Int = 1280): Bitmap? = withContext(Dispatchers.IO) {
        try {
            val file = File(localPath)
            if (!file.exists()) return@withContext null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(localPath, bounds)
            val opts = BitmapFactory.Options().apply {
                inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxDim)
            }
            BitmapFactory.decodeFile(localPath, opts)
        } catch (e: Exception) {
            Log.e(TAG, "Gagal memuat bitmap screenshot: $localPath", e)
            null
        }
    }

    suspend fun deleteFile(localPath: String?) = withContext(Dispatchers.IO) {
        if (localPath.isNullOrBlank()) return@withContext
        try {
            val file = File(localPath)
            if (file.exists()) file.delete()
        } catch (e: Exception) {
            Log.w(TAG, "Gagal menghapus file screenshot: $localPath", e)
        }
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxDim: Int): Bitmap {
        val largest = max(bitmap.width, bitmap.height)
        if (largest <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / largest.toFloat()
        val targetW = (bitmap.width * ratio).roundToInt().coerceAtLeast(1)
        val targetH = (bitmap.height * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }

    private fun calculateInSampleSize(width: Int, height: Int, maxDim: Int): Int {
        var inSampleSize = 1
        if (width > maxDim || height > maxDim) {
            val halfW = width / 2
            val halfH = height / 2
            while ((halfW / inSampleSize) >= maxDim || (halfH / inSampleSize) >= maxDim) {
                inSampleSize *= 2
            }
        }
        return inSampleSize.coerceAtLeast(1)
    }
}
