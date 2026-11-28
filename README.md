# Лабораторные работы №1–6. Учет договоров

Клиент ходит только в шлюз. Export CSV (лаба 5): `report-service` → RabbitMQ → `file-service` → MinIO.  
Чтение сохранённых отчетов (лаба 6): `contract-service` асинхронно (`CompletableFuture` + `RestTemplate`) ходит в `file-service`.

```
client
  → gateway:8080
      → contract-service:8081 → postgres
          └─(CompletableFuture / RestTemplate)→ file-service:8083 → MinIO
      → report-service:8082
          → contract-service:8081 → postgres
          → RabbitMQ → file-service:8083 → MinIO
      → file-service:8083 → MinIO   # GET/DELETE; POST /api/files через шлюз закрыт
```

## Порты

| Компонент | Порт в сети | Наружу |
| --- | --- | --- |
| gateway | 8080 | 8080 |
| contract-service | 8081 | нет |
| report-service | 8082 | нет |
| file-service | 8083 | нет |
| postgres | 5432 | 5432 (часто `DB_PORT=5433`) |
| MinIO Console | 9001 | 9001 (dev) |
| RabbitMQ Management | 15672 | 15672 (dev) |
| RabbitMQ AMQP | 5672 | нет (в override — отладка) |

## Роли сервисов

| Сервис | Роль |
| --- | --- |
| contract-service | PostgreSQL + Lab 6: асинхронное чтение CSV из file-service |
| report-service | Отчеты и публикация CSV в RabbitMQ |
| file-service | Потребитель очереди + HTTP выдача файлов из MinIO |
| gateway | Публичный вход; маршруты `/api/contracts/**`, `/api/stored-reports/**`, `/api/reports/**`, `/api/files/**` |

## Lab 6: CompletableFuture

Эндпоинты `/api/stored-reports/**` в `contract-service`:

| Метод | Что делает |
| --- | --- |
| `supplyAsync(..., reportExecutor)` | list / download / сводка из БД на пуле `report-async-*` |
| `thenApply` | разбор CSV (Commons CSV, `;`, UTF-8 с BOM) |
| `thenCompose` | после списка — скачать самый свежий файл |
| `thenCombine` | параллельно отчет из MinIO + `currentSummary` из БД |
| `allOf` + `handle` | batch parallel; сбой одного файла → `NOT_FOUND`/`ERROR` |
| `orTimeout(15s)` | таймаут → **504** |

Отдельный `ThreadPoolTaskExecutor` (`reportExecutor`: core 4, max 8, queue 50, prefix `report-async-`), чтобы не блокировать `http-nio-*` и не использовать common `ForkJoinPool`.

Проверка асинхронности: в логах contract-service на шагах list/download/parse видны имена `report-async-*`, а HTTP-вход логируется как `http-nio-8081-*`.

Health: индикатор `fileService` при недоступности file-service даёт **UNKNOWN** (не роняет liveness/readiness). Группы: liveness = `livenessState`, readiness = `readinessState,db`.

## Отказоустойчивость (Lab 6)

Остановить file-service → `GET /api/stored-reports` → **503**.  
`GET /api/contracts`, `GET /api/contracts/report` продолжают работать.

## Очередь (Lab 5)

Exchange `reports.exchange`, queue `reports.file.queue`, DLQ `reports.file.dlq`.  
Консоль RabbitMQ: http://localhost:15672 (`rvip`/`rvip`).

## Запуск

```bash
docker compose -f docker-compose.yml up --build
```

Локально:

```bash
export JAVA_HOME=$(/usr/libexec/java_home -v 17)
DB_PORT=5433 docker compose up -d db minio rabbitmq
DB_PORT=5433 FILE_SERVICE_URL=http://localhost:8083 ./gradlew :contract-service:bootRun --args='--spring.profiles.active=local'
./gradlew :file-service:bootRun --args='--spring.profiles.active=local'
CONTRACT_SERVICE_URL=http://localhost:8081 ./gradlew :report-service:bootRun --args='--spring.profiles.active=local'
./gradlew :gateway:bootRun --args='--spring.profiles.active=local'
```

```bash
./gradlew clean build
```

## Postman

Папка **Lab 6**: export → ожидание файла → `/api/stored-reports`, `/{fileName}`, `/latest`, `/batch`, негативы 404/400.

```bash
npx newman run postman/RViP-labs.postman_collection.json -e postman/RViP-labs.postman_environment.json
```
