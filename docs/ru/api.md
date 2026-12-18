# REST API

[К документации](../README.md) · [English](../en/api.md)

Веб-панель — тонкий клиент поверх REST API, который приложение обслуживает на **порту 8041**. Его можно использовать напрямую из скриптов, Home Assistant, заданий cron и т. п.

> ⚠️ API даёт доступ к журналу звонков, SMS и контактам и может отправлять SMS. Прочитайте раздел [Безопасность](security.md), прежде чем открывать его за пределы доверенной сети.

## Содержание

- [Основы](#основы)
- [Эндпоинты](#эндпоинты)
- [Форматы объектов](#форматы-объектов)
- [Примеры (curl)](#примеры-curl)
- [Ошибки](#ошибки)

## Основы

- **Базовый URL:** `http://<phone-ip>:8041`
- **Аутентификация:** HTTP **Basic**. Имя пользователя: любое. Пароль: тот, что на главном экране приложения. Если пароль отключён на вкладке *Общее*, аутентификация не требуется.
- **Формат:** JSON (`application/json; charset=utf-8`) для запросов и ответов. Тела запросов ограничены **1 МБ**.
- **Кэширование:** каждый ответ содержит `Cache-Control: no-store`.
- Временные метки (`date`, `t`) — **миллисекунды с начала эпохи Unix**. Длительности — в **секундах**.
- Отсутствие разрешений времени выполнения не приводит к ошибкам при чтении — соответствующий список просто пуст.

## Эндпоинты

| Метод | Путь | Описание |
|---|---|---|
| `GET` | `/` , `/index.html` | Веб-панель |
| `GET` | `/api/status` | Статус службы, локальный IP/порт, флаги разрешений, флаг роли фильтра звонков |
| `GET` | `/api/calls?limit=&offset=` | Системный журнал звонков, сначала новые. `limit` ≤ 2000 (по умолчанию 300), `offset` ≥ 0 |
| `GET` | `/api/contacts` | Контакты, сгруппированные по человеку |
| `POST` | `/api/contacts` | Добавить контакт. Тело: `{"name","number"}` |
| `DELETE` | `/api/contacts/{id}` | Удалить контакт по id |
| `GET` | `/api/sims` | Установленные SIM-карты |
| `GET` | `/api/config` | Общие настройки и правила (пароль **не** включён) |
| `PUT` | `/api/global` | Обновить общие настройки и/или пароль |
| `POST` | `/api/rules` | Создать или обновить правило (ищется по `id` или по номеру) |
| `DELETE` | `/api/rules/{id}` | Удалить правило |
| `GET` | `/api/events` | Журнал действий службы, сначала новые (макс. 1000) |
| `POST` | `/api/events/clear` | Очистить журнал действий |
| `GET` | `/api/sms/threads` | SMS-переписки |
| `GET` | `/api/sms?number=&q=&limit=` | Сообщения одной переписки (`number`) или текстовый поиск (`q`). `limit` ≤ 5000 |
| `POST` | `/api/sms/send` | Отправить SMS. Тело: `{"number","body","subId"}` |

Всё остальное возвращает `404 {"error":"not found"}`.

## Форматы объектов

### `GET /api/status`

```json
{
  "running": true,
  "ip": "192.168.1.50",
  "port": 8041,
  "perms": {
    "callLog": true, "contacts": true, "phoneState": true, "endCall": true,
    "sms": true, "sendSms": true, "writeContacts": true
  },
  "screeningRole": true
}
```

### Звонок (`/api/calls`)

```json
{
  "id": 1234,
  "number": "+79001112233",
  "type": 2,
  "date": 1765900000000,
  "duration": 62,
  "name": "Contact name",
  "geo": "Russia",
  "simSlot": 2,
  "sim": "SIM 2 · Operator",
  "action": "Ended by limit 9m 0s (general settings)"
}
```

`type`: `1` входящий · `2` исходящий · `3` пропущенный · `4` голосовая почта · `5` отклонённый · `6` заблокированный · `7` отвечен на другом устройстве. `action` пуст, если служба ничего не делала. Текст действия формируется приложением на **русском** (например, `Сброшен по лимиту 9м 0с (общие настройки)`); английские строки в этих примерах — переводы.

### Контакт (`/api/contacts`)

```json
{ "id": 77, "name": "Contact name", "numbers": ["+79001112233", "89001112233"] }
```

### SIM (`/api/sims`)

```json
{ "slot": 1, "subId": 3, "name": "Operator", "number": "", "label": "SIM 1 · Operator" }
```

Передайте `subId` в `/api/sms/send`, чтобы выбрать SIM (`0` = по умолчанию).

### Конфигурация (`/api/config`)

```json
{
  "global": { "inBlock": false, "outBlock": false, "inLimit": 900, "outLimit": 360, "outDialComp": 0 },
  "rules": [
    { "id": "2f0c…", "number": "+79001112233", "name": "Label",
      "inMode": "block", "outMode": "inherit", "inLimit": null, "outLimit": 5 }
  ],
  "hasPassword": true
}
```

Лимиты — в **секундах**; `null` = наследовать, `0` = без лимита. Режимы: `inherit`, `allow`, `block`.

### `PUT /api/global`

Отправьте любое подмножество полей:

```json
{ "inBlock": true, "outBlock": false, "inLimit": 900, "outLimit": 360,
  "outDialComp": 20, "password": "new-password" }
```

- `outDialComp` ограничивается диапазоном 0–600; лимиты не могут быть отрицательными.
- `"password": ""` **отключает аутентификацию** — избегайте этого в недоверенных сетях.
- В ответе возвращается новый `/api/config`.

### `POST /api/rules`

```json
{ "id": "", "number": "+79001112233", "name": "Label",
  "inMode": "block", "outMode": "inherit", "inLimit": "", "outLimit": 300 }
```

В номере должно быть ≥ 3 цифр. Если `id` пуст, обновляется существующее правило с тем же номером (по последним 10 цифрам), иначе создаётся новое. Возвращает сохранённое правило.

### SMS-переписка (`/api/sms/threads`)

```json
{ "number": "+79001112233", "last": "Last message text", "date": 1765900000000,
  "type": 1, "count": 12, "unread": 2 }
```

### SMS-сообщение (`/api/sms`)

```json
{ "id": 501, "number": "+79001112233", "key": "9001112233", "body": "Text",
  "date": 1765900000000, "type": 1, "read": 1, "simSlot": 1, "sim": "SIM 1 · Operator", "app": false }
```

`type`: `1` полученное · `2` отправленное. `app: true` помечает сообщения, отправленные через панель и хранимые самим Call Manager (отрицательные id).

### Событие (`/api/events`)

```json
{ "t": 1765900000000, "number": "+79001112233", "dir": "in",
  "action": "Blocked incoming (rule: Label)", "cs": 1765899990000 }
```

`dir`: `in` или `out`; `cs` — время начала звонка, по которому событие связывается со строкой журнала.

## Примеры (curl)

```bash
PHONE=http://192.168.1.50:8041
AUTH="-u any:YOURPASSWORD"

# статус
curl $AUTH $PHONE/api/status

# последние 20 звонков
curl $AUTH "$PHONE/api/calls?limit=20"

# задать общие лимиты: входящие 15 мин, исходящие 6 мин, поправка на дозвон 20 с
curl $AUTH -X PUT $PHONE/api/global \
     -H 'Content-Type: application/json' \
     -d '{"inLimit":900,"outLimit":360,"outDialComp":20}'

# заблокировать входящие звонки с одного номера
curl $AUTH -X POST $PHONE/api/rules \
     -H 'Content-Type: application/json' \
     -d '{"number":"+79001112233","name":"Spam","inMode":"block"}'

# отправить SMS с SIM по умолчанию
curl $AUTH -X POST $PHONE/api/sms/send \
     -H 'Content-Type: application/json' \
     -d '{"number":"+79001112233","body":"Hello from curl","subId":0}'

# поиск по тексту SMS
curl $AUTH "$PHONE/api/sms?q=code&limit=50"
```

Python:

```python
import requests
s = requests.Session(); s.auth = ("any", "YOURPASSWORD")
base = "http://192.168.1.50:8041"
print(s.get(f"{base}/api/calls", params={"limit": 5}).json())
```

## Ошибки

| Статус | Значение |
|---|---|
| `200` | OK |
| `400` | Некорректные данные — тело `{"error": "…"}` (например, неверный номер, нет разрешения на контакты, пустое имя контакта) |
| `401` | Пароль отсутствует/неверен (`WWW-Authenticate: Basic realm="Call Manager"`) |
| `404` | Неизвестный путь |
| `413` | Тело запроса больше 1 МБ |
| `500` | Непредвиденная ошибка — тело `{"error": "…"}` |
