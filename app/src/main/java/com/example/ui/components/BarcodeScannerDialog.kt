package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.CameraState
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Observer
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.AppLanguage
import com.example.data.LocalStrings
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Reusable CameraX + ZXing QR & 1D Barcode scanner dialog with runtime CAMERA permission,
 * safe Dialog TextureView mode, full unbind on dispose, camera error recovery,
 * and a manual ID/SKU entry fallback.
 */
@Composable
fun BarcodeScannerDialog(
  title: String,
  hint: String,
  onDismiss: () -> Unit,
  onCodeScanned: (String) -> Unit,
) {
  val s = LocalStrings.current
  val uk = s.lang == AppLanguage.UK
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current

  var hasPermission by remember {
    mutableStateOf(
      ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
        PackageManager.PERMISSION_GRANTED
    )
  }
  var manualCode by remember { mutableStateOf("") }
  var cameraError by remember { mutableStateOf<String?>(null) }
  var retryNonce by remember { mutableIntStateOf(0) }
  val delivered = remember { AtomicBoolean(false) }

  val permissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      hasPermission = granted
      if (granted) {
        cameraError = null
      }
    }

  LaunchedEffect(Unit) {
    if (!hasPermission) {
      permissionLauncher.launch(Manifest.permission.CAMERA)
    }
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(Icons.Outlined.QrCodeScanner, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
      }
    },
    text = {
      Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

        when {
          hasPermission && cameraError == null -> {
            val previewView =
              remember(retryNonce) {
                PreviewView(context).apply {
                  // COMPATIBLE (TextureView) avoids SurfaceView window detachment / 5000ms configure timeout inside AlertDialog
                  implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                  scaleType = PreviewView.ScaleType.FILL_CENTER
                }
              }

            DisposableEffect(lifecycleOwner, retryNonce) {
              val disposed = AtomicBoolean(false)
              val analysisExecutor = Executors.newSingleThreadExecutor()
              var activeProvider: ProcessCameraProvider? = null
              var activeCamera: Camera? = null
              var activeAnalysis: ImageAnalysis? = null

              val stateObserver =
                Observer<CameraState> { state ->
                  val err = state.error ?: return@Observer
                  if (disposed.get()) return@Observer
                  val msg =
                    when (err.code) {
                      CameraState.ERROR_CAMERA_DISABLED ->
                        if (uk) "Камера заблокована або вимкнена на пристрої. Введіть код вручну."
                        else "Камера заблокирована или отключена на устройстве. Введите код вручную."
                      CameraState.ERROR_CAMERA_IN_USE,
                      CameraState.ERROR_MAX_CAMERAS_IN_USE ->
                        if (uk) "Камера зайнята іншим процесом. Повторіть або введіть код вручну."
                        else "Камера занята другим процессом. Повторите или введите код вручную."
                      else ->
                        if (uk) "Помилка камери (код ${err.code}). Спробуйте ще раз або введіть код вручну."
                        else "Ошибка камеры (код ${err.code}). Повторите или введите код вручную."
                    }
                  runCatching { activeAnalysis?.clearAnalyzer() }
                  runCatching { activeProvider?.unbindAll() }
                  cameraError = msg
                }

              val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
              cameraProviderFuture.addListener(
                {
                  if (disposed.get()) return@addListener
                  previewView.post {
                    if (disposed.get()) return@post
                    runCatching {
                      val cameraProvider = cameraProviderFuture.get()
                      if (disposed.get()) return@runCatching
                      activeProvider = cameraProvider

                      val selector =
                        when {
                          cameraProvider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) ->
                            CameraSelector.DEFAULT_BACK_CAMERA
                          cameraProvider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) ->
                            CameraSelector.DEFAULT_FRONT_CAMERA
                          else -> null
                        }
                      if (selector == null) {
                        cameraError =
                          if (uk) "На пристрої не знайдено доступну камеру. Введіть код вручну."
                          else "На устройстве не найдена доступная камера. Введите код вручную."
                        return@runCatching
                      }

                      val preview =
                        Preview.Builder().build().also {
                          it.surfaceProvider = previewView.surfaceProvider
                        }
                      val analyzer =
                        ImageAnalysis.Builder()
                          .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                          .build()
                          .also { analysis ->
                            analysis.setAnalyzer(
                              analysisExecutor,
                              ZxingFrameAnalyzer { decoded ->
                                if (!disposed.get() && delivered.compareAndSet(false, true)) {
                                  previewView.post {
                                    runCatching { analysis.clearAnalyzer() }
                                    runCatching { cameraProvider.unbindAll() }
                                    onCodeScanned(decoded)
                                  }
                                }
                              },
                            )
                          }
                      activeAnalysis = analyzer

                      cameraProvider.unbindAll()
                      val camera =
                        cameraProvider.bindToLifecycle(
                          lifecycleOwner,
                          selector,
                          preview,
                          analyzer,
                        )
                      activeCamera = camera
                      camera.cameraInfo.cameraState.observe(lifecycleOwner, stateObserver)
                    }.onFailure {
                      if (!disposed.get()) {
                        cameraError =
                          if (uk) "Не вдалося запустити камеру. Введіть код вручну нижче."
                          else "Не удалось запустить камеру. Введите код вручную ниже."
                      }
                    }
                  }
                },
                ContextCompat.getMainExecutor(context),
              )

              onDispose {
                disposed.set(true)
                runCatching { activeCamera?.cameraInfo?.cameraState?.removeObserver(stateObserver) }
                runCatching { activeAnalysis?.clearAnalyzer() }
                runCatching { activeProvider?.unbindAll() }
                runCatching { analysisExecutor.shutdown() }
              }
            }

            Box(
              modifier =
                Modifier.fillMaxWidth()
                  .height(210.dp)
                  .clip(RoundedCornerShape(14.dp))
                  .background(Color.Black),
              contentAlignment = Alignment.Center,
            ) {
              AndroidView(
                factory = { previewView },
                modifier = Modifier.fillMaxSize(),
              )
              // Target scan frame overlay
              Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color.Transparent,
                border = BorderStroke(2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)),
                modifier = Modifier.size(width = 180.dp, height = 120.dp),
              ) {}
            }
          }

          hasPermission && cameraError != null -> {
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(
                modifier = Modifier.padding(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(Icons.Outlined.CameraAlt, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                Text(
                  text = cameraError.orEmpty(),
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton(
                  onClick = {
                    cameraError = null
                    retryNonce++
                  },
                  modifier = Modifier.testTag("scanner_retry_camera_btn"),
                ) {
                  Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.width(6.dp))
                  Text(if (uk) "Повторити камеру" else "Повторить камеру")
                }
              }
            }
          }

          else -> {
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(
                modifier = Modifier.padding(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(Icons.Outlined.CameraAlt, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                  text =
                    if (uk) "Надайте доступ до камери або введіть ID / SKU вручну нижче."
                    else "Предоставьте доступ к камере или введите ID / SKU вручную ниже.",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }) {
                  Text(if (uk) "Увімкнути камеру" else "Включить камеру")
                }
              }
            }
          }
        }

        OutlinedTextField(
          value = manualCode,
          onValueChange = { manualCode = it },
          label = { Text(if (uk) "Або введіть код / SKU / ID" else "Или введите код / SKU / ID") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("scanner_manual_input"),
        )
      }
    },
    confirmButton = {
      Button(
        enabled = manualCode.isNotBlank(),
        onClick = {
          if (delivered.compareAndSet(false, true)) {
            onCodeScanned(manualCode.trim())
          }
        },
        modifier = Modifier.testTag("scanner_confirm_manual_btn"),
      ) {
        Spacer(Modifier.width(2.dp))
        Text(if (uk) "Знайти" else "Найти")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text(if (uk) "Скасувати" else "Отмена") }
    },
  )
}

