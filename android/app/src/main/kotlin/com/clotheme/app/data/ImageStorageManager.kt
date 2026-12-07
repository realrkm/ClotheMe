package com.clotheme.app.data

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import com.clotheme.core.ml.OfflineGarmentProcessor
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ImageStorageManager @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val wardrobeDir: File
        get() = File(context.filesDir, "wardrobe").apply { mkdirs() }

    private val capturesDir: File
        get() = File(context.filesDir, "captures").apply { mkdirs() }

    private val resultsDir: File
        get() = File(context.filesDir, "results").apply { mkdirs() }

    suspend fun copyUriToLocalCapture(uri: Uri, prefix: String = "person"): File =
        withContext(Dispatchers.IO) {
            val bitmap = decodeOrientedBitmap(uri)
                ?: throw IllegalArgumentException("Unable to read selected image.")
            val scaled = OfflineGarmentProcessor.scaleDown(bitmap, 1440)
            val target = File(capturesDir, "${prefix}_${UUID.randomUUID().toString().take(8)}.jpg")
            FileOutputStream(target).use { out ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 92, out)
            }
            target
        }

    suspend fun copyUriToWardrobeOriginal(uri: Uri): File = withContext(Dispatchers.IO) {
        val bitmap = decodeOrientedBitmap(uri)
            ?: throw IllegalArgumentException("Unable to read clothing image.")
        val scaled = OfflineGarmentProcessor.scaleDown(bitmap, 1440)
        val target = File(wardrobeDir, "orig_${UUID.randomUUID().toString().take(8)}.png")
        FileOutputStream(target).use { out ->
            scaled.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        target
    }

    suspend fun savePngBytesToWardrobe(bytes: ByteArray, prefix: String = "garment"): File =
        withContext(Dispatchers.IO) {
            val target = File(wardrobeDir, "${prefix}_${UUID.randomUUID().toString().take(8)}.png")
            target.writeBytes(bytes)
            target
        }

    suspend fun saveBitmapToWardrobe(bitmap: Bitmap, prefix: String = "garment"): File =
        withContext(Dispatchers.IO) {
            val target = File(wardrobeDir, "${prefix}_${UUID.randomUUID().toString().take(8)}.png")
            FileOutputStream(target).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            target
        }

    suspend fun saveResultBytes(bytes: ByteArray, resultId: String): File =
        withContext(Dispatchers.IO) {
            val target = File(resultsDir, "tryon_${resultId}.png")
            target.writeBytes(bytes)
            target
        }

    suspend fun compressForUpload(file: File, maxSide: Int = 1024): ByteArray =
        withContext(Dispatchers.IO) {
            val bitmap = BitmapFactory.decodeFile(file.absolutePath)
                ?: throw IllegalArgumentException("Image file missing or corrupted: ${file.name}")
            val scaled = OfflineGarmentProcessor.scaleDown(bitmap, maxSide)
            val stream = ByteArrayOutputStream()
            val format = if (file.extension.equals("png", ignoreCase = true)) {
                Bitmap.CompressFormat.PNG
            } else {
                Bitmap.CompressFormat.JPEG
            }
            scaled.compress(format, 90, stream)
            stream.toByteArray()
        }

    suspend fun saveToDeviceGallery(sourceFile: File, displayName: String): Boolean =
        withContext(Dispatchers.IO) {
            runCatching {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, "$displayName.png")
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/ClotheMe")
                        put(MediaStore.Images.Media.IS_PENDING, 1)
                    }
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: return@runCatching false
                resolver.openOutputStream(uri)?.use { out ->
                    sourceFile.inputStream().use { input -> input.copyTo(out) }
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    values.clear()
                    values.put(MediaStore.Images.Media.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                }
                true
            }.getOrDefault(false)
        }

    fun createShareIntent(file: File, title: String = "My ClotheMe Virtual Try-On"): Intent {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )
        return Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, "Styled with ClotheMe Virtual Fitting Room")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }.let { Intent.createChooser(it, title) }
    }

    fun deleteFileQuietly(path: String?) {
        if (path.isNullOrBlank()) return
        runCatching { File(path).delete() }
    }

    fun wipeAllAppImages() {
        listOf(wardrobeDir, capturesDir, resultsDir).forEach { dir ->
            dir.listFiles()?.forEach { runCatching { it.delete() } }
        }
    }

    private fun decodeOrientedBitmap(uri: Uri): Bitmap? {
        val raw = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
            ?: return null
        val orientation = context.contentResolver.openInputStream(uri)?.use { stream ->
            ExifInterface(stream).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL,
            )
        } ?: ExifInterface.ORIENTATION_NORMAL

        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            else -> return raw
        }
        return Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
    }
}
