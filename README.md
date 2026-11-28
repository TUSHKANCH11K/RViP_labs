# Лабораторные работы №1–5. Учет договоров

Клиент ходит только в шлюз. `report-service` получает данные у `contract-service` по RestTemplate, строит CSV и публикует сообщение в RabbitMQ. `file-service` читает очередь и сохраняет файл в MinIO.

```
client
  → gateway:8080
      → report-service:8082
          → contract-service:8081 → postgres
          → RabbitMQ (reports.exchange / reports.file.queue)
                → file-service:8083 → MinIO
      → contract-service:8081 → postgres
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
| MinIO S3 API | 9000 | нет (в override — отладка) |
| MinIO Console | 9001 | 9001 (dev) |
| RabbitMQ AMQP | 5672 | нет (в override — отладка) |
| RabbitMQ Management | 15672 | 15672 (dev) |

## Роли сервисов

| Сервис | Роль |
| --- | --- |
| contract-service | Единственный доступ к PostgreSQL |
| report-service | Отчеты и асинхронный export CSV в очередь. Снаружи недоступен |
| file-service | Потребитель очереди + HTTP выдача файлов из MinIO. Снаружи недоступен |
| gateway | Публичный вход; закрывает `/api/contracts/search` и `POST /api/files` |
| MinIO | S3-хранилище отчетов (бакет `reports`) |
| RabbitMQ | Очередь сообщений между report-service и file-service |

## Маршруты шлюза

| Путь | Куда |
| --- | --- |
| `/api/contracts/**` | contract-service |
| `GET /api/contracts/search` | 404 |
| `/api/reports/**` | report-service |
| `GET/DELETE /api/files/**` | file-service |
| `POST /api/files` | 404 |
| `GET /api/health` | gateway + contract/report/file + rabbitmq |

## Очередь и сообщение

Топлогия:

- Exchange `reports.exchange` (direct, durable), routing key `reports.file`
- Queue `reports.file.queue` (durable) → DLX `reports.dlx`
- DLQ `reports.file.dlq`

Сообщение `ReportFileMessage` (common): `messageId`, `fileName`, `contentType`, `content` (CSV UTF-8 с BOM), `rowsCount`, `createdAt`.

`POST /api/reports/contracts/export` → **202** `{ messageId, fileName, rowsCount, status: "QUEUED", downloadUrl }`. Файл появляется в MinIO после обработки listener’ом.

## Консоли (dev)

- MinIO: http://localhost:9001 (`minioadmin` / `minioadmin`)
- RabbitMQ: http://localhost:15672 (`rvip` / `rvip` из `.env`) — очереди `reports.file.queue`, `reports.file.dlq`

Если `docker pull minio/minio` недоступен:

```bash
docker pull elestio/minio:latest && docker tag elestio/minio:latest minio/minio:latest
```

## ELK

```bash
docker compose -f docker-compose.elk.yml up -d
```

Kibana: http://localhost:5601 · data view `rvip-logs-*`.

## Запуск

Docker (только шлюз + консоли):

```bash
docker compose -f docker-compose.yml up --build
```

Локально:

```bash
export JAVA_HOME=$(/usr/libexec/java_home -v 17)
DB_PORT=5433 docker compose -f docker-compose.yml up -d db minio rabbitmq
# при необходимости: docker compose ... up -d minio с override для :9000

DB_PORT=5433 ./gradlew :contract-service:bootRun --args='--spring.profiles.active=local'
./gradlew :file-service:bootRun --args='--spring.profiles.active=local'
CONTRACT_SERVICE_URL=http://localhost:8081 ./gradlew :report-service:bootRun --args='--spring.profiles.active=local'
./gradlew :gateway:bootRun --args='--spring.profiles.active=local'
```

```bash
./gradlew clean build
```

## Отказоустойчивость

Остановить file-service → export всё равно 202, сообщение копится в `reports.file.queue` → старт file-service → файл в MinIO.

Остановить rabbitmq → export возвращает **503** «Очередь RabbitMQ недоступна».

Невалидное сообщение (пустой content/fileName) уходит в `reports.file.dlq` без повторов.

## Postman

Папки Lab 4/5: export ожидает **202 QUEUED**, затем ожидание появления файла через `GET /api/files/{{fileName}}` с повторами.

```bash
npx newman run postman/RViP-labs.postman_collection.json -e postman/RViP-labs.postman_environment.json
```
