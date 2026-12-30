package com.example.data

/**
 * Primary navigation tabs inside the adaptive shell.
 */
enum class AppTab(val route: String, val labelRu: String) {
  FLOOR("floor", "Цех"),
  MACHINES("machines", "Станки"),
  INVENTORY("inventory", "Склад"),
  QUALITY("quality", "ОТК"),
  TECH_CARDS("tech_cards", "Техкарты"),
  SOS("sos", "SOS"),
  TIMESHEET("timesheet", "Табель"),
  ADMIN_DASHBOARD("admin", "Админ"),
  SETTINGS("settings", "Ещё"),
}

enum class InventoryCategory(val labelRu: String, val labelUk: String) {
  BAR_STOCK("Пруток", "Пруток"),
  INSERT("Пластины", "Пластини"),
  END_MILL("Фрезы", "Фрези"),
  DRILL("Свёрла", "Свердла"),
  COOLANT("СОЖ / ГСМ", "ЗОР / ПММ"),
  OTHER("Прочее", "Інше"),
}

enum class MovementType(val labelRu: String, val labelUk: String) {
  RECEIPT("Приход", "Прихід"),
  ISSUE("Выдача", "Видача"),
  AUTO_DEDUCT("Автосписание", "Автосписання"),
  ADJUST("Корректировка", "Коригування"),
}

enum class MachineStatus(val labelRu: String, val shortRu: String) {
  RUNNING("Работа", "РАБ"),
  PAUSED("Простой", "СТОП"),
  IDLE("Ожидание", "ОЖИД"),
  SETUP("Наладка", "НАЛ"),
  ALARM("Авария", "АВАР"),
}

enum class UserRole(val labelRu: String) {
  ADMIN("Администратор"),
  OPERATOR("Оператор"),
  SETTER("Наладчик"),
  QC_INSPECTOR("ОТК"),
  STOREKEEPER("Кладовщик"),
  ACCOUNTANT("Бухгалтер"),
  VIEWER("Наблюдатель"),
}

enum class SosCategory(val labelRu: String, val actionHintRu: String) {
  SETTER("Наладчик", "Сбой программы, размер, привязка"),
  TOOL("Инструмент", "Износ пластины, поломка фрезы/сверла"),
  MATERIAL("Материал", "Нужен пруток, заготовки или СОЖ"),
  QC("Контроль / ОТК", "Проверка первой детали или партии"),
}

enum class SosStatus(val labelRu: String) {
  OPEN("Ожидает"),
  ACCEPTED("Принят"),
  RESOLVED("Решено"),
}

enum class RequestStatus(val labelRu: String) {
  PENDING("Новая"),
  APPROVED("Подключена"),
  REJECTED("Отклонена"),
}

enum class SyncStateKind {
  LOCAL,
  SYNCING,
  SYNCED,
  OFFLINE_ERROR,
}

data class DowntimeReason(
  val code: Int,
  val labelRu: String,
  val isCritical: Boolean = false,
)

/**
 * Exact 11 CNC workshop downtime reasons per specification.
 */
object DowntimeCatalog {
  val all: List<DowntimeReason> =
    listOf(
      DowntimeReason(1, "Переналадка"),
      DowntimeReason(2, "Замена инструмента"),
      DowntimeReason(3, "Ожидание материала / прутка"),
      DowntimeReason(4, "Контроль качества / ОТК"),
      DowntimeReason(5, "Поломка / ремонт", isCritical = true),
      DowntimeReason(6, "Плановое ТО"),
      DowntimeReason(7, "Отсутствие оператора"),
      DowntimeReason(8, "Нет программы / ошибки УП", isCritical = true),
      DowntimeReason(9, "Ожидание наладчика"),
      DowntimeReason(10, "Ожидание заготовок / оснастки"),
      DowntimeReason(11, "Прочее"),
    )

  fun labelFor(code: Int?): String = all.firstOrNull { it.code == code }?.labelRu ?: "Без причины"
}

/**
 * Role-based tab & action permissions editable by Admin ("Доступ").
 */
