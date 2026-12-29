# Безопасность (CNC Plus WPA)

1. **Аутентификация и PIN-коды (`PinSecurity`, `WorkshopViewModel`)**
   - В коде и базе данных Room не хранятся открытые PIN-коды — используется **salted SHA-256** (`"$salt:$pin"`, 16-байтная случайная соль `SecureRandom`, константное сравнение `MessageDigest.isEqual`).
   - Подсказки с PIN-кодами не выводятся на экране входа (`LoginAndRegistrationScreen.kt`).
   - При первом входе со стандартным PIN администратора (`0000`) приложение принудительно требует смены PIN (`MandatoryPinChangeDialog`); использовать `0000` как новый PIN запрещено.
   - Встроена защита от перебора: после **5 неверных попыток** вход блокируется на **30 секунд**.

2. **Секреты и токены**
   - Токен Telegram-бота (`TELEGRAM_BOT_TOKEN`) не зашит в исходный код; при сборке считывается из `.env` / AI Studio Secrets через `BuildConfig` или задаётся локально в `SharedPreferences` (`Context.MODE_PRIVATE`).
   - Файлы `.env`, `local.properties`, `*.jks`, `*.keystore` (кроме шаблонного `debug.keystore.base64`) исключены в `.gitignore`.

3. **Локальная и удалённая синхронизация**
   - Встроенный `LocalSyncHttpServer` предназначен для доверенной локальной Wi-Fi сети цеха (порт `8080`) и защищён ключом доступа (`X-Key`, генерация криптостойкого ключа в `PinSecurity`).
   - В `network_security_config.xml` HTTP разрешён для локальной сети цеха; для доступа через интернет используйте HTTPS-адрес или защищённый туннель.
   - В `GoogleSheetsClient` допускаются только `https://` URL с проверкой секретного токена.

4. **Telegram-бот**
   - Критичные команды управления станками и SOS (`/start_machine`, `/pause`, `/pause_all`, `/accept_sos`, inline-кнопки управления) авторизуются строго по совпадению `senderUserId == telegramAdminId`.
   - Все пользовательские строки в HTML-сообщениях экранируются (`TelegramBotFormatter.escapeHtml`), включая live-сводку станка (`formatMachineDetail`), алерты износа и ТО.

5. **Экспорт, файлы, целостность APK и разрешения Android**
   - При экспорте CSV применяется защита от CSV/Formula Injection (`PinSecurity.sanitizeCsvCell`).
   - Выбор фото дефектов и чертежей техкарт из галереи выполняется через zero-permission Android Photo Picker (`PickVisualMedia`) без `READ_MEDIA_IMAGES` / `READ_EXTERNAL_STORAGE`.
   - Съёмка фото (дефекты, ОТК, техкарты) и сканирование QR/штрих-кодов используют runtime-разрешение `CAMERA` и изолированное хранилище приложения `filesDir/defect_photos/` через `FileProvider` (`${applicationId}.fileprovider`).
   - `android:allowBackup="false"` в `AndroidManifest.xml` предотвращает утечку локальных данных через автобэкап ОС.
   - Для контроля целостности тестовой сборки рядом с `APK/CNC-WPA-debug.apk` хранится контрольная сумма `APK/CNC-WPA-debug.apk.sha256` (APK подписан по схеме v2).
   - **Ограничение промышленной безопасности:** приложение выполняет мониторинг и учёт и не отправляет G-code команды напрямую в стойку ЧПУ.
