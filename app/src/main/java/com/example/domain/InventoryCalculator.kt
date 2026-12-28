package com.example.domain

import com.example.data.InventoryItemEntity

/**
 * Pure calculation helpers for bar stock auto-deduction and low-stock threshold checks.
 */
object InventoryCalculator {
  fun computeBarDeductionQty(item: InventoryItemEntity, loadedBarLengthMm: Double): Double {
    return if (item.unit.equals("м", ignoreCase = true) || item.unit.equals("m", ignoreCase = true)) {
      (loadedBarLengthMm / 1000.0).coerceAtLeast(0.1)
    } else {
      1.0
    }
  }

  fun shouldTriggerLowStockAlert(previousQty: Double, newQty: Double, minQuantity: Double): Boolean {
    if (minQuantity < 0.0) return false
    return newQty <= minQuantity && (previousQty > minQuantity || newQty < previousQty)
  }

  fun formatQty(value: Double): String {
    return if (value % 1.0 == 0.0) value.toInt().toString() else "%.1f".format(value)
  }
}
