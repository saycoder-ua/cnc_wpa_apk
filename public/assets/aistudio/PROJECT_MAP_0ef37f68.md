# Карта проекта CNC Plus WPA (Android)

Нативное Android-приложение: **Kotlin · Jetpack Compose · Material 3 · Room v8 · OkHttp · CameraX · ZXing**.

## Структура исходного кода (`app/src/main/java/com/example/`)

| Пакет / Файл | Назначение |
|---|---|
| `MainActivity.kt` | Корневой `Scaffold` (адаптивная нижняя панель / `NavigationRail`), 9 вкладок (`Floor`, `Machines`, `Inventory`, `Quality`, `TechCards`, `Sos`, `Timesheet`, `Admin`, `Settings`), deep link `cncwpa://pair` |
| `data/Entities.kt` | **17 Room-сущностей**: `MachineEntity`, `DowntimeEventEntity`, `DefectRecordEntity`, `SosAlertEntity`, `EmployeeEntity`, `ShiftTemplateEntity`, `TimesheetEntryEntity`, `RegistrationRequestEntity`, `AuditLogEntity`, `ProductionOrderEntity`, `ShiftHandoverEntity`, `InventoryItemEntity`, `InventoryMovementEntity`, `ShiftChecklistEntity`, `QualityInspectionEntity`, `MaintenanceTaskEntity`, `TechCardEntity` |
| `data/CncDao.kt`, `data/CncDatabase.kt` | DAO-интерфейсы, Room БД **v8**, миграции `MIGRATION_2_3` → `MIGRATION_7_8`, `WorkshopSeeder` (6 демо-учётных записей и начальные данные цеха) |
| `data/Models.kt` | Enum-модели вкладок (`AppTab`), статусов, 11 причин простоя (`DowntimeCatalog`), прав 6 ролей (`DefaultPermissions`), `WorkshopConfig`, `GoogleSheetsTemplate` |
| `data/AppStrings.kt` | Типизированная локализация **UK (по умолчанию) / RU** |
| `data/WorkshopPreferences.kt` | Приватное хранение конфигурации, прав и cooldown-ключей алертов в `SharedPreferences` + чтение `BuildConfig` из Secrets/`.env` |
| `domain/AnalyticsEngine.kt` | OEE, Парето простоев (11 причин), анализ брака (станки, операторы, причины, операции, инструмент), сравнение ФОТ в `₴` |
| `domain/PlanningAndMaintenanceEngine.kt` | Таймер ближайшей остановки (`computeNextStop`: конец прутка / серии), прогноз ETA по очереди заказов, оценка **SMED** и регламентов **ТО по моточасам** |
| `domain/ToolAndMaintenanceAlertEngine.kt` | Правила автоматических уведомлений (остаток стойкости инструмента `< 10%`, `DUE_SOON`/`OVERDUE` ТО), дедупликация по каналам и эскалация |
| `domain/ToolWearEngine.kt` | Прогноз износа режущего инструмента по наработке и списаниям со склада |
| `domain/QualityToleranceEngine.kt` | Расчёт допусков ОТК (`PASS` / `WARN` / `FAIL`), вердикт партии, пресеты операций и JSON-кодек замеров |
| `domain/InventoryCalculator.kt`, `domain/InventoryCsvCodec.kt` | Расчёт остатков прутка/инструмента, импорт/экспорт CSV остатков и движений склада |
| `domain/PayrollAndExport.kt` | Расчёт зарплаты в `₴`, `CsvExporter`, `BackupJsonCodec` (формат `2.4.0`, включая `techCards` и `maintenanceTasks`) |
| `domain/ShiftChecklistHelper.kt`, `domain/ShiftScheduleHelper.kt` | Предсменные чек-листы и фильтрация станков/смен в реальном времени |
| `domain/QrBitmapGenerator.kt`, `domain/QrPairingCodec.kt`, `domain/FormatUtils.kt` | Генерация QR-битмапа, кодек ссылки `cncwpa://pair`, форматирование циклов, длительностей и сумм в `₴` |
| `domain/TelegramBotFormatter.kt` | HTML-форматирование дашбордов, live-сводки станка (`formatMachineDetail`), алертов инструмента/ТО, отчётов `/kpi` и `/otk`, парсер команд и inline-клавиатуры |
| `security/PinSecurity.kt` | Salted SHA-256 хеширование PIN (16-байтная случайная соль, константное сравнение), генерация ключей `X-Key`, CSV-санитизация |
| `service/MonitoringForegroundService.kt`, `service/CncNotificationHelper.kt` | Фоновая служба мониторинга (`dataSync`), каналы уведомлений со звуком/вибрацией и монохромной иконкой `ic_stat_cnc` |
| `service/ToolAndMaintenanceAlertCoordinator.kt` | Координатор периодической проверки и отправки Push/Telegram-оповещений по инструменту (`< 10%`) и ТО |
| `sync/LocalSyncHttpServer.kt` | Встроенный HTTP-сервер синхронизации (LAN, порт `8080`, `X-Key`) |
| `sync/CncNetworkClients.kt` | HTTP-клиент синхронизации, `TelegramBotClient` (`sendMessage`, `sendPhoto`, `editMessageText`, `answerCallbackQuery`, `getUpdates`, `setMyCommands`), `GoogleSheetsClient` |
| `sync/SyncMergeEngine.kt` | Дедупликация и слияние `WorkshopSnapshot` (включая `techCards` и `maintenanceTasks`), подсчёт очереди `PendingSyncSummary` |
| `ui/WorkshopViewModel.kt` | Единый `AndroidViewModel` с `StateFlow`, блокировкой перебора PIN, локальным сервером, polling Telegram-бота и отправкой сводки по станку |
| `ui/components/BarcodeScannerDialog.kt` | Сканер QR/штрих-кодов (CameraX + ZXing + ручной ввод) |
| `ui/components/PhotoAttachmentControl.kt` | Кнопки «Камера» (`TakePicture` + `FileProvider`) и «Галерея» (`PickVisualMedia`), превью и удаление фото |
| `ui/components/CncComponents.kt` | Общие UI-компоненты, карточки, индикаторы статусов и диалоги |
| `ui/screens/*.kt` | `LoginAndRegistrationScreen`, `FloorScreen`, `MachinesScreen` (складная операторская карточка), `MachineQuickDialogs` (включая `QuickSosDialog`), `OrderQueueDialog`, `TechCardsScreen`, `InventoryScreen`, `QualityScreen`, `SosScreen`, `TimesheetScreen`, `AdminDashboardScreen`, `AdminAnalyticsSection`, `SettingsScreen` |
| `ui/theme/*.kt` | `Color.kt`, `Theme.kt`, `Type.kt` — Material 3 тема |
| `util/DefectPhotoStorage.kt` | Сжатие, EXIF-нормализация и хранение фото дефектов и чертежей в `filesDir/defect_photos/` |

## Артефакты, ресурсы и тесты

- `APK/CNC-WPA-debug.apk`, `APK/CNC-WPA-debug.apk.sha256`, `APK/INSTALL_AND_TEST.md`
- `app/src/main/AndroidManifest.xml`, `app/src/main/res/drawable/ic_stat_cnc.xml`, `app/src/main/res/xml/{file_paths,network_security_config,backup_rules,data_extraction_rules}.xml`
- `app/src/test/java/com/example/CncCoreLogicTest.kt` — модульные тесты доменной логики, ближайшей остановки, ОТК, склада, износа, алертов `< 10%` и ТО, техкарт, Telegram (`formatMachineDetail`), синхронизации
- `app/src/test/java/com/example/ExampleRobolectricTest.kt` — Robolectric-тесты ресурсов, JSON-сериализации и бэкапов
