# Лабораторные работы №1–8. Учет договоров

Единая точка входа — **gateway** с JWT. За ним: contract / report / file, PostgreSQL, MinIO, RabbitMQ.  
Lab 7: **JWT**, **Zipkin**, **Prometheus + Grafana**, структурированные логи с `traceId` / `user`.  
Lab 8: библиотека **parallel-sort** (параллельная сортировка слиянием на `ExecutorService`) и эндпоинты сортировки договоров в contract-service.

```
client
  → gateway:8080 (JWT, X-Trace-Id, таймаут contract-service 120 с)
      → contract-service → postgres
          └─ parallel-sort (ExecutorService, потоки psort-N)
          └─ CompletableFuture → file-service → MinIO
      → report-service → contract-service
          └─ RabbitMQ → file-service → MinIO
Zipkin ← spans; Prometheus ← /actuator/prometheus; Grafana ← Prometheus
```

Модули Gradle: `common`, `observability`, `parallel-sort`, `contract-service`, `report-service`, `file-service`, `gateway`. В БД по-прежнему одна прикладная таблица `contracts`.

## Порты

| Компонент | Наружу |
| --- | --- |
| gateway | 8080 |
| postgres | 5432 / `DB_PORT` |
| MinIO Console | 9001 (dev) |
| RabbitMQ Management | 15672 (dev) |
| Zipkin | 9411 (dev) |
| Prometheus | 9090 (dev) |
| Grafana | 3000 (dev) |

Сервисы `8081–8083` снаружи **недоступны** (только docker-сеть) — граница доверия: JWT и заголовки `X-User-*` выставляет только шлюз.

## Демо-пользователи (Lab 7)

| Логин | Пароль | Роли |
| --- | --- | --- |
| `admin` | `admin123` | ADMIN, USER |
| `user` | `user123` | USER |

Пароли в конфиге — **BCrypt-хэши**. Секрет JWT: `JWT_SECRET` (≥32 байт).

### Матрица доступа

| Метод / путь | Без токена | USER | ADMIN |
| --- | --- | --- | --- |
| `POST /api/auth/login`, `GET /api/health`, Swagger | ✅ | ✅ | ✅ |
| GET `/api/contracts/**`, в том числе `/sorted`, `/sorted/demo`, `/sorted/benchmark` | 401 | ✅ | ✅ |
| GET `/api/reports/**`, `/api/files/**`, `/api/stored-reports/**` | 401 | ✅ | ✅ |
| POST/PUT/PATCH contracts, POST reports | 401 | ✅ | ✅ |
| `POST` и `DELETE /api/contracts/seed` | 401 | 403 | ✅ |
| DELETE contracts / files | 401 | 403 | ✅ |
| `/actuator/**` через шлюз | **404** | **404** | **404** |

JWT claims: `sub`, `roles`, `name` (Виктория Кудяева), `iat`, `exp`, `iss=rvip-gateway`, `jti`. Имя из токена читается в `GET /api/auth/me` (поле `name`). Ответ login: `accessToken`, `tokenType=Bearer`, `expiresIn`.

## Observability

- **Tracing:** Micrometer + OpenTelemetry → Zipkin. RestTemplate только через `RestTemplateBuilder`; RabbitMQ observation; `ContextPropagatingTaskDecorator` для `report-async-*`. Заголовок ответа **`X-Trace-Id`**.
- **Metrics:** `/actuator/prometheus` (внутри сети). Бизнес: `contracts_*`, `reports_export_*`, `files_*`, `auth_*`. Таймер сортировки: `contracts.sort.duration` с тегом `threads`.
- **Logs:** docker — JSON logstash; local — текст с `traceId`/`spanId`/`user`. Корреляция: `docker compose logs | grep <traceId>`.

### Ссылки (dev)

- Zipkin: http://localhost:9411  
- Prometheus: http://localhost:9090  
- Grafana: http://localhost:3000 (`admin`/`admin`, анонимный Viewer) — дашборд **RViP Overview**  
- Swagger: http://localhost:8080/swagger-ui.html (Authorize → Bearer)

## Запуск

```bash
cp .env.example .env   # .env в .gitignore
docker compose -f docker-compose.yml up --build
```

Локально:

```bash
export JAVA_HOME=$(/usr/libexec/java_home -v 17)
DB_PORT=5433 docker compose up -d db minio rabbitmq zipkin prometheus grafana
# ZIPKIN_ENDPOINT=http://localhost:9411/api/v2/spans
# JWT_SECRET=... bootRun всех модулей
```

При локальном `bootRun` Prometheus скрейпит хост через `host.docker.internal` (jobs `*-local` в `prometheus/prometheus.yml`). Метрики шлюза — на **management-порту 8088** (`/actuator/prometheus`); с публичного `8080` actuator отвечает **404**.

```bash
./gradlew clean build
```

## Сценарий демонстрации

1. Без токена: `GET /api/contracts` → **401**.  
2. `POST /api/auth/login` admin → токен.  
3. Создать договор → export → `stored-reports/latest`.  
4. DELETE под user → **403**; под admin → **204**.  
5. `GET /actuator/prometheus` через шлюз → **404**.  
6. Взять `X-Trace-Id` из ответа → найти трассу в Zipkin (несколько сервисов).  
7. Prometheus: `contracts_created_total`. Grafana: дашборд.  
8. `docker compose logs | grep <traceId>` — логи ≥3 сервисов.

## Lab 8. Параллельная сортировка слиянием

Библиотека `parallel-sort` (`ru.rvip.parallelsort`) без Spring.  
`ParallelMergeSort.sort(data, comparator, threads, trace)` возвращает новый список, `requestedThreads`, `effectiveThreads`, `durationNanos` и при `trace=true` раунды.

Алгоритм на примере `[3,2,6,9,2,3,5,8,2,1,11]`, T = 5:

1. Непрерывные части размера `floor(n/T)`, остаток у последней: `[3,2] | [6,9] | [2,3] | [5,8] | [2,1,11]`.
2. Раунд 1, 5 потоков — сортировка слиянием каждой части: `[2,3] | [6,9] | [2,3] | [5,8] | [1,2,11]`.
3. Дальше `ceil(g/2)` потоков сливают соседние пары; нечётная группа переходит как есть.
4. Раунд 2 (3): `[2,3,6,9] | [2,3,5,8] | [1,2,11]`.
5. Раунд 3 (2): `[2,2,3,3,5,6,8,9] | [1,2,11]`.
6. Раунд 4 (1): `[1,2,2,2,3,3,5,6,8,9,11]`.

Слияние устойчивое: при равных ключах первым берётся левый элемент. Если T больше числа элементов, `effectiveThreads = n`. Пул `psort-N` закрывается в `finally`. Время — только сортировка (`System.nanoTime`).

Память contract-service: `JAVA_TOOL_OPTIONS=-Xmx1g`.

### Эндпоинты (через шлюз)

| Метод | Путь | Кто |
| --- | --- | --- |
| GET | `/api/contracts/sorted?sortBy=&order=&threads=&limit=&status=&trace=` | любой аутентифицированный |
| GET | `/api/contracts/sorted/demo?ids=3,2,6,9,2,3,5,8,2,1,11&threads=5` | любой аутентифицированный |
| GET | `/api/contracts/sorted/benchmark?threads=1,2,4,8,16&repeat=5&sortBy=openedAt` | любой аутентифицированный |
| POST | `/api/contracts/seed?count=200000` | только ADMIN |
| DELETE | `/api/contracts/seed` | только ADMIN |

`sortBy`: `id`, `contractNumber`, `counterpartyName`, `managerName`, `status`, `openedAt`, `closedAt` (null в конце, `Comparator.nullsLast`). `threads` 1..64, `limit` 1..5000 (по умолчанию 100). `sortDurationMs` — только сортировка, три знака. Таймаут ответа маршрута contract-service на шлюзе — **120 с**.

```bash
TOKEN=$(curl -s -X POST http://localhost:8080/api/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"username":"admin","password":"admin123"}' | python3 -c 'import sys,json; print(json.load(sys.stdin)["accessToken"])')

curl -s -H "Authorization: Bearer $TOKEN" \
  "http://localhost:8080/api/contracts/sorted/demo?ids=3,2,6,9,2,3,5,8,2,1,11&threads=5"

curl -s -H "Authorization: Bearer $TOKEN" \
  "http://localhost:8080/api/contracts/sorted?sortBy=openedAt&order=asc&threads=4&limit=5"

curl -s -H "Authorization: Bearer $TOKEN" \
  "http://localhost:8080/api/contracts/sorted/benchmark?threads=1,2,4,8,16&repeat=5&sortBy=openedAt"
```

### Postman

Переимпортируйте `postman/RViP-labs.postman_collection.json`. Папка **Lab 8** (Bearer `{{accessToken}}`):

1. `POST /api/contracts/seed?count=200000` — в настройках запроса Postman поставьте Timeout **0** (без лимита): вставка может идти десятки секунд.
2. Demo с примером из задания.
3. `GET /api/contracts/sorted?...&threads={{threads}}` — Collection Runner с файлом `postman/threads.csv` (колонка `threads`: 1, 2, 4, 8, 16). В консоли печатается `sortDurationMs`. Тесты проверяют порядок и наличие времени, а не то, что время уменьшается.
4. Benchmark — таблица Visualizer (`threads` / `medianMs` / `speedupVsOneThread`).
5. Негативы: `sortBy=foo` и `threads=0` → 400, без токена → 401, seed с `userToken` → 403.
6. `DELETE /api/contracts/seed`.

### Исследование

Замеры на JVM хоста (`bootRun`, `JAVA_TOOL_OPTIONS=-Xmx1g`), `availableProcessors = 8`, физических ядер `hw.physicalcpu = 8`. Сортировка по `openedAt`, `repeat = 5`, два прогрева внутри benchmark. В `count` входят и исходные договоры лабы 1. Выборка 1 000 000 через шлюз не уложилась в таймаут маршрута 120 с, поэтому seed и benchmark для неё вызывались напрямую у contract-service (`:8081`). После замеров `DELETE /api/contracts/seed` вернул `deleted: 1000000`, повторный вызов — `deleted: 0`.

**10 017 записей** (seed 10 000 за 6272 мс). `baselineSequentialMs` (`Collections.sort`) = **5.5**.

| threads | medianMs | speedup к 1 потоку |
| --- | ---: | ---: |
| 1 | 11.904 | 1.0 |
| 2 | 4.325 | 2.752 |
| 4 | 3.277 | 3.633 |
| 8 | 2.476 | 4.808 |
| 16 | 2.678 | 4.445 |

**200 017 записей** (seed 200 000 за 7176 мс). Baseline = **118.499**.

| threads | medianMs | speedup к 1 потоку |
| --- | ---: | ---: |
| 1 | 209.695 | 1.0 |
| 2 | 145.995 | 1.436 |
| 4 | 197.927 | 1.059 |
| 8 | 231.739 | 0.905 |
| 16 | 185.12 | 1.133 |

Одиночные вызовы `GET /sorted` на тех же 200 017 (первый проход, `limit=5`), `sortDurationMs`: 1 → 552.471, 2 → 405.938, 4 → 194.919, 8 → 250.771, 16 → 207.158.

**1 000 017 записей** (seed 1 000 000 за 30758 мс, прямой вызов `:8081`). Baseline = **978.464**.

| threads | medianMs | speedup к 1 потоку |
| --- | ---: | ---: |
| 1 | 2691.678 | 1.0 |
| 2 | 2370.209 | 1.136 |
| 4 | 1463.341 | 1.839 |
| 8 | 1398.413 | 1.925 |
| 16 | 1456.202 | 1.848 |

Выводы по этим замерам:

- На 10 017 записях медиана падает до 8 потоков (ускорение 4.808) и на 16 потоках чуть растёт (2.678 мс против 2.476). `Collections.sort` (5.5 мс) быстрее параллельного алгоритма на 1–4 потоках и медленнее на 8 и 16.
- На 200 017 записях `Collections.sort` (118.499 мс) быстрее любой медианы параллельного алгоритма. Ускорение к одному потоку максимум на 2 потоках (1.436) и на 8 потоках ниже единицы (0.905). Одиночные вызовы без прогрева дали другой минимум — на 4 потоках (194.919 мс).
- На 1 000 017 записях ускорение растёт до 8 потоков (1.925, 1398 мс) и на 16 потоках снижается (1.848). Один поток параллельного алгоритма (2692 мс) заметно медленнее `Collections.sort` (978 мс). Даже лучшая параллельная медиана (1398 мс) остаётся медленнее последовательной сортировки JDK.
- На всех трёх выборках выигрыш от числа потоков перестаёт расти на 16 потоках при 8 ядрах: лишние потоки добавляют переключения, а последние раунды слияния идут в 2 и 1 поток.

## Postman

Папка **Auth** первой (логин admin/user). Коллекция с Bearer `{{accessToken}}`. Папка **Lab 7** — негативы JWT/роли/actuator. Папка **Lab 8** — сортировка, benchmark и seed.
