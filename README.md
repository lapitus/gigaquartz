# GigaQuartz

Чат-приложение на Spring Boot, интегрирующееся с [GigaChat от Сбера](https://developers.sber.ru/docs/ru/gigachat/overview) через Spring AI.
Поддерживает отложенную отправку сообщений через Quartz Scheduler.

## Возможности

- Чат с GigaChat в браузере (потоковый режим через SSE)
- Планирование задач через естественный язык: _«Через 30 минут ответь на вопрос...»_
- Отложенные задачи хранятся в H2 и переживают перезапуск приложения
- Проверка статуса и результата задачи по ID
- Автоматическая очистка старых записей из БД
- Markdown-форматирование ответов в чате

## Стек

| Компонент | Технология |
|---|---|
| Backend | Java 17, Spring Boot 3.5 |
| AI | Spring AI 1.0.1, GigaChat API |
| Scheduler | Quartz 2.5 (JDBC job store) |
| База данных | H2 (файловый режим) |
| Frontend | Thymeleaf, marked.js |

## Быстрый старт

### Требования

- Java 17+
- Учётные данные GigaChat ([получить в личном кабинете](https://developers.sber.ru/studio))
- CA-сертификат Минцифры ([скачать](https://www.gosuslugi.ru/crt))

### Конфигурация

В `src/main/resources/application.yaml` указать:

```yaml
spring:
  ai:
    gigachat:
      auth:
        bearer:
          api-key: <ВАШ_API_KEY>
        scope: GIGACHAT_API_PERS   # или GIGACHAT_API_CORP
        certs:
          ca-certs: file:<путь_к_сертификату>
```

> Перед деплоем вынести credentials в переменные окружения.

### Запуск

```bash
./mvnw spring-boot:run
```

Приложение доступно на `http://localhost:8080`.

## Использование

### Обычный чат

Просто введите сообщение — GigaChat ответит в реальном времени.

### Отложенная задача

Напишите фразу с указанием времени:

```
Через 2 минуты ответь на вопрос: какая сейчас погода в Москве?
Через 1 час напомни мне проверить сборку.
```

GigaChat определит намерение и создаст задачу. В ответе придёт ID:

```
Задача запланирована. ID: 3f2a1b4c-...
```

### Проверка статуса задачи

Через чат:
```
Статус задачи 3f2a1b4c-...
```

Через REST API:
```
GET http://localhost:8080/api/jobs/3f2a1b4c-...
```

Список всех задач:
```
GET http://localhost:8080/api/jobs
```

## REST API

| Метод | URL | Описание |
|---|---|---|
| `GET` | `/` | Веб-интерфейс чата |
| `POST` | `/api/chat` | Синхронный запрос к GigaChat |
| `POST` | `/api/chat/stream` | Потоковый запрос (SSE) |
| `GET` | `/api/jobs` | Список всех задач |
| `GET` | `/api/jobs/{id}` | Статус и результат задачи |

## База данных

H2 хранится в файле `./data/gigaquartz.mv.db`.

**H2 Console** доступна по адресу `http://localhost:8080/h2-console`:
- JDBC URL: `jdbc:h2:file:./data/gigaquartz;AUTO_SERVER=TRUE`
- Username: `sa`
- Password: *(пусто)*

### Настройка очистки

В `application.yaml`:

```yaml
gigaquartz:
  cleanup:
    max-age-days: 30      # удалять завершённые задачи старше N дней (0 = отключить)
    max-records: 1000     # максимум записей в таблице (0 = отключить)
    interval-ms: 3600000  # интервал проверки в мс (по умолчанию 1 час)
```

Очистка затрагивает только задачи со статусом `DONE` или `FAILED`. Задачи в статусе `PENDING` не удаляются.

## Архитектура

```
HTTP → ChatController → ChatClient (Spring AI)
                              ↓ tool calling
                         ChatTools
                           ├── scheduleMessage  →  SchedulerService → Quartz + H2
                           ├── getJobStatus     →  ScheduledJobRepository
                           └── listJobs         →  ScheduledJobRepository

Quartz (по расписанию):
  SendMessageJob → ChatClient → GigaChat API → сохранить результат в H2
```

## Известные ограничения

- Tool calling работает только с моделями, поддерживающими функции (`GigaChat-Pro`, `GigaChat-Max`). Базовая модель `GigaChat` может не вызывать инструменты.
- Учётные данные GigaChat захардкожены в `application.yaml` — необходимо вынести в env перед деплоем.
- Путь к CA-сертификату привязан к локальной машине.
