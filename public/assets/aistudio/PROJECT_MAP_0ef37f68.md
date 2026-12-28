# Карта проекта CNC Plus WPA (Android)

Нативное Android-приложение: **Kotlin · Jetpack Compose · Material 3 · Room v6 · OkHttp · CameraX · ZXing**.

## Структура исходного кода (`app/src/main/java/com/example/`)

| Пакет / Файл | Назначение |
|---|---|
| `MainActivity.kt` | Корневой `Scaffold` (адаптивный `ScrollableBottomNavBar` / `NavigationRail`), переключение вкладок (`Floor`, `Machines`, `Inventory`, `Quality`, `Sos`, `Timesheet`, `Admin`, `Settings`), deep link `cncwpa://pair` |
| `data/Entities.kt` | 15 Room-сущностей: станки, простои, брак (`operationName`, `toolRef`, `photoPath`), замеры ОТК (`QualityInspectionEntity`), SOS, сотрудники, смены, табель, заявки, аудит, заказы, сдачи смен, склад и движения, чек-листы |
| `data/CncDao.kt`, `data/CncDatabase.kt` | DAO-интерфейсы, Room БД v6, миграции `1→6`, `WorkshopSeeder` (начальные данные цеха, склада и примеров ОТК) |
| `data/Models.kt` | Enum-модели вкладок (`AppTab`), статусов, 11 причин простоя (`DowntimeCatalog`), прав ролей (`DefaultPermissions`), `WorkshopConfig`, `GoogleSheetsTemplate` |
| `data/AppStrings.kt` | Типизированная локализация **UK (по умолчанию) / RU** |
| `data/WorkshopPreferences.kt` | Приватное хранение конфигурации и прав в `SharedPreferences` + чтение `BuildConfig` из Secrets/`.env` |
| `domain/AnalyticsEngine.kt` | OEE, Парето простоев (11 причин), анализ брака (по станкам, операторам, причинам, операциям, инструменту), сравнение ФОТ в `₴` |
| `domain/QualityToleranceEngine.kt` | Расчёт допусков ОТК (`PASS` / `WARN` в граничной зоне 15% / `FAIL`), вердикт партии, пресеты операций и JSON-кодек замеров |
| `domain/ToolWearEngine.kt` | Прогноз износа режущего инструмента по наработке и списаниям со склада |
| `domain/PayrollAndExport.kt` | Расчёт зарплаты в `₴`, `CsvExporter` (включая `buildQualityCsv`, `buildInventoryCsv`, `buildInventoryMovementsCsv`), `BackupJsonCodec` (формат `2.4.0`), `ShiftChecklistHelper` |
| `domain/InventoryCalculator.kt`, `domain/QrPairingCodec.kt`, `domain/FormatUtils.kt` | Расчёт остатков прутка/инструмента, кодек QR-ссылки сопряжения `cncwpa://pair`, форматирование циклов и длительностей |
| `domain/TelegramBotFormatter.kt` | HTML-форматирование дашбордов/отчётов/алертов, экранирование, парсер команд бота, `replyKeyboard` |
| `security/PinSecurity.kt` | PBKDF2-HMAC-SHA256 хеширование PIN, генерация ключей, CSV-санитизация |
| `service/MonitoringForegroundService.kt`, `service/CncNotificationHelper.kt` | Фоновая служба мониторинга SOS и простоев со звуком и вибрацией |
| `sync/LocalSyncHttpServer.kt` | Встроенный HTTP-сервер синхронизации (LAN, `X-Key`) |
| `sync/CncNetworkClients.kt` | HTTP-клиент синхронизации, `TelegramBotClient` (`sendMessage`, `sendPhoto`, `getUpdates`, `setMyCommands`), `GoogleSheetsClient` |
| `sync/SyncMergeEngine.kt` | Дедупликация и слияние снимков `WorkshopSnapshot`, подсчёт очереди `PendingSyncSummary` |
| `ui/WorkshopViewModel.kt` | Единый `AndroidViewModel` с `StateFlow`, запуском локального сервера, polling Telegram-бота, ОТК и синхронизацией |
| `ui/components/BarcodeScannerDialog.kt` | Сканер QR/штрих-кодов (CameraX `COMPATIBLE` TextureView + ZXing + ручной ввод) |
| `ui/components/PhotoAttachmentControl.kt` | Кнопки «Камера» (`TakePicture` + `FileProvider`) и «Галерея» (`PickVisualMedia`), превью и удаление фото |
| `ui/components/QrCodeBitmap.kt`, `CommonComponents.kt` | Генерация QR-битмапа (ZXing), карточки, пилюли статусов |
| `ui/screens/*.kt` | Экраны: `LoginAndRegistrationScreen`, `FloorScreen`, `MachinesScreen`, `InventoryScreen`, `QualityScreen`, `SosScreen`, `TimesheetScreen`, `AdminDashboardScreen`, `AdminAnalyticsSection`, `SettingsScreen` |
| `util/DefectPhotoStorage.kt` | Сжатие, EXIF-нормализация и хранение фото дефектов/ОТК в `filesDir/defect_photos/` |

## Тесты и ресурсы

- `app/src/main/AndroidManifest.xml`, `app/src/main/res/xml/file_paths.xml`, `app/src/main/res/xml/network_security_config.xml`
- `app/src/test/java/com/example/CncCoreLogicTest.kt` — модульные тесты доменной логики, ОТК, склада, износа, Telegram, синхронизации
- `app/src/test/java/com/example/ExampleRobolectricTest.kt` — Robolectric-тесты ресурсов, JSON-сериализации и бэкапов
