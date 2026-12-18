# Архитектура

[К документации](../README.md) · [English](../en/architecture.md)

Как устроен Call Manager. Всё приложение — около 2 400 строк в 11 Java-файлах плюс один HTML-файл.

## Содержание

- [Карта компонентов](#карта-компонентов)
- [Исходные файлы](#исходные-файлы)
- [Ход звонка](#ход-звонка)
- [Хранение данных](#хранение-данных)
- [HTTP-сервер](#http-сервер)
- [Манифест Android: разрешения и компоненты](#манифест-android-разрешения-и-компоненты)
- [Проектные решения](#проектные-решения)

## Карта компонентов

```mermaid
flowchart TB
    subgraph UI["Интерфейс на телефоне"]
        MA["MainActivity<br/>статус, разрешения, кнопки"]
    end
    subgraph Service["CallService (служба переднего плана)"]
        WS["WebServer :8041"]
        CM["CallMonitor"]
    end
    subgraph System["Система Android"]
        TM["TelephonyManager<br/>PHONE_STATE / NEW_OUTGOING_CALL"]
        CS["ScreeningService<br/>(CallScreeningService)"]
        AL["AlarmManager"]
        PR["Провайдеры: CallLog, SMS, Contacts, SIM"]
    end
    ST[("Store<br/>SharedPreferences + JSON-файлы")]
    BR["BootReceiver"] -- "запуск после загрузки" --> Service
    MA -- "запуск / остановка" --> Service
    TM --> CM
    CS --> ST
    CM --> ST
    CM -- "endCall()" --> TM
    AL -- "LimitReceiver" --> CM
    WS --> ST
    WS --> PR
    Browser["Браузер"] -- "HTTP :8041" --> WS
```

## Исходные файлы

Пакет `com.callmgr.app`:

| Файл | Строк | Роль |
|---|---:|---|
| `MainActivity` | 164 | Единственный экран: текст статуса, кнопки разрешений/роли/батареи, запуск/остановка, открытие веб-интерфейса |
| `CallService` | 136 | Служба переднего плана. Показывает тихое уведомление, запускает `WebServer` и `CallMonitor`, определяет локальный IP, обновляет уведомление каждые 30 с |
| `WebServer` | 326 | Самописный HTTP/1.1-сервер на `ServerSocket`, Basic-аутентификация, REST-маршруты, отдаёт `index.html` |
| `CallMonitor` | 259 | Слушает широковещательные сообщения о состоянии телефона и исходящих звонках, применяет решения, запускает таймер лимита, wake lock и будильник, повторяет `endCall()` |
| `ScreeningService` | 28 | `CallScreeningService`: отклоняет/запрещает звонки до их начала; запоминает исходящий номер |
| `Store` | 389 | Настройки, правила, логика решений (`decide`), журнал событий службы, SMS, отправленные из интерфейса, пароль |
| `CallLogReader` | 165 | Читает журнал звонков, связывает события службы со строками, выводит/добавляет/удаляет контакты |
| `SmsHelper` | 163 | Читает все SMS, строит цепочки, ищет, отправляет SMS (многочастные, по SIM) |
| `SimHelper` | 104 | Перечисляет SIM-карты (слот, оператор, номер) через `SubscriptionManager` |
| `LimitReceiver` | 14 | Приёмник будильника — страховка, запускающая сброс звонка |
| `BootReceiver` | 17 | Перезапускает службу после загрузки, если она была включена |
| `assets/index.html` | 595 | Вся панель: HTML, CSS и JS в одном файле |

## Ход звонка

```mermaid
sequenceDiagram
    participant OS as Android
    participant SC as ScreeningService
    participant CM as CallMonitor
    participant ST as Store
    participant TM as TelecomManager
    OS->>SC: onScreenCall(details)
    SC->>ST: decide(number, direction)
    alt заблокирован
        SC-->>OS: запретить / отклонить звонок
        SC->>ST: addEvent("Blocked ...")
    else разрешён
        SC-->>OS: разрешить
    end
    OS->>CM: PHONE_STATE = OFFHOOK
    CM->>ST: decide(number, direction)
    alt limit > 0
        CM->>CM: wake lock + тикер 1 с + точный будильник
        Note over CM: достигнут дедлайн
        CM->>TM: endCall() (повтор каждые 2 с, максимум 8)
        CM->>ST: addEvent("Ended by limit ...")
    end
    OS->>CM: PHONE_STATE = IDLE
    CM->>CM: отмена таймеров, освобождение wake lock
```

Если роль фильтра звонков не выдана, блокировку выполняет сам `CallMonitor`: при `RINGING` он принимает решение и вызывает `endCall()`; для исходящих звонков он отменяет широковещательное сообщение `NEW_OUTGOING_CALL`.

## Хранение данных

Всё находится в **приватном хранилище** приложения (`allowBackup="false"`, поэтому данные не попадают в резервные копии Android):

| Что | Где | Формат |
|---|---|---|
| Настройки, правила, пароль | файл `SharedPreferences` `callmgr`, ключ `cfg` | JSON-строка (пароль **в открытом виде**) |
| Флаг «служба включена» | `SharedPreferences` `callmgr`, ключ `enabled` | boolean |
| События службы (макс. **1000**) | `files/events.json` | JSON-массив |
| SMS, отправленные из панели (макс. **2000**) | `files/sms_out.json` | JSON-массив |

Журнал звонков, входящие SMS, контакты и информация о SIM **читаются напрямую** из контент-провайдеров Android — Call Manager не хранит их копии.

Структура `cfg`:

```json
{
  "global": { "inBlock": false, "outBlock": false, "inLimit": 0, "outLimit": 0, "outDialComp": 0 },
  "rules": [
    { "id": "uuid", "number": "+7900…", "name": "Label",
      "inMode": "inherit|allow|block", "outMode": "inherit|allow|block",
      "inLimit": null, "outLimit": 600 }
  ],
  "password": "…"
}
```

## HTTP-сервер

- Обычный `ServerSocket`, привязанный ко **всем интерфейсам**, порт **8041**, один поток на соединение из кэшируемого пула.
- Строка запроса и заголовки разбираются вручную; тело запроса ограничено **1 МБ** (иначе `413`).
- Каждый ответ содержит `Cache-Control: no-store` и `Connection: close`.
- **Basic-аутентификация** на каждом запросе, включая страницу: имя пользователя игнорируется, пароль сравнивается за постоянное время через `MessageDigest.isEqual`. Пустой сохранённый пароль отключает аутентификацию.
- Нет TLS, нет заголовков CORS, нет сессий, нет ограничения частоты запросов.
- Список эндпоинтов: [API](api.md).

## Манифест Android: разрешения и компоненты

Разрешения объяснены в разделе [Безопасность](security.md#разрешения-и-зачем-они-нужны). Компоненты:

- `MainActivity` (запускаемая)
- `CallService` — служба переднего плана типа `specialUse` (*«Local call management web server»*)
- `ScreeningService` — привязывается системой через `BIND_SCREENING_SERVICE`
- `LimitReceiver` (не экспортируется), `BootReceiver` (`BOOT_COMPLETED`)
- `usesCleartextTraffic="true"` (панель работает по обычному HTTP)

## Проектные решения

- **Без библиотек:** APK остаётся крошечным (~100 КБ), исключены риски цепочки поставок, код легко проверить.
- **Сервер на телефоне** вместо облачного ретранслятора: журнал звонков и SMS никогда не покидают вашу сеть.
- **Три уровня контроля времени** (тикер, wake lock, точный будильник): одиночный таймер на `Handler` дрейфует или замирает, когда процессор спит.
- **Два пути блокировки** (роль фильтра звонков + широковещательное сообщение/`endCall`), потому что правила Android различаются между версиями и производителями.
- **События привязываются по времени начала звонка** (±20 с), чтобы каждая строка журнала показывала, что именно произошло с *этим* звонком.
