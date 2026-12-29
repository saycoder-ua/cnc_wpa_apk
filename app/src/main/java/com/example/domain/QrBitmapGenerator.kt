package com.example.domain

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import java.io.File
import java.io.FileOutputStream

/**
 * Generates crisp monochrome QR code Bitmaps completely offline via ZXing core.
 */
object QrBitmapGenerator {
  fun generate(content: String, sizePx: Int = 512): Bitmap? {
    if (content.isBlank()) return null
    return runCatching {
        val hints = mapOf(EncodeHintType.MARGIN to 2, EncodeHintType.CHARACTER_SET to "UTF-8")
        val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
        val width = matrix.width
        val height = matrix.height
        val pixels = IntArray(width * height)
        for (y in 0 until height) {
          val offset = y * width
          for (x in 0 until width) {
            pixels[offset + x] = if (matrix.get(x, y)) Color.BLACK else Color.WHITE
          }
        }
        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
          setPixels(pixels, 0, width, 0, 0, width, height)
        }
      }
      .getOrNull()
  }

  /**
   * Renders a QR code PNG with an extra white quiet zone for reliable scanning from Telegram chat.
   */
  fun savePngFile(cacheDir: File, content: String, sizePx: Int = 640): File? {
    val qr = generate(content, sizePx) ?: return null
    val pad = (sizePx * 0.08f).toInt().coerceAtLeast(24)
    val framed = Bitmap.createBitmap(qr.width + pad * 2, qr.height + pad * 2, Bitmap.Config.ARGB_8888)
    Canvas(framed).apply {
      drawColor(Color.WHITE)
      drawBitmap(qr, pad.toFloat(), pad.toFloat(), null)
    }
    qr.recycle()
    return runCatching {
        if (!cacheDir.exists()) cacheDir.mkdirs()
        val file = File(cacheDir, "cnc_local_server_qr_${System.currentTimeMillis()}.png")
        FileOutputStream(file).use { out ->
          framed.compress(Bitmap.CompressFormat.PNG, 100, out)
          out.flush()
        }
        file
      }
      .getOrNull()
      .also { framed.recycle() }
  }
}