data class RolePermission(
  val role: UserRole,
  val canViewFloor: Boolean = true,
  val canViewMachines: Boolean = true,
  val canControlMachines: Boolean = false,
  val canControlAllMachines: Boolean = false,
  val canViewInventory: Boolean = true,
  val canManageInventory: Boolean = false,
  val canViewQuality: Boolean = true,
  val canInspectQuality: Boolean = false,
  val canReportScrap: Boolean = false,
  val canUseSos: Boolean = true,
  val canAcceptSos: Boolean = false,
  val canViewTimesheet: Boolean = true,
  val canViewAllTimesheets: Boolean = false,
  val canEditTimesheet: Boolean = false,
  val canViewAnalytics: Boolean = false,
  val canExportReports: Boolean = false,
  val canManageSettings: Boolean = false,
)

object DefaultPermissions {
  fun forRole(role: UserRole): RolePermission =
    when (role) {
      UserRole.ADMIN ->
        RolePermission(
          role = role,
          canViewFloor = true,
          canViewMachines = true,
          canControlMachines = true,
          canControlAllMachines = true,
          canViewInventory = true,
          canManageInventory = true,
          canViewQuality = true,
          canInspectQuality = true,
          canReportScrap = true,
          canUseSos = true,
          canAcceptSos = true,
          canViewTimesheet = true,
          canViewAllTimesheets = true,
          canEditTimesheet = true,
          canViewAnalytics = true,
          canExportReports = true,
          canManageSettings = true,
        )
      UserRole.OPERATOR ->
        RolePermission(
          role = role,
          canViewFloor = true,
          canViewMachines = true,
          canControlMachines = true,
          canControlAllMachines = false,
          canViewInventory = true,
          canManageInventory = false,
          canViewQuality = true,
          canInspectQuality = false,
          canReportScrap = true,
          canUseSos = true,
          canAcceptSos = false,
          canViewTimesheet = true,
          canViewAllTimesheets = false,
          canEditTimesheet = false,
          canViewAnalytics = false,
          canExportReports = false,
          canManageSettings = false,
        )
      UserRole.SETTER ->
        RolePermission(
          role = role,
          canViewFloor = true,
          canViewMachines = true,
          canControlMachines = true,
          canControlAllMachines = true,
          canViewInventory = true,
          canManageInventory = false,
          canViewQuality = true,
          canInspectQuality = false,
          canReportScrap = true,
          canUseSos = true,
          canAcceptSos = true,
          canViewTimesheet = true,
          canViewAllTimesheets = false,
          canEditTimesheet = false,
          canViewAnalytics = true,
          canExportReports = false,
          canManageSettings = false,
        )
      UserRole.QC_INSPECTOR ->
        RolePermission(
          role = role,
          canViewFloor = true,
          canViewMachines = true,
          canControlMachines = false,
          canControlAllMachines = false,
          canViewInventory = true,
          canManageInventory = false,
          canViewQuality = true,
          canInspectQuality = true,
          canReportScrap = true,
          canUseSos = true,
          canAcceptSos = true,
          canViewTimesheet = true,
          canViewAllTimesheets = false,
          canEditTimesheet = false,
          canViewAnalytics = true,
          canExportReports = true,
          canManageSettings = false,
        )
      UserRole.STOREKEEPER ->
        RolePermission(
          role = role,
          canViewFloor = true,
          canViewMachines = true,
          canControlMachines = false,
          canControlAllMachines = false,
          canViewInventory = true,
          canManageInventory = true,
          canViewQuality = false,
          canInspectQuality = false,
          canReportScrap = false,
          canUseSos = true,
          canAcceptSos = true,
          canViewTimesheet = true,
          canViewAllTimesheets = false,
          canEditTimesheet = false,
          canViewAnalytics = false,
          canExportReports = true,
          canManageSettings = false,
        )
      UserRole.ACCOUNTANT ->
        RolePermission(
          role = role,
          canViewFloor = true,
          canViewMachines = true,
          canControlMachines = false,
          canControlAllMachines = false,
          canViewInventory = true,
          canManageInventory = false,
          canViewQuality = true,
          canInspectQuality = false,
          canReportScrap = false,
          canUseSos = false,
          canAcceptSos = false,
          canViewTimesheet = true,
          canViewAllTimesheets = true,
          canEditTimesheet = true,
          canViewAnalytics = true,
          canExportReports = true,
          canManageSettings = false,
        )
      UserRole.VIEWER ->
        RolePermission(
          role = role,
          canViewFloor = true,
          canViewMachines = true,
          canControlMachines = false,
          canControlAllMachines = false,
          canViewInventory = true,
          canManageInventory = false,
          canViewQuality = true,
          canInspectQuality = false,
          canReportScrap = false,
          canUseSos = false,
          canAcceptSos = false,
          canViewTimesheet = true,
          canViewAllTimesheets = false,
          canEditTimesheet = false,
          canViewAnalytics = false,
          canExportReports = false,
          canManageSettings = false,
        )
    }

