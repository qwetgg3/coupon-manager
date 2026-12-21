package com.discount.coupon.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import kotlin.math.max

object ImageStore {

    private const val MAX_EDGE = 2400
    private const val JPEG_QUALITY = 92

    private fun couponsDir(context: Context): File =
        File(context.filesDir, "coupons").apply { mkdirs() }

    fun newCameraFile(context: Context): File {
        val dir = File(context.cacheDir, "camera").apply { mkdirs() }
        return File(dir, "CAM_${System.currentTimeMillis()}.jpg")
    }

    /** Copies a picked gallery image into app-private storage, downscaled and upright. */
    fun importFromUri(context: Context, uri: Uri): String {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IOException("无法读取所选图片")
        return saveBytes(context, bytes)
    }

    /** Imports a camera capture into app-private storage and removes the cache copy. */
    fun importFromFile(context: Context, path: String): String {
        val source = File(path)
        val bytes = try {
            source.readBytes()
        } finally {
            source.delete()
        }
        return saveBytes(context, bytes)
    }

    private fun saveBytes(context: Context, bytes: ByteArray): String {
        val bitmap = decodeUpright(bytes) ?: throw IOException("图片解码失败，请换一张图片试试")
        val file = File(couponsDir(context), "IMG_${System.currentTimeMillis()}.jpg")
        try {
            FileOutputStream(file).use { output ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, output)
            }
        } finally {
            bitmap.recycle()
        }
        return file.absolutePath
    }

    private fun decodeUpright(bytes: ByteArray): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sampleSize = 1
        val longest = max(bounds.outWidth, bounds.outHeight)
        while (longest / (sampleSize * 2) >= MAX_EDGE) {
            sampleSize *= 2
        }

        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: return null

        val orientation = runCatching {
            ExifInterface(ByteArrayInputStream(bytes))
                .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return decoded
        }
        return try {
            Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
                .also { if (it != decoded) decoded.recycle() }
        } catch (_: Exception) {
            decoded
        }
    }

    /** Validates, normalizes and stores photo bytes from an imported backup. */
    fun restoreBackupBytes(context: Context, bytes: ByteArray): String {
        if (bytes.isEmpty()) throw IOException("图片数据为空")
        val bitmap = decodeUpright(bytes) ?: throw IOException("备份中的图片无法解码")
        val file = File(
            couponsDir(context),
            "IMG_${System.currentTimeMillis()}_${java.util.UUID.randomUUID().toString().take(8)}.jpg",
        )
        try {
            FileOutputStream(file).use { output ->
                if (!bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, output)) {
                    throw IOException("备份图片写入失败")
                }
            }
        } catch (t: Throwable) {
            file.delete()
            throw t
        } finally {
            bitmap.recycle()
        }
        return file.absolutePath
    }

    fun delete(path: String?) {
        if (path.isNullOrBlank()) return
        runCatching { File(path).delete() }
    }

    fun clearAll(context: Context) {
        couponsDir(context).listFiles()?.forEach { it.delete() }
    }

    fun storageBytes(context: Context): Long =
        couponsDir(context).listFiles()?.sumOf { it.length() } ?: 0L

    fun count(context: Context): Int =
        couponsDir(context).listFiles()?.size ?: 0
}
