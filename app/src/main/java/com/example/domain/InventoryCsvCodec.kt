package com.example.domain

import com.example.data.AppLanguage
import com.example.data.InventoryCategory
import com.example.data.MovementType

data class InventoryImportRow(
  val sku: String,
  val name: String,
  val category: InventoryCategory,
  val materialGrade: String,
  val diameterMm: Double,
  val unitLengthMm: Double,
  val quantity: Double,
  val minQuantity: Double,
  val unit: String,
  val location: String,
)

data class MovementImportRow(
  val type: MovementType,
  val itemSkuOrName: String,
  val amount: Double,
  val employeeName: String,
  val machineCode: String,
  val note: String,
)

data class CsvImportResult<T>(
  val rows: List<T>,
  val skippedLines: Int,
  val errors: List<String>,
)

/**
 * Parses and generates warehouse stock & movement CSV tables (supporting `;` and `,`,
 * UTF-8 BOM, quoted values, and formula-injection sanitization stripping).
 */
object InventoryCsvCodec {
  fun buildInventoryTemplateCsv(lang: AppLanguage = AppLanguage.RU): String =
    if (lang == AppLanguage.UK) {
      "Артикул;Найменування;Категорія;Марка;Ø мм;Довжина мм;Залишок;Мін. залишок;Од.;Стелаж/місце\n" +
        "BR-ST45-30;Пруток Ст.45 Ø30;Пруток;Сталь 45;30;3000;12;4;шт;Стелаж А-1\n" +
        "INS-CNMG12;Пластина CNMG 120408;Пластини;Твердий сплав;0;0;25;8;шт;Шафа Б-2"
    } else {
      "Артикул;Наименование;Категория;Марка;Ø мм;Длина мм;Остаток;Мин. остаток;Ед.;Стеллаж/место\n" +
        "BR-ST45-30;Пруток Ст.45 Ø30;Пруток;Сталь 45;30;3000;12;4;шт;Стеллаж А-1\n" +
        "INS-CNMG12;Пластина CNMG 120408;Пластины;Твёрдый сплав;0;0;25;8;шт;Шкаф Б-2"
    }

  fun buildMovementsTemplateCsv(lang: AppLanguage = AppLanguage.RU): String =
    if (lang == AppLanguage.UK) {
      "Операція;Артикул або Позиція;Кількість;Співробітник;Верстат;Коментар\n" +
        "Прихід;BR-ST45-30;10;Мельник Сергій;;Накладна №105\n" +
        "Видача;INS-CNMG12;2;Ковальов Андрій;ЧПУ-01;Зміна пластини"
    } else {
      "Операция;Артикул или Позиция;Количество;Сотрудник;Станок;Комментарий\n" +
        "Приход;BR-ST45-30;10;Мельник Сергей;;Накладная №105\n" +
        "Выдача;INS-CNMG12;2;Ковалёв Андрей;ЧПУ-01;Замена пластины"
    }

  fun parseInventoryCsv(rawCsv: String): CsvImportResult<InventoryImportRow> {
    val lines = normalizeLines(rawCsv)
    if (lines.isEmpty()) {
      return CsvImportResult(emptyList(), 0, listOf("Файл пустой"))
    }
    val delimiter = detectDelimiter(lines.first())
    val firstCells = splitCsvLine(lines.first(), delimiter)
    val hasHeader =
      firstCells.any { c ->
        val l = c.lowercase()
        l.contains("артикул") || l.contains("sku") || l.contains("наимен") || l.contains("найменув") || l.contains("name")
      }

    val colMap =
      if (hasHeader) buildStockHeaderMap(firstCells)
      else defaultStockColMap()

    val startIdx = if (hasHeader) 1 else 0
    val out = mutableListOf<InventoryImportRow>()
    val errors = mutableListOf<String>()
    var skipped = 0

    for (i in startIdx until lines.size) {
      val cells = splitCsvLine(lines[i], delimiter)
      if (cells.all { it.isBlank() }) continue
      val sku = cells.getOrNull(colMap.sku)?.trim().orEmpty().uppercase()
      val name = cells.getOrNull(colMap.name)?.trim().orEmpty()
      if (sku.isBlank() && name.isBlank()) {
        skipped++
        errors += "Строка ${i + 1}: нет артикула и наименования"
        continue
      }
      val qtyRaw = cells.getOrNull(colMap.qty)?.replace(',', '.')?.trim()
      val qty = qtyRaw?.toDoubleOrNull()
      if (qty == null || qty < 0.0) {
        skipped++
        errors += "Строка ${i + 1}: некорректное количество '${qtyRaw.orEmpty()}'"
        continue
      }
      val minQty =
        cells.getOrNull(colMap.minQty)?.replace(',', '.')?.trim()?.toDoubleOrNull()?.coerceAtLeast(0.0)
          ?: 2.0
      val catRaw = cells.getOrNull(colMap.category).orEmpty()
      val category = parseCategory(catRaw)
      val grade = cells.getOrNull(colMap.grade)?.trim().orEmpty()
      val diameter =
        cells.getOrNull(colMap.diameter)?.replace(',', '.')?.trim()?.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
      val lengthMm =
        cells.getOrNull(colMap.lengthMm)?.replace(',', '.')?.trim()?.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
      val unit = cells.getOrNull(colMap.unit)?.trim().orEmpty().ifBlank { "шт" }.take(8)
      val location = cells.getOrNull(colMap.location)?.trim().orEmpty()

      out +=
        InventoryImportRow(
          sku = sku,
          name = name.ifBlank { sku },
          category = category,
          materialGrade = grade,
          diameterMm = diameter,
          unitLengthMm = lengthMm,
          quantity = qty,
          minQuantity = minQty,
          unit = unit,
          location = location,
        )
    }
    return CsvImportResult(out, skipped, errors)
  }

