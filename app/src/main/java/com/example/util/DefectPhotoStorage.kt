package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * Stores compressed defect and OTK inspection photos inside app-private storage (`filesDir/defect_photos`).
 * Supports zero-permission Android Photo Picker (`PickVisualMedia`) and camera capture via `FileProvider`.
 */
object DefectPhotoStorage {
  private const val DIR_NAME = "defect_photos"
  private const val MAX_DIM_PX = 1280
  private const val JPEG_QUALITY = 80

  fun createCameraCaptureTarget(context: Context): Pair<File, Uri> {
    val dir = File(context.filesDir, DIR_NAME).apply { mkdirs() }
    val outFile = File(dir, "cam_${UUID.randomUUID().toString().take(8)}.jpg")
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
    return outFile to uri
  }

  fun finalizeCapturedPhoto(file: File): String? {
    if (!file.exists() || file.length() <= 0L) {
      runCatching { file.delete() }
      return null
    }
    return runCatching {
        val orientation = readExifOrientation(file.absolutePath)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        val sample = computeInSampleSize(bounds.outWidth, bounds.outHeight, MAX_DIM_PX)
        val decoded =
          BitmapFactory.decodeFile(
            file.absolutePath,
            BitmapFactory.Options().apply { inSampleSize = sample },
          ) ?: run {
            file.delete()
            return null
          }
        val normalized = rotateIfNeeded(decoded, orientation)
        FileOutputStream(file).use { fos ->
          normalized.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, fos)
        }
        if (normalized !== decoded) normalized.recycle()
        decoded.recycle()
        file.absolutePath
      }
      .getOrNull()
  }

  fun savePickedPhoto(context: Context, uri: Uri): String? {
    return runCatching {
        val orientation =
          context.contentResolver.openInputStream(uri)?.use { stream ->
            runCatching {
                ExifInterface(stream).getAttributeInt(
                  ExifInterface.TAG_ORIENTATION,
                  ExifInterface.ORIENTATION_NORMAL,
                )
              }
              .getOrDefault(ExifInterface.ORIENTATION_NORMAL)
          } ?: ExifInterface.ORIENTATION_NORMAL
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        val sample = computeInSampleSize(bounds.outWidth, bounds.outHeight, MAX_DIM_PX)
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
        val decoded =
          context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, decodeOpts) }
            ?: return null
        val normalized = rotateIfNeeded(decoded, orientation)
        val dir = File(context.filesDir, DIR_NAME).apply { mkdirs() }
        val outFile = File(dir, "def_${UUID.randomUUID().toString().take(8)}.jpg")
        FileOutputStream(outFile).use { fos ->
          normalized.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, fos)
        }
        if (normalized !== decoded) normalized.recycle()
        decoded.recycle()
        outFile.absolutePath
      }
      .getOrNull()
  }

  fun deletePhotoIfExists(path: String) {
    if (path.isBlank()) return
    runCatching {
      val file = File(path)
      if (file.exists()) file.delete()
    }
  }

  fun loadPreviewBitmap(path: String, maxDimPx: Int = 480): Bitmap? {
    if (path.isBlank()) return null
    val file = File(path)
    if (!file.exists()) return null
    return runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        val sample = computeInSampleSize(bounds.outWidth, bounds.outHeight, maxDimPx)
        BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })
      }
      .getOrNull()
  }

  private fun readExifOrientation(path: String): Int =
    runCatching {
        ExifInterface(path).getAttributeInt(
          ExifInterface.TAG_ORIENTATION,
          ExifInterface.ORIENTATION_NORMAL,
        )
      }
      .getOrDefault(ExifInterface.ORIENTATION_NORMAL)

  private fun rotateIfNeeded(bitmap: Bitmap, orientation: Int): Bitmap {
    val degrees =
      when (orientation) {
        ExifInterface.ORIENTATION_ROTATE_90 -> 90f
        ExifInterface.ORIENTATION_ROTATE_180 -> 180f
        ExifInterface.ORIENTATION_ROTATE_270 -> 270f
        else -> 0f
      }
    if (degrees == 0f) return bitmap
    val matrix = Matrix().apply { postRotate(degrees) }
    return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
  }

  private fun computeInSampleSize(width: Int, height: Int, maxDim: Int): Int {
    var sample = 1
    val largest = maxOf(width, height)
    while (largest / sample > maxDim) {
      sample *= 2
    }
    return sample.coerceAtLeast(1)
  }
}
