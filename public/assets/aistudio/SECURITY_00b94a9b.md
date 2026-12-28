# Безопасность (CNC Plus WPA)

1. **Аутентификация и PIN-коды (`PinSecurity`)**
   - В коде и базе данных Room никогда не хранятся открытые PIN-коды — используется salted **PBKDF2-HMAC-SHA256** (16-байтная случайная соль, константное сравнение хешей).
   - Подсказки с PIN-кодами убраны с экрана входа.
   - При первом входе со стандартным PIN (`0000`) приложение принудительно требует смены PIN (`MandatoryPinChangeDialog`).
   - Встроена защита от перебора PIN (временная блокировка после серии неудачных попыток).

2. **Секреты и токены**
   - Токен Telegram-бота (`TELEGRAM_BOT_TOKEN`) не зашит в исходный код; при сборке считывается из `.env` / Secrets Panel через `BuildConfig` или задаётся локально в `SharedPreferences` (`Context.MODE_PRIVATE`).
   - Файлы `.env`, `local.properties`, `*.jks`, `*.keystore` (кроме шаблонного `debug.keystore.base64`) исключены в `.gitignore`.

3. **Локальная и удалённая синхронизация**
   - Встроенный `LocalSyncHttpServer` предназначен для доверенной локальной Wi-Fi сети цеха и защищён ключом доступа (`X-Key`, сравнение без утечки по времени, генерация криптостойкого ключа в `PinSecurity`).
   - Вне локальной сети (интернет) используйте HTTPS-адрес сервера или защищённый туннель.
   - При подключении к Google Apps Script допускаются только `https://` URL и обязательная проверка секретного токена.

4. **Telegram-бот**
   - Критичные команды управления станками и SOS (`/start_machine`, `/pause`, `/pause_all`, `/accept_sos`) авторизуются строго по совпадению `senderUserId == telegramAdminId`.
   - Все пользовательские строки в HTML-сообщениях экранируются (`TelegramBotFormatter.escapeHtml`).

5. **Экспорт, файлы и разрешения Android (Google Play Compliance)**
   - При экспорте CSV применяется защита от CSV/Formula Injection (`PinSecurity.sanitizeCsvCell`).
   - Выбор фото из галереи выполняется через zero-permission Android Photo Picker (`PickVisualMedia`) без разрешений `READ_MEDIA_IMAGES` / `READ_EXTERNAL_STORAGE`.
   - Съёмка фото дефектов и сканирование QR/штрих-кодов используют runtime-разрешение `CAMERA` и изолированное хранилище приложения `filesDir/defect_photos/` через `FileProvider` (`${applicationId}.fileprovider`).
   - `android:allowBackup="false"` в `AndroidManifest.xml` предотвращает утечку локальных данных через облачное резервное копирование ОС.