  fun parseMovementsCsv(rawCsv: String): CsvImportResult<MovementImportRow> {
    val lines = normalizeLines(rawCsv)
    if (lines.isEmpty()) {
      return CsvImportResult(emptyList(), 0, listOf("Файл пустой"))
    }
    val delimiter = detectDelimiter(lines.first())
    val firstCells = splitCsvLine(lines.first(), delimiter)
    val hasHeader =
      firstCells.any { c ->
        val l = c.lowercase()
        l.contains("операц") || l.contains("type") || l.contains("позиц") || l.contains("артикул") || l.contains("колич") || l.contains("кільк")
      }

    val colMap =
      if (hasHeader) buildMovementHeaderMap(firstCells)
      else defaultMovementColMap()

    val startIdx = if (hasHeader) 1 else 0
    val out = mutableListOf<MovementImportRow>()
    val errors = mutableListOf<String>()
    var skipped = 0

    for (i in startIdx until lines.size) {
      val cells = splitCsvLine(lines[i], delimiter)
      if (cells.all { it.isBlank() }) continue
      val opRaw = cells.getOrNull(colMap.type)?.trim().orEmpty()
      val itemRef = cells.getOrNull(colMap.itemRef)?.trim().orEmpty()
      val qtyRaw = cells.getOrNull(colMap.amount)?.replace(',', '.')?.trim()
      val parsedNum = qtyRaw?.toDoubleOrNull()

      if (itemRef.isBlank() || parsedNum == null || parsedNum == 0.0) {
        skipped++
        errors += "Строка ${i + 1}: не указана позиция или количество"
        continue
      }

      val resolvedType =
        when {
          opRaw.isBlank() -> if (parsedNum < 0.0) MovementType.ISSUE else MovementType.RECEIPT
          else -> parseMovementType(opRaw)
        }
      val absAmount = kotlin.math.abs(parsedNum)
      val employee = cells.getOrNull(colMap.employee)?.trim().orEmpty()
      val machine = cells.getOrNull(colMap.machine)?.trim().orEmpty()
      val note = cells.getOrNull(colMap.note)?.trim().orEmpty()

      out +=
        MovementImportRow(
          type = resolvedType,
          itemSkuOrName = itemRef,
          amount = absAmount,
          employeeName = employee,
          machineCode = machine,
          note = note,
        )
    }
    return CsvImportResult(out, skipped, errors)
  }

  private fun normalizeLines(raw: String): List<String> {
    val cleaned = raw.removePrefix("\uFEFF")
    return cleaned.split('\n', '\r').map { it.trimEnd() }.filter { it.isNotBlank() }
  }

  private fun detectDelimiter(sampleLine: String): Char {
    val semi = sampleLine.count { it == ';' }
    val comma = sampleLine.count { it == ',' }
    val tab = sampleLine.count { it == '\t' }
    return when {
      semi >= comma && semi >= tab -> ';'
      tab > comma -> '\t'
      else -> ','
    }
  }

