# 03. Спецификация REST API

## 1. Общие правила API

*   **Базовый префикс:** `/api/v1`
*   **Формат данных:** `application/json` (UTF-8) для всех запросов и ответов.
*   **Разделение слоёв:** контроллеры принимают и возвращают строго **DTO** (`record` в Java 21). Возвращать JPA-сущности (`Entity`) напрямую из контроллеров запрещено.
*   **Даты и время:** формат ISO-8601 в `UTC` (например, `"2026-12-03T15:30:00Z"`).
*   **Денежные суммы:** передаются как JSON-число с точностью до 2 знаков после запятой (в Java — `BigDecimal`).

---

## 2. Эндпоинты клиентов (`CustomerController`)

### 2.1. Создание клиента
`POST /api/v1/customers`

**Запрос (`CreateCustomerRequest`):**
```json
{
  "email": "ivan.petrov@example.com",
  "fullName": "Ivan Petrov"
}
````

**Ответ (`201 Created` — `CustomerResponse`):**

JSON

```
{
  "id": 1,
  "email": "ivan.petrov@example.com",
  "fullName": "Ivan Petrov",
  "createdAt": "2026-12-03T15:30:00Z"
}
```

_Заголовок `Location`: `/api/v1/customers/1`_

### 2.2. Получение клиента по ID

`GET /api/v1/customers/{id}`

**Ответ (`200 OK` — `CustomerResponse`):**

JSON

```
{
  "id": 1,
  "email": "ivan.petrov@example.com",
  "fullName": "Ivan Petrov",
  "createdAt": "2026-12-03T15:30:00Z"
}
```

## 3. Эндпоинты заказов (`OrderController`)

### 3.1. Создание заказа

`POST /api/v1/orders`

Создаёт заказ со статусом `NEW`. Поле `externalId` используется для защиты от дублирования при повторных запросах.

**Запрос (`CreateOrderRequest`):**

JSON

```
{
  "externalId": "ext-order-2026-0001",
  "customerId": 1,
  "amount": 149.99,
  "currency": "USD"
}
```

**Ответ (`201 Created` — `OrderResponse`):**

JSON

```
{
  "id": "550e8400-e29b-41d4-a716-446655440000",
  "externalId": "ext-order-2026-0001",
  "customerId": 1,
  "amount": 149.99,
  "currency": "USD",
  "status": "NEW",
  "createdAt": "2026-12-03T15:35:00Z",
  "updatedAt": "2026-12-03T15:35:00Z"
}
```

_Заголовок `Location`: `/api/v1/orders/550e8400-e29b-41d4-a716-446655440000`_

### 3.2. Получение заказа по ID

`GET /api/v1/orders/{id}`

Параметр `{id}` — валидный `UUID`.

**Ответ (`200 OK` — `OrderResponse`):**

JSON

```
{
  "id": "550e8400-e29b-41d4-a716-446655440000",
  "externalId": "ext-order-2026-0001",
  "customerId": 1,
  "amount": 149.99,
  "currency": "USD",
  "status": "NEW",
  "createdAt": "2026-12-03T15:35:00Z",
  "updatedAt": "2026-12-03T15:35:00Z"
}
```

### 3.3. Поиск заказов с фильтрацией и пагинацией

`GET /api/v1/orders?status=NEW&customerId=1&page=0&size=20`

**Query-параметры:**

- `status` (опционально) — фильтр по статусу (`NEW`, `PAID`, `CANCELLED`). Задействует индекс `idx_orders_status_created_at`.

- `customerId` (опционально) — фильтр по ID клиента. Задействует индекс `idx_orders_customer_id`.

- `page` (опционально, по умолчанию `0`) — номер страницы (с 0).

- `size` (опционально, по умолчанию `20`, максимум `100`) — размер страницы.

- **Сортировка по умолчанию:** `createdAt DESC` (сначала новые).


**Ответ (`200 OK` — `PageResponse<OrderResponse>`):**

JSON

```
{
  "content": [
    {
      "id": "550e8400-e29b-41d4-a716-446655440000",
      "externalId": "ext-order-2026-0001",
      "customerId": 1,
      "amount": 149.99,
      "currency": "USD",
      "status": "NEW",
      "createdAt": "2026-12-03T15:35:00Z",
      "updatedAt": "2026-12-03T15:35:00Z"
    }
  ],
  "page": 0,
  "size": 20,
  "totalElements": 1,
  "totalPages": 1
}
```

## 4. Правила валидации входящих DTO

Валидация выполняется через `jakarta.validation` (`@Valid` на параметре контроллера).

|**DTO**|**Поле**|**Аннотации валидации**|
|---|---|---|
|`CreateCustomerRequest`|`email`|`@NotBlank`, `@Email`, `@Size(max = 255)`|
|`CreateCustomerRequest`|`fullName`|`@NotBlank`, `@Size(min = 2, max = 150)`|
|`CreateOrderRequest`|`externalId`|`@NotBlank`, `@Size(max = 64)`|
|`CreateOrderRequest`|`customerId`|`@NotNull`, `@Positive`|
|`CreateOrderRequest`|`amount`|`@NotNull`, `@DecimalMin(value = "0.01")`, `@Digits(integer = 17, fraction = 2)`|
|`CreateOrderRequest`|`currency`|`@NotNull` (Java `enum Currency { USD, EUR, RUB }`)|

## 5. Обработка ошибок и HTTP-статусы

Все исключения перехватываются централизованно в `GlobalExceptionHandler` (`@RestControllerAdvice`). Ответ возвращается в стандарте **RFC 7807 (`ProblemDetail`)**, встроенном в Spring.

### Таблица HTTP-статусов

|**Статус**|**Когда возвращается**|
|---|---|
|`200 OK`|Успешный `GET`-запрос|
|`201 Created`|Успешное создание клиента или заказа (`POST`)|
|`400 Bad Request`|Ошибка валидации DTO, невалидный UUID в пути, неизвестное значение enum `currency` или `status`|
|`404 Not Found`|Клиент или заказ с указанным ID не найден|
|`409 Conflict`|Нарушение уникальности (`email` клиента уже занят или заказ с таким `externalId` уже существует)|
|`500 Internal Server Error`|Непредвиденная ошибка сервера (без утечки stack trace наружу)|

### Пример ответа при ошибке валидации (`400 Bad Request`)

JSON

```
{
  "type": "about:blank",
  "title": "Validation Failed",
  "status": 400,
  "detail": "One or more fields have invalid values",
  "instance": "/api/v1/orders",
  "errors": {
    "amount": "must be greater than or equal to 0.01",
    "externalId": "must not be blank"
  }
}
```

### Пример ответа при конфликте (`409 Conflict`)

JSON

```
{
  "type": "about:blank",
  "title": "Resource Conflict",
  "status": 409,
  "detail": "Order with externalId 'ext-order-2026-0001' already exists",
  "instance": "/api/v1/orders"
}
```

## 6. Чек-лист проверки (для подготовки к лайвкодингу)

1. Отправка `POST /api/v1/orders` с `amount: -5` возвращает `400 Bad Request` со списком невалидных полей, не доходя до БД.

2. Повторная отправка `POST /api/v1/orders` с тем же `externalId` возвращает `409 Conflict` (перехват `DataIntegrityViolationException` или предварительная проверка).

3. Запрос `GET /api/v1/orders/{несуществующий_uuid}` возвращает `404 Not Found`, а не `500`.

4. При вызове `GET /api/v1/orders?status=NEW` в логах Hibernate выполняется ровно **1 SQL-запрос** на выборку страницы (плюс `COUNT` для пагинации) — без проблемы `N+1` при обращении к `customer_id`.
