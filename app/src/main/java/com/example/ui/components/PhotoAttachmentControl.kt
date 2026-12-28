package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.AppLanguage
import com.example.data.LocalStrings
import com.example.util.DefectPhotoStorage
import java.io.File

/**
 * Reusable attachment control providing both direct camera capture (`TakePicture` via FileProvider)
 * and zero-permission Android Photo Picker (`PickVisualMedia`), plus thumbnail preview & removal.
 */
@Composable
fun PhotoAttachmentControl(
  photoPath: String,
  onPhotoPathChange: (String) -> Unit,
  testTagPrefix: String = "photo",
) {
  val s = LocalStrings.current
  val uk = s.lang == AppLanguage.UK
  val context = LocalContext.current
  var pendingCameraFilePath by rememberSaveable { mutableStateOf("") }
  var cameraDeniedHint by remember { mutableStateOf(false) }

  val galleryLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
      if (uri != null) {
        val saved = DefectPhotoStorage.savePickedPhoto(context, uri)
        if (!saved.isNullOrBlank()) {
          if (photoPath.isNotBlank() && photoPath != saved) {
            DefectPhotoStorage.deletePhotoIfExists(photoPath)
          }
          onPhotoPathChange(saved)
        }
      }
    }

  val cameraLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
      val rawPath = pendingCameraFilePath
      pendingCameraFilePath = ""
      if (rawPath.isNotBlank()) {
        val file = File(rawPath)
        if (success) {
          val finalized = DefectPhotoStorage.finalizeCapturedPhoto(file)
          if (!finalized.isNullOrBlank()) {
            if (photoPath.isNotBlank() && photoPath != finalized) {
              DefectPhotoStorage.deletePhotoIfExists(photoPath)
            }
            onPhotoPathChange(finalized)
          }
        } else {
          runCatching { file.delete() }
        }
      }
    }

  fun launchCameraCapture() {
    runCatching {
      val (file, uri) = DefectPhotoStorage.createCameraCaptureTarget(context)
      pendingCameraFilePath = file.absolutePath
      cameraLauncher.launch(uri)
    }
  }

  val cameraPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      if (granted) {
        cameraDeniedHint = false
        launchCameraCapture()
      } else {
        cameraDeniedHint = true
      }
    }

  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      OutlinedButton(
        onClick = {
          val granted =
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
              PackageManager.PERMISSION_GRANTED
          if (granted) {
            cameraDeniedHint = false
            launchCameraCapture()
          } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
          }
        },
        modifier = Modifier.weight(1f).height(48.dp).testTag("${testTagPrefix}_camera_btn"),
        contentPadding = PaddingValues(horizontal = 8.dp),
      ) {
        Icon(Icons.Outlined.PhotoCamera, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(if (uk) "Камера" else "Камера", maxLines = 1)
      }
      OutlinedButton(
        onClick = {
          galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        },
        modifier = Modifier.weight(1f).height(48.dp).testTag("${testTagPrefix}_gallery_btn"),
        contentPadding = PaddingValues(horizontal = 8.dp),
      ) {
        Icon(Icons.Outlined.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(if (uk) "Галерея" else "Галерея", maxLines = 1)
      }
    }

    if (cameraDeniedHint) {
      Text(
        text =
          if (uk) "Дозвіл на камеру не надано — ви можете обрати фото з галереї."
          else "Разрешение на камеру не предоставлено — можно выбрать фото из галереи.",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.error,
      )
    }

    val previewBmp = remember(photoPath) { DefectPhotoStorage.loadPreviewBitmap(photoPath, 360) }
    if (previewBmp != null) {
      Box(modifier = Modifier.fillMaxWidth()) {
        Image(
          bitmap = previewBmp.asImageBitmap(),
          contentDescription = if (uk) "Прикріплене фото" else "Прикреплённое фото",
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxWidth().height(120.dp).clip(RoundedCornerShape(10.dp)),
        )
        Surface(
          shape = CircleShape,
          color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
          modifier = Modifier.align(Alignment.TopEnd).padding(4.dp),
        ) {
          IconButton(
            onClick = {
              DefectPhotoStorage.deletePhotoIfExists(photoPath)
              onPhotoPathChange("")
            },
            modifier = Modifier.testTag("${testTagPrefix}_remove_btn"),
          ) {
            Icon(
              Icons.Outlined.Close,
              contentDescription = if (uk) "Видалити фото" else "Удалить фото",
              tint = MaterialTheme.colorScheme.error,
            )
          }
        }
      }
    }
  }
}