private class ZxingFrameAnalyzer(
  private val onDecoded: (String) -> Unit,
) : ImageAnalysis.Analyzer {
  private val reader =
    MultiFormatReader().apply {
      setHints(
        mapOf(
          DecodeHintType.POSSIBLE_FORMATS to
            listOf(
              BarcodeFormat.QR_CODE,
              BarcodeFormat.CODE_128,
              BarcodeFormat.CODE_39,
              BarcodeFormat.EAN_13,
              BarcodeFormat.EAN_8,
              BarcodeFormat.UPC_A,
              BarcodeFormat.DATA_MATRIX,
            ),
          DecodeHintType.TRY_HARDER to true,
        )
      )
    }

  override fun analyze(image: ImageProxy) {
    try {
      val plane = image.planes.firstOrNull() ?: return
      val buffer = plane.buffer
      val bytes = ByteArray(buffer.remaining())
      buffer.get(bytes)

      val width = image.width
      val height = image.height
      val rowStride = plane.rowStride

      val luminanceBytes =
        if (rowStride == width) {
          bytes
        } else {
          val compact = ByteArray(width * height)
          for (y in 0 until height) {
            val srcPos = y * rowStride
            val copyLen = minOf(width, bytes.size - srcPos)
            if (copyLen > 0) {
              System.arraycopy(bytes, srcPos, compact, y * width, copyLen)
            }
          }
          compact
        }

      val source = PlanarYUVLuminanceSource(luminanceBytes, width, height, 0, 0, width, height, false)
      val bitmap = BinaryBitmap(HybridBinarizer(source))
      val result = reader.decodeWithState(bitmap)
      val text = result?.text?.trim().orEmpty()
      if (text.isNotEmpty()) {
        onDecoded(text)
      }
    } catch (_: Exception) {
      // No barcode found in current frame
    } finally {
      reader.reset()
      image.close()
    }
  }
}
