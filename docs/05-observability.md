# 05. Метрики и мониторинг

## 1. Общие принципы и настройка Actuator

Наблюдаемость строится на связке **Spring Boot Actuator + Micrometer + Prometheus**.

**Требования к конфигурации (`application.yml`):**
*   Открыть только необходимые эндпоинты: `management.endpoints.web.exposure.include: health,info,prometheus`.
*   Добавить общий тег приложения (`management.metrics.tags.application: order-service`), чтобы отличать метрики этого сервиса в Prometheus.
*   Эндпоинт сбора метрик: `GET http://localhost:8080/actuator/prometheus`.
*   Для проверки готовности сервиса: `GET http://localhost:8080/actuator/health` (с включёнными проверками БД и диска).

---

## 2. Стандартные метрики «из коробки»

Подключение `micrometer-registry-prometheus` автоматически экспортирует базовые технические метрики. Их нужно знать и уметь находить на лайвкодинге:

| Категория | Примеры метрик в Prometheus | Что показывают |
|---|---|---|
| **HTTP (Spring MVC)** | `http_server_requests_seconds_count`<br>`http_server_requests_seconds_sum` | Количество запросов, коды ответов (`status`), URI и время ответа |
| **Пул БД (HikariCP)** | `hikaricp_connections_active`<br>`hikaricp_connections_pending` | Загруженность пула соединений к PostgreSQL (помогает найти утечки коннектов) |
| **JVM** | `jvm_memory_used_bytes`<br>`jvm_gc_pause_seconds_count` | Потребление памяти (Heap / Non-Heap) и паузы сборщика мусора |
| **Kafka Consumer** | `kafka_consumer_fetch_manager_records_lag` | Отставание консьюмера (lag) от конца партиции |

---

## 3. Кастомные бизнес-метрики

Регистрируются через `MeterRegistry` (в отдельном компоненте `OrderMetrics` или напрямую в сервисах/консьюмере).

| Имя метрики (Micrometer) | Имя в Prometheus | Тип | Теги (Labels) | Когда фиксируется |
|---|---|---|---|---|
| `orders.created` | `orders_created_total` | `Counter` | `currency` (`USD`, `EUR`, `RUB`) | При успешном сохранении нового заказа через `POST /api/v1/orders` |
| `payment.events.processed` | `payment_events_processed_total` | `Counter` | `outcome` (`paid`, `cancelled`, `duplicate`, `error`) | По итогам обработки каждого сообщения в `Kafka Consumer` |
| `payment.events.processing.duration` | `payment_events_processing_duration_seconds` | `Timer` | `outcome` (`success`, `error`) | Замер полного времени обработки одного сообщения из `payment-events` (включая транзакцию БД) |

### Важное правило по тегам (High Cardinality)
**Запрещено** передавать в теги (labels) значения с высокой кардинальностью — `orderId`, `customerId`, `externalId`, `email`.
*   *Почему:* каждая уникальная комбинация тегов создаёт отдельный временной ряд (time series) в памяти приложения и Prometheus. Передача `orderId` быстро приведёт к `OutOfMemoryError`.
*   *Правильно:* использовать только ограниченные перечисления (`currency`, `status`, `outcome`).

---

## 4. Конфигурация Prometheus

Для локального сбора метрик на 5-м этапе в `docker-compose.yml` добавляется контейнер `prometheus` с файлом конфигурации `prometheus.yml`:

**Основные параметры `prometheus.yml`:**
*   `scrape_interval: 5s` (для локальной разработки, чтобы метрики обновлялись быстро).
*   `targets`: `['host.docker.internal:8080']` (если приложение запущено локально из IDE, а Prometheus — в Docker).
*   `metrics_path: '/actuator/prometheus'`.
*   Веб-интерфейс Prometheus доступен по адресу `http://localhost:9090`.

---

## 5. Чек-лист проверки (для подготовки к лайвкодингу)

1.  **Проверка экспорта:** открыть `http://localhost:8080/actuator/prometheus` и убедиться, что эндпоинт отдаёт текстовый формат Prometheus (`200 OK`).
2.  **Проверка `Counter`:** создать 2 заказа в `USD` и 1 в `EUR` -> найти в выводе `/actuator/prometheus` строки `orders_created_total{application="order-service",currency="USD"} 2.0` и `...currency="EUR"} 1.0`.
3.  **Проверка `Timer`:** отправить событие оплаты через Kafka UI -> убедиться, что появились метрики `payment_events_processing_duration_seconds_count`, `..._sum` и `..._max`.
4.  **Проверка Prometheus UI:** открыть `http://localhost:9090/targets` и убедиться, что таргет `order-service` в статусе `UP`.
5.  **Базовые PromQL-запросы в Prometheus:**
    *   Скорость создания заказов в секунду за последнюю минуту: `rate(orders_created_total[1m])`
    *   Среднее время обработки события в Kafka: `rate(payment_events_processing_duration_seconds_sum[5m]) / rate(payment_events_processing_duration_seconds_count[5m])`