  fun defaultMap(): Map<UserRole, RolePermission> = UserRole.entries.associateWith { forRole(it) }
}

/**
 * Workshop configuration stored privately in SharedPreferences.
 */
data class WorkshopConfig(
  val workshopName: String = "Цех ЧПУ №1",
  val language: AppLanguage = AppLanguage.UK,
  val deviceId: String = "",
  val serverUrl: String = "",
  val serverKey: String = "",
  val autoSyncIntervalSec: Int = 0, // 0 = off, 30, 60, 300
  val backgroundMonitorEnabled: Boolean = false,
  val telegramBotToken: String = "",
  val telegramChatId: String = "-1001204264982",
  val telegramAdminId: String = "294782364",
  val tgNotifySos: Boolean = true,
  val tgNotifyPause: Boolean = true,
  val tgNotifyLowBar: Boolean = true,
  val tgNotifyShiftReport: Boolean = true,
  val tgNotifyToolMaint: Boolean = true,
  val pushNotifyToolMaint: Boolean = true,
  val googleSheetsWebhookUrl: String = "",
  val darkTheme: Boolean = true,
  val lastSyncAt: Long = 0L,
  val nightShiftBonusPct: Int = 20,
  val overtimeMultiplier: Double = 1.5,
  val localServerEnabled: Boolean = true,
  val localServerPort: Int = 8080,
  val localServerKey: String = "",
  val tgBotPollingEnabled: Boolean = true,
  val tgDailyDigestEnabled: Boolean = true,
  val tgDailyDigestHour: Int = 20,
  val lastDailyDigestDateIso: String = "",
)

/**
 * Ready-to-deploy Google Apps Script webhook template (`google/Code.gs`) referenced by spec.
 */
object GoogleSheetsTemplate {
  val codeGs =
    """
    /**
     * CNC Plus WPA — google/Code.gs
     * Deploy as Web App: Execute as Me, Access: Anyone with link (use secret token!).
     */
    const SECRET_TOKEN = PropertiesService.getScriptProperties().getProperty('CNC_TOKEN') || '';

    function doPost(e) {
      const data = JSON.parse(e.postData.contents || '{}');
      if (!SECRET_TOKEN || data.token !== SECRET_TOKEN) {
        return ContentService.createTextOutput(JSON.stringify({ ok: false, error: 'Unauthorized' }))
          .setMimeType(ContentService.MimeType.JSON);
      }
      const ss = SpreadsheetApp.getActiveSpreadsheet();
      writeSheet(ss, 'Станки', data.machines || []);
      writeSheet(ss, 'Табель', data.timesheet || []);
      writeSheet(ss, 'Брак', data.defects || []);
      writeSheet(ss, 'SOS', data.sos || []);
      return ContentService.createTextOutput(JSON.stringify({ ok: true, updatedAt: new Date().toISOString() }))
        .setMimeType(ContentService.MimeType.JSON);
    }

    function writeSheet(ss, name, rows) {
      let sh = ss.getSheetByName(name) || ss.insertSheet(name);
      sh.clearContents();
      if (!rows.length) return;
      const headers = Object.keys(rows[0]);
      const values = [headers].concat(rows.map(r => headers.map(h => r[h] ?? '')));
      sh.getRange(1, 1, values.length, headers.length).setValues(values);
    }
    """.trimIndent()
}
