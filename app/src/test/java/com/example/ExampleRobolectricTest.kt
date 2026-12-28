package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertTrue("Expected non-blank app_name", appName.isNotBlank())
  }

  @Test
  fun `quality measurements and backup json round trip`() {
    val measurements =
      listOf(
        com.example.domain.MeasurementItem("Діаметр Ø", 24.0, -0.02, 0.0, 23.99),
        com.example.domain.MeasurementItem("Довжина L", 68.0, -0.1, 0.1, 68.12),
      )
    val encoded = com.example.domain.QualityToleranceEngine.encodeMeasurements(measurements)
    val decoded = com.example.domain.QualityToleranceEngine.decodeMeasurements(encoded)
    org.junit.Assert.assertEquals(2, decoded.size)
    org.junit.Assert.assertEquals("Діаметр Ø", decoded[0].paramName)
    org.junit.Assert.assertEquals(com.example.domain.MeasurementVerdict.PASS, decoded[0].verdict)
    org.junit.Assert.assertEquals(com.example.domain.MeasurementVerdict.FAIL, decoded[1].verdict)

    val defect =
      com.example.data.DefectRecordEntity(
        id = "d-otk-1",
        machineId = "m1",
        machineCode = "ЧПУ-01",
        partCode = "Вал-24",
        qty = 3,
        reason = "Размер вне допуска",
        operationName = "Токарна чистова",
        toolRef = "CNMG 120408",
        photoPath = "/tmp/defect_01.jpg",
      )
    val inspection =
      com.example.data.QualityInspectionEntity(
        id = "otk-10",
        machineId = "m1",
        machineCode = "ЧПУ-01",
        workshop = "Цех №1",
        partCode = "Вал-24",
        batchCode = "B-2026-10",
        operationName = "Токарна чистова",
        toolRef = "CNMG 120408",
        inspectorName = "Бондаренко",
        verdict = "FAIL",
        measurementsJson = encoded,
        note = "Перевищення довжини",
        photoPath = "/tmp/otk_10.jpg",
      )
    val json =
      com.example.domain.BackupJsonCodec.snapshotToJson(
        com.example.sync.WorkshopSnapshot(
          defects = listOf(defect),
          qualityInspections = listOf(inspection),
        )
      )
    val restored = com.example.domain.BackupJsonCodec.jsonToSnapshot(json)
    org.junit.Assert.assertEquals(1, restored.defects.size)
    org.junit.Assert.assertEquals("Токарна чистова", restored.defects[0].operationName)
    org.junit.Assert.assertEquals("CNMG 120408", restored.defects[0].toolRef)
    org.junit.Assert.assertEquals("/tmp/defect_01.jpg", restored.defects[0].photoPath)

    org.junit.Assert.assertEquals(1, restored.qualityInspections.size)
    org.junit.Assert.assertEquals("B-2026-10", restored.qualityInspections[0].batchCode)
    org.junit.Assert.assertEquals("FAIL", restored.qualityInspections[0].verdict)
    org.junit.Assert.assertEquals("/tmp/otk_10.jpg", restored.qualityInspections[0].photoPath)
  }

  @Test
  fun `fileProvider creates camera capture uri inside defect_photos`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val (file, uri) = com.example.util.DefectPhotoStorage.createCameraCaptureTarget(context)
    assertTrue(file.absolutePath.contains("defect_photos"))
    assertTrue(uri.toString().startsWith("content://${context.packageName}.fileprovider"))
    com.example.util.DefectPhotoStorage.deletePhotoIfExists(file.absolutePath)
  }
}


