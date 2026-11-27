package org.example.personalagent.platform.attachment

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID

data class StoredImage(
    val path: String,
    val name: String
)

object ImageAttachmentStore {
    private const val MAX_SOURCE_BYTES = 20L * 1024 * 1024
    private const val DECODE_MAX_EDGE = 3200
    private const val OUTPUT_MAX_EDGE = 2560
    private const val JPEG_QUALITY = 90

    suspend fun importFromUri(context: Context, uri: Uri): StoredImage? = withContext(Dispatchers.IO) {
        val declaredSize = try {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { it.statSize }
        } catch (e: Exception) {
            null
        }
        if (declaredSize != null && declaredSize > MAX_SOURCE_BYTES) {
            return@withContext null
        }
        val bytes = try {
            context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
        } catch (e: Exception) {
            null
        }
        importBytes(context, bytes)
    }

    suspend fun importFromFile(context: Context, file: File): StoredImage? = withContext(Dispatchers.IO) {
        if (file.length() > MAX_SOURCE_BYTES) {
            file.delete()
            return@withContext null
        }
        val bytes = try {
            file.readBytes()
        } catch (e: Exception) {
            null
        }
        val stored = importBytes(context, bytes)
        file.delete()
        stored
    }

    fun newCameraFile(context: Context): File {
        val dir = File(context.cacheDir, "camera").apply { mkdirs() }
        return File(dir, "camera_${System.currentTimeMillis()}.jpg")
    }

    fun readBytes(path: String): ByteArray? = try {
        File(path).readBytes()
    } catch (e: Exception) {
        null
    }

    fun delete(path: String?) {
        if (path.isNullOrBlank()) return
        try {
            File(path).delete()
        } catch (e: Exception) {
        }
    }

    suspend fun clear(context: Context) = withContext(Dispatchers.IO) {
        try {
            File(context.filesDir, "attachments/images").listFiles()?.forEach { it.delete() }
        } catch (e: Exception) {
        }
    }

    fun decodeThumbnail(path: String, maxEdge: Int = 720): Bitmap? = try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        var sample = 1
        while (bounds.outWidth / sample > maxEdge || bounds.outHeight / sample > maxEdge) {
            sample *= 2
        }
        BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
    } catch (e: Exception) {
        null
    }

    private fun importBytes(context: Context, bytes: ByteArray?): StoredImage? {
        if (bytes == null || bytes.isEmpty() || bytes.size > MAX_SOURCE_BYTES) return null
        val orientation = try {
            ExifInterface(ByteArrayInputStream(bytes)).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        } catch (e: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }
        val decoded = decodeScaled(bytes) ?: return null
        val oriented = applyOrientation(decoded, orientation)
        val compressed = compress(oriented) ?: return null
        val dir = File(context.filesDir, "attachments/images").apply { mkdirs() }
        val file = File(dir, "${UUID.randomUUID()}.jpg")
        return try {
            file.writeBytes(compressed)
            StoredImage(path = file.absolutePath, name = file.name)
        } catch (e: Exception) {
            null
        }
    }

    private fun decodeScaled(bytes: ByteArray): Bitmap? = try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        while (bounds.outWidth / sample > DECODE_MAX_EDGE || bounds.outHeight / sample > DECODE_MAX_EDGE) {
            sample *= 2
        }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply {
            inSampleSize = sample
        })
    } catch (e: OutOfMemoryError) {
        null
    } catch (e: Exception) {
        null
    }

    private fun applyOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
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
            else -> return bitmap
        }
        return try {
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        } catch (e: Exception) {
            bitmap
        }
    }

    private fun compress(bitmap: Bitmap): ByteArray? = try {
        val edge = maxOf(bitmap.width, bitmap.height)
        val scaled = if (edge > OUTPUT_MAX_EDGE) {
            val ratio = OUTPUT_MAX_EDGE.toFloat() / edge
            Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * ratio).toInt().coerceAtLeast(1),
                (bitmap.height * ratio).toInt().coerceAtLeast(1),
                true
            )
        } else {
            bitmap
        }
        val output = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, output)
        output.toByteArray()
    } catch (e: OutOfMemoryError) {
        null
    } catch (e: Exception) {
        null
    }
}