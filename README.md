# Лабораторные работы №1–4. Учет договоров

Клиент ходит только в шлюз. `report-service` к базе не подключается: список и сводку запрашивает у `contract-service` через RestTemplate. Экспорт CSV уходит в `file-service`, который кладёт файлы в MinIO. База есть только у `contract-service`.

```
client
  → gateway:8080
      → report-service:8082
          → contract-service:8081 → postgres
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
| MinIO S3 API | 9000 | нет (в override — для отладки) |
| MinIO Console | 9001 | 9001 (dev) |
| Elasticsearch | 9200 | 9200 |
| Logstash | 5000 | 5044 |
| Kibana | 5601 | 5601 |

`docker-compose.override.yml` открывает `contract-service:8081`, `file-service:8083`, MinIO `9000/9001` для отладки. Запуск, при котором снаружи видны шлюз, PostgreSQL и консоль MinIO:

```bash
docker compose -f docker-compose.yml up --build
```

## Роли сервисов

| Сервис | Роль |
| --- | --- |
| contract-service | Единственный доступ к PostgreSQL. CRUD и внутренний поиск для отчета |
| report-service | Отчет и экспорт CSV. Ходит в contract-service и file-service через RestTemplate. Снаружи недоступен |
| file-service | Хранение CSV в MinIO. Снаружи недоступен |
| gateway | Публичный вход. Закрывает `/api/contracts/search` и `POST /api/files` |
| MinIO | Готовое S3-хранилище отчетов (бакет `reports`) |

## Маршруты шлюза

| Путь | Куда |
| --- | --- |
| `/api/contracts/**` | contract-service |
| `GET /api/contracts/search` | 404, путь внутренний |
| `/api/reports/**` | report-service |
| `GET/DELETE /api/files/**` | file-service |
| `POST /api/files` | 404, загрузка только из report-service |
| `GET /api/health` | статус шлюза, contract/report/file |

Swagger: http://localhost:8080/swagger-ui.html

## CSV-экспорт

`POST /api/reports/contracts/export` — те же фильтры, что у списка (`status`, `managerName`, `openedFrom`, `openedTo`), без пагинации.

Формат файла:

- UTF-8 с BOM
- разделитель `;`
- заголовок: `Номер договора;Контрагент;Менеджер;Статус;Дата открытия;Дата закрытия;Срок (дней)`
- имя: `report-contracts-yyyyMMdd-HHmmss.csv`

Ответ `201`: `{ fileName, size, rowsCount, downloadUrl }`. Скачивание: `GET /api/files/{fileName}`.

## MinIO Console

http://localhost:9001 — логин/пароль из `.env.example` (`MINIO_ROOT_USER` / `MINIO_ROOT_PASSWORD`, по умолчанию `minioadmin` / `minioadmin`). Бакет `reports`.

Если `docker pull minio/minio` недоступен (Docker Hub denied), можно подставить совместимый образ:

```bash
docker pull elestio/minio:latest
docker tag elestio/minio:latest minio/minio:latest
```

или `MINIO_IMAGE=elestio/minio:latest docker compose ...`.

## ELK (логи в Kibana)

```bash
docker compose -f docker-compose.elk.yml up -d
```

Kibana: http://localhost:5601 · data view `rvip-logs-*` · Discover.

## Запуск в Docker

```bash
docker compose -f docker-compose.yml up --build
```

Остановить, не удаляя данные:

```bash
docker compose -f docker-compose.yml down
```

Отладка с прямым доступом к сервисам:

```bash
docker compose up --build
```

## Локальный запуск

Нужен JDK 17.

```bash
export JAVA_HOME=$(/usr/libexec/java_home -v 17)
DB_PORT=5433 docker compose -f docker-compose.yml up -d db minio
```

Дальше в четырёх терминалах:

```bash
DB_PORT=5433 ./gradlew :contract-service:bootRun --args='--spring.profiles.active=local'
./gradlew :file-service:bootRun --args='--spring.profiles.active=local'
CONTRACT_SERVICE_URL=http://localhost:8081 FILE_SERVICE_URL=http://localhost:8083 ./gradlew :report-service:bootRun --args='--spring.profiles.active=local'
./gradlew :gateway:bootRun --args='--spring.profiles.active=local'
```

Сборка:

```bash
./gradlew clean build
```

## API

Договоры `/api/contracts`, отчеты `/api/reports` — как в лабах 1–3, плюс:

- `POST /api/reports/contracts/export` — CSV в MinIO
- `GET /api/files`, `GET /api/files/{fileName}`, `DELETE /api/files/{fileName}`

Ошибки: `timestamp`, `status`, `error`, `message`, `path`. У валидации есть `fields`.

## Проверка отказоустойчивости

Сервис договоров:

```bash
docker stop rvip-contract-service
curl -s -D - http://localhost:8080/api/reports/contracts
docker start rvip-contract-service
```

Сервис файлов (остальные API отчетов работают, export — 503):

```bash
docker stop rvip-file-service
curl -s -D - -X POST http://localhost:8080/api/reports/contracts/export
curl -s http://localhost:8080/api/reports/contracts/summary
docker start rvip-file-service
```

## Postman

Импортируйте `postman/RViP-labs.postman_collection.json` и `postman/RViP-labs.postman_environment.json`. Окружение `RViP labs` (`baseUrl` = http://localhost:8080).

Collection Runner: папки 01–07, Lab 3, Lab 4. Lab 4: создать договор → export → список/скачивание CSV → export CLOSED → негативы 404 и блок POST `/api/files` → DELETE.

```bash
npx newman run postman/RViP-labs.postman_collection.json -e postman/RViP-labs.postman_environment.json
```
