# CLAUDE.md

Этот файл содержит инструкции для Claude Code (claude.ai/code) при работе с данным репозиторием.

## Команды

```bash
# Сборка
./mvnw clean install          # Полная сборка + тесты
./mvnw clean package          # Сборка без тестов: добавить -DskipTests

# Запуск
./mvnw spring-boot:run

# Тесты
./mvnw test                   # Все тесты
./mvnw test -Dtest=ClassName  # Один тестовый класс

# Только компиляция
./mvnw compile
```

В Windows CMD использовать `mvnw.cmd` вместо `./mvnw` (в bash не нужно).

## Архитектура

Скелет приложения на Spring Boot 3.5, интегрирующийся с **GigaChat от Сбера** (российская LLM) через уровень абстракции Spring AI.

**Стек:** Java 17 · Spring Boot 3.5 (SNAPSHOT) · Spring AI 1.0.1 · Thymeleaf · Lombok · Maven

**Точка входа:** `com.lapitus.gigaquartz.GigaquartzApplication`

**Планируемая архитектура** (контроллеры и сервисы ещё не реализованы):
```
HTTP → Spring MVC Controller → Service → Spring AI ChatClient → GigaChat API
                                       → Spring AI EmbeddingClient
```

**Интеграция с GigaChat** настроена, но ещё не подключена к логике приложения:
- `application.yaml` задаёт bearer-аутентификацию, scope `GIGACHAT_API_PERS`, параметры модели по умолчанию (temperature=0.5, top-p=0.5, max-tokens=500)
- Модель эмбеддингов `Embeddings` с размерностью 1024
- Путь к CA-сертификату захардкожен под локальный Windows-путь (`D:/docker_volumes/russian_trusted_root_ca.cer`) — нужно вынести в конфигурацию для других окружений

## Конфигурация

- Учётные данные GigaChat в `application.yaml` захардкожены — вынести в переменные окружения перед деплоем
- Spring AI бины `ChatClient` и `EmbeddingModel` автоконфигурируются и доступны через стандартный DI
- Базовый пакет для сканирования компонентов: `com.lapitus.gigaquartz`