  private fun splitCsvLine(line: String, delimiter: Char): List<String> {
    val result = mutableListOf<String>()
    val current = StringBuilder()
    var inQuotes = false
    var i = 0
    while (i < line.length) {
      val ch = line[i]
      when {
        ch == '"' -> {
          if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
            current.append('"')
            i++
          } else {
            inQuotes = !inQuotes
          }
        }
        ch == delimiter && !inQuotes -> {
          result += cleanCell(current.toString())
          current.clear()
        }
        else -> current.append(ch)
      }
      i++
    }
    result += cleanCell(current.toString())
    return result
  }

  private fun cleanCell(raw: String): String {
    val t = raw.trim()
    return if (t.length >= 2 && t.startsWith("'") && t[1] in listOf('=', '+', '-', '@')) {
      t.substring(1)
    } else {
      t
    }
  }

  private fun parseCategory(raw: String): InventoryCategory {
    val l = raw.trim().lowercase()
    return when {
      l.contains("прут") || l.contains("bar") -> InventoryCategory.BAR_STOCK
      l.contains("пласт") || l.contains("insert") -> InventoryCategory.INSERT
      l.contains("фрез") || l.contains("mill") -> InventoryCategory.END_MILL
      l.contains("сверл") || l.contains("сверд") || l.contains("drill") -> InventoryCategory.DRILL
      l.contains("сож") || l.contains("зор") || l.contains("гсм") || l.contains("пмм") || l.contains("coolant") -> InventoryCategory.COOLANT
      else -> runCatching { InventoryCategory.valueOf(raw.trim().uppercase()) }.getOrDefault(InventoryCategory.OTHER)
    }
  }

  private fun parseMovementType(raw: String): MovementType {
    val l = raw.trim().lowercase()
    return when {
      l.contains("прих") || l.contains("прихід") || l.contains("receipt") || l.contains("+") -> MovementType.RECEIPT
      l.contains("авто") || l.contains("auto") -> MovementType.AUTO_DEDUCT
      l.contains("кор") || l.contains("adjust") -> MovementType.ADJUST
      l.contains("выд") || l.contains("вид") || l.contains("расх") || l.contains("розх") || l.contains("issue") || l.contains("-") -> MovementType.ISSUE
      else -> runCatching { MovementType.valueOf(raw.trim().uppercase()) }.getOrDefault(MovementType.RECEIPT)
    }
  }

  private data class StockColMap(
    val sku: Int,
    val name: Int,
    val category: Int,
    val grade: Int,
    val diameter: Int,
    val lengthMm: Int,
    val qty: Int,
    val minQty: Int,
    val unit: Int,
    val location: Int,
  )

  private fun defaultStockColMap() = StockColMap(0, 1, 2, 3, 4, 5, 6, 7, 8, 9)

  private fun buildStockHeaderMap(headers: List<String>): StockColMap {
    val norm = headers.map { it.trim().lowercase() }
    fun find(vararg keys: String, fallback: Int): Int {
      val idx = norm.indexOfFirst { h -> keys.any { k -> h.contains(k) } }
      return if (idx >= 0) idx else fallback
    }
    return StockColMap(
      sku = find("артикул", "sku", "код", fallback = 0),
      name = find("наимен", "найменув", "назв", "name", "позиц", fallback = 1),
      category = find("катег", "category", fallback = 2),
      grade = find("марк", "сплав", "grade", "матер", fallback = 3),
      diameter = find("диамет", "діамет", "ø", "diam", fallback = 4),
      lengthMm = find("длин", "довж", "length", fallback = 5),
      qty = find("остаток", "залишок", "колич", "кільк", "qty", fallback = 6),
      minQty = find("мин", "мін", "min", fallback = 7),
      unit = find("ед", "од", "unit", fallback = 8),
      location = find("стел", "мест", "місц", "location", "ячей", fallback = 9),
    )
  }

  private data class MovementColMap(
    val type: Int,
    val itemRef: Int,
    val amount: Int,
    val employee: Int,
    val machine: Int,
    val note: Int,
  )

  private fun defaultMovementColMap() = MovementColMap(0, 1, 2, 3, 4, 5)

  private fun buildMovementHeaderMap(headers: List<String>): MovementColMap {
    val norm = headers.map { it.trim().lowercase() }
    // Check if exported from CsvExporter.buildInventoryMovementsCsv (starts with Дата;Операция;Позиция;Изменение;...)
    val isExportFormat = norm.firstOrNull()?.contains("дат") == true || norm.any { it.contains("остаток после") || it.contains("залишок після") }
    fun find(vararg keys: String, fallback: Int): Int {
      val idx = norm.indexOfFirst { h -> keys.any { k -> h.contains(k) } }
      return if (idx >= 0) idx else fallback
    }
    return if (isExportFormat) {
      MovementColMap(
        type = find("операц", "тип", "type", fallback = 1),
        itemRef = find("позиц", "артикул", "наимен", "item", fallback = 2),
        amount = find("изменен", "зміна", "колич", "кільк", "delta", "qty", fallback = 3),
        employee = find("сотруд", "співроб", "employee", fallback = 5),
        machine = find("стан", "верстат", "machine", fallback = 6),
        note = find("коммент", "комент", "note", fallback = 7),
      )
    } else {
      MovementColMap(
        type = find("операц", "тип", "type", fallback = 0),
        itemRef = find("артикул", "позиц", "наимен", "найменув", "item", "sku", fallback = 1),
        amount = find("колич", "кільк", "изменен", "зміна", "qty", "amount", fallback = 2),
        employee = find("сотруд", "співроб", "кому", "employee", fallback = 3),
        machine = find("стан", "верстат", "machine", fallback = 4),
        note = find("коммент", "комент", "прим", "note", fallback = 5),
      )
    }
  }
}
