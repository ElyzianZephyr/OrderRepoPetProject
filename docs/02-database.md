# 02. Схема БД, констрейнты и индексы

## 1. Общие правила работы с БД

*   **СУБД:** PostgreSQL 16.
*   **Управление схемой:** только через Liquibase (формат чистого SQL — `formatted sql`). Hibernate работает в режиме `ddl-auto: validate`.
*   **Идентификаторы:** `UUID` (генерируется на стороне приложения или через `gen_random_uuid()` в PostgreSQL) для `orders` и `BIGSERIAL` (автоинкремент) для `customers` — чтобы на практике освежить оба популярных подхода.
*   **Денежные суммы:** строго `NUMERIC(19, 2)` (в Java — `BigDecimal`). Использование `FLOAT` / `DOUBLE` запрещено.
*   **Даты и время:** строго `TIMESTAMPTZ` (в Java — `Instant` или `OffsetDateTime`) в таймзоне `UTC`.

---

## 2. Таблицы и констрейнты

### 2.1. Таблица `customers` (Клиенты)

Хранит базовую информацию о клиентах, создающих заказы.

| Колонка | Тип (PostgreSQL) | Ограничения (Constraints) | Описание |
|---|---|---|---|
| `id` | `BIGSERIAL` | `PRIMARY KEY` | Внутренний идентификатор клиента |
| `email` | `VARCHAR(255)` | `NOT NULL`, `UNIQUE` | Email клиента (уникальный логин) |
| `full_name` | `VARCHAR(150)` | `NOT NULL` | Имя и фамилия клиента |
| `created_at` | `TIMESTAMPTZ` | `NOT NULL`, `DEFAULT NOW()` | Дата регистрации (UTC) |

**Именованные констрейнты:**
*   `pk_customers` — первичный ключ на `id`.
*   `uq_customers_email` — уникальность `email`.

---

### 2.2. Таблица `orders` (Заказы)

Хранит заказы и их текущее состояние в жизненном цикле обработки.

| Колонка | Тип (PostgreSQL) | Ограничения (Constraints) | Описание |
|---|---|---|---|
| `id` | `UUID` | `PRIMARY KEY` | Уникальный идентификатор заказа |
| `external_id` | `VARCHAR(64)` | `NOT NULL`, `UNIQUE` | Внешний ключ идемпотентности от клиента |
| `customer_id` | `BIGINT` | `NOT NULL`, `FOREIGN KEY` | Ссылка на `customers(id)` |
| `amount` | `NUMERIC(19, 2)` | `NOT NULL`, `CHECK (amount > 0)` | Сумма заказа (строго положительная) |
| `currency` | `VARCHAR(3)` | `NOT NULL`, `CHECK (currency IN ('USD', 'EUR', 'RUB'))` | Код валюты (ISO 4217) |
| `status` | `VARCHAR(20)` | `NOT NULL`, `DEFAULT 'NEW'`, `CHECK (...)` | Текущий статус заказа |
| `created_at` | `TIMESTAMPTZ` | `NOT NULL`, `DEFAULT NOW()` | Время создания заказа (UTC) |
| `updated_at` | `TIMESTAMPTZ` | `NOT NULL`, `DEFAULT NOW()` | Время последнего обновления статуса (UTC) |

**Именованные констрейнты:**
*   `pk_orders` — первичный ключ на `id`.
*   `uq_orders_external_id` — уникальность `external_id` (защита от дублей при повторных `POST`-запросах).
*   `fk_orders_customer` — внешний ключ `customer_id REFERENCES customers(id) ON DELETE RESTRICT` (запрещаем удалять клиента, если у него есть заказы).
*   `chk_orders_amount_positive` — `CHECK (amount > 0)`.
*   `chk_orders_currency` — `CHECK (currency IN ('USD', 'EUR', 'RUB'))`.
*   `chk_orders_status` — `CHECK (status IN ('NEW', 'PAID', 'CANCELLED'))`.

---

## 3. Индексы и их обоснование

PostgreSQL автоматически создаёт B-tree индексы для `PRIMARY KEY` и `UNIQUE`, но **не создаёт** их для `FOREIGN KEY`. Поэтому дополнительные индексы объявляются явно:

| Имя индекса | Таблица и колонки | Тип | Зачем нужен |
|---|---|---|---|
| `idx_orders_customer_id` | `orders (customer_id)` | B-tree | Ускоряет `JOIN` с таблицей `customers`, выборку всех заказов конкретного клиента и проверку `ON DELETE RESTRICT` при удалении клиента. |
| `idx_orders_status_created_at` | `orders (status, created_at DESC)` | B-tree (составной) | Покрывает основной запрос списка заказов с фильтрацией по статусу и сортировкой от новых к старым (`WHERE status = 'NEW' ORDER BY created_at DESC`). |

**Почему именно такой порядок колонок в составном индексе:**
*   Первой идёт колонка равенства (`status = ?`), второй — колонка сортировки/диапазона (`created_at DESC`).
*   Если поставить `created_at` первой, фильтр по `status` не сможет эффективно сузить диапазон поиска.

---

## 4. Структура миграций Liquibase

Все миграции лежат в `src/main/resources/db/changelog/`:

```text
db/changelog/
├── db.changelog-master.yml
└── changes/
    ├── 001-create-customers-table.sql
    ├── 002-create-orders-table.sql
    └── 003-create-orders-indexes.sql
    
```
Требования к файлам миграций:

Каждый SQL-файл начинается с заголовка --liquibase formatted sql.

Каждый changeset имеет осмысленный author и id (например, --changeset dev:001-create-customers).

Для каждого changeset прописан блок --rollback (например, --rollback DROP TABLE customers;).

Запрещено редактировать уже применённые миграции (иначе сломается контрольная сумма Liquibase).

5. Чек-лист проверки (для подготовки к лайвкодингу)
После применения миграций необходимо вручную проверить в psql или DataGrip:

Попытка вставить заказ с amount = -10 или status = 'UNKNOWN' падает с ошибкой нарушения CHECK constraint.

Попытка вставить заказ с несуществующим customer_id падает с ошибкой FOREIGN KEY.

Попытка вставить два заказа с одинаковым external_id падает с ошибкой UNIQUE.

Запрос EXPLAIN ANALYZE SELECT * FROM orders WHERE status = 'NEW' ORDER BY created_at DESC LIMIT 10; использует Index Scan по idx_orders_status_created_at (проверять на таблице, заполненной хотя бы несколькими тысячами тестовых строк, иначе планировщик выберет Seq Scan).
