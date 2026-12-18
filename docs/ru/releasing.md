# Выпуск релиза: публикация APK

[К документации](../README.md) · [English](../en/releasing.md)

**Не** коммитьте APK-файлы в git — используйте **GitHub Releases**. (`*.apk` уже есть в `.gitignore`.)

## 1. Сборка

В Windows запустите `build.bat`; результат — `CallManager.apk`. С Gradle: `gradle assembleDebug` → `app/build/outputs/apk/debug/app-debug.apk`. См. [Установка и сборка](installation.md#4-сборка-из-исходников).

Перед новой версией увеличьте `versionCode` и `versionName` в `app/build.gradle`.

## 2. Подпись

`build.bat` собирает **debug**-вариант, подписанный отладочным ключом Android. Для тестирования и личного использования этого достаточно. Для распространяемого релиза подпишите собственным ключом:

```bash
keytool -genkeypair -v -keystore callmanager-release.jks -keyalg RSA -keysize 2048 -validity 10000 -alias callmanager
```

Затем добавьте блок `signingConfigs.release` в `app/build.gradle` (пароли читайте из неотслеживаемого `keystore.properties`) и запустите `gradle assembleRelease`. **Никогда не коммитьте хранилище ключей** (`*.jks`, `*.keystore`, `keystore.properties` есть в `.gitignore`) и **делайте его резервную копию**: если вы его потеряете, пользователям придётся удалить старое приложение перед установкой новой сборки.

> Android устанавливает обновление, только если оно подписано тем же ключом, что и установленное приложение.

## 3. Контрольная сумма

```bash
sha256sum CallManager-1.0.apk          # Linux / macOS
certutil -hashfile CallManager-1.0.apk SHA256   # Windows
```

Укажите SHA-256 в описании релиза, чтобы люди могли проверить загрузку.

## 4. Создание релиза

1. GitHub → **Releases → Draft a new release**.
2. Тег `v1.0`, название `Call Manager 1.0`.
3. Переименуйте файл в `CallManager-1.0.apk` и прикрепите его.
4. Вставьте описание (см. шаблон ниже) и опубликуйте.

С помощью GitHub CLI:

```bash
gh release create v1.0 CallManager-1.0.apk --title "Call Manager 1.0" --notes-file RELEASE_NOTES.md
```

## 5. Шаблон описания релиза

```markdown
## Call Manager 1.0

Управляемый через веб менеджер звонков для Android 10+: блокировка звонков,
ограничение длительности звонков, чтение/отправка SMS и управление контактами
из браузера в вашей сети.

### Установка
1. Скачайте CallManager-1.0.apk и установите его (разрешите установку из неизвестных источников).
2. Откройте приложение → 1. Выдать разрешения → 2. Назначить фильтр звонков (рекомендуется) → 3. Отключить оптимизацию батареи.
3. Откройте http://<phone-ip>:8041 с устройства в той же сети Wi-Fi. Пароль: на главном экране приложения.

### Важно
- Обычный HTTP + пароль. Используйте только в доверенных сетях; никогда не открывайте порт в интернет.
- APK подписан отладочным ключом.
- Приложение и веб-панель на русском языке.

SHA-256: `PUT_HASH_HERE`
```
