# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Команды

```bash
# Сборка
./mvnw clean install            # Полная сборка + тесты
./mvnw clean package -DskipTests  # Сборка без тестов

# Запуск
./mvnw spring-boot:run

# Тесты
./mvnw test                          # Все тесты
./mvnw test -Dtest=ClassName         # Один класс
./mvnw test -Dtest=ClassName#method  # Один метод

# Компиляция без сборки
./mvnw compile
```

В Windows CMD использовать `mvnw.cmd` вместо `./mvnw`.

## Конфигурация окружения

Приложение читает локальные секреты из `application-local.yaml` (файл в `.gitignore`). Пример — `application-local.yaml.example`:

```yaml
spring:
  ai:
    gigachat:
      auth:
        bearer:
          api-key: <ВАШ_API_KEY>
        scope: GIGACHAT_API_PERS   # или GIGACHAT_API_CORP
        certs:
          ca-certs: file:<путь к russian_trusted_root_ca.cer>
```

Либо через переменные окружения: `GIGACHAT_API_KEY`, `GIGACHAT_SCOPE`, `GIGACHAT_CA_CERT`.

## Архитектура

**Стек:** Java 21 · Spring Boot 3.5 (SNAPSHOT) · Spring AI 1.0.1 · Quartz Scheduler · JPA/H2 · Thymeleaf · Lombok

Чат-приложение, где GigaChat (российская LLM от Сбера) может сама планировать отложенные задачи через инструмент `scheduleMessage`.

### Поток данных

```
Браузер (index.html)
  │  POST /api/chat/stream  (SSE)
  ▼
ChatController
  │  ChatClient (Spring AI) + MessageWindowChatMemory (10 сообщений, in-memory)
  │  defaultTools = ChatTools
  ▼
GigaChat API  ──[tool call]──▶  ChatTools.scheduleMessage()
                                    │
                                    ▼
                              SchedulerService  ──▶  Quartz Scheduler
                              ScheduledJobRepository (JPA → H2)
                                    │  (при срабатывании триггера)
                                    ▼
                              SendMessageJob  ──▶  GigaChat API (без памяти)
```

### Ключевые компоненты

| Класс | Роль |
|---|---|
| `ChatController` | REST-эндпоинты `/api/chat`, `/api/chat/stream`, `/api/jobs` |
| `ChatTools` | Spring AI `@Tool`-методы: `scheduleMessage`, `listJobs`, `getJobStatus` |
| `SchedulerService` | Создаёт Quartz-задачи, хранит метаданные в `ScheduledJob` (JPA) |
| `SendMessageJob` | Quartz `Job`: при срабатывании отправляет сообщение в GigaChat и сохраняет результат |
| `JobCleanupService` | `@Scheduled` — раз в час удаляет старые записи по возрасту и лимиту |

### Хранение данных

- **Quartz** использует JDBC job store (таблицы создаются автоматически `initialize-schema: always`) в той же H2 БД
- **H2** работает в режиме файла (`./data/gigaquartz`) с `AUTO_SERVER=TRUE` — консоль доступна на `/h2-console`
- **Память чата** — `InMemoryChatMemoryRepository`, не персистентна между перезапусками

### Важные детали

- `SendMessageJob` создаёт **новый** `ChatClient` без памяти и без инструментов — это намеренно, чтобы избежать рекурсии при выполнении отложенной задачи
- Статусы `ScheduledJob`: `PENDING` → `DONE` | `FAILED`
- Системный промпт в `ChatController` требует от модели включать `ID` задачи в ответ дословно
- Параметры очистки (`max-age-days`, `max-records`, `interval-ms`) настраиваются через `gigaquartz.cleanup.*` в `application.yaml`
