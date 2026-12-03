# EP6 / EP5 - Rúbrica de Kafka: dónde está cada criterio

Ruta base: `project-cloud-native-ev1-dev/`. Los comandos son un guion para la demo y se ejecutan con `docker compose up -d --build`.

## Criterios de código

| Criterio (peso) | Evidencia en el repo |
|---|---|
| Config del cliente Kafka, brokers de Compose, tópicos con particiones y réplicas (12 %) | `docker-compose.yml` (3 brokers con healthcheck + 3 Zookeeper en quórum; los servicios usan los 3 brokers como bootstrap), `spring.kafka.*` en `ms-pedidos360-orders/.../application.yaml` y `ms-pedidos360-users/.../application.yaml`, `KafkaTopicsConfig.java` |
| Productores y consumidores con DTO tipados sobre los dos tópicos (12 %) | `OrderCreatedEvent` / `OrderStatusChangedEvent` (records) en orders y su copia en users; mismo contrato JSON |
| Administrador: crear, listar, mantener tópicos (6 %) y operaciones sobre tópicos y grupos (6 %) | `ms-pedidos360-messaging-admin`: `KafkaController` + `KafkaAdminService` (listar con config, crear, **actualizar retención/cleanup, aumentar particiones**, eliminar, consumer groups con lag, **eliminar grupo y reiniciar offsets earliest/latest**, brokers); `KafkaExceptionHandler` responde 400/404/409 |
| Productores correctos con DTO y serializers (14 %) | `KafkaEventPublisher.java` (`StringSerializer`, clave `orderId`, headers `x-event-id` y `x-event-type`, `acks=all`, productor idempotente, callback `whenComplete` que registra partición/offset o el error) |
| Consumidores con `@KafkaListener` y lógica separada (14 %) | `KafkaOrderCreatedConsumer`, `KafkaOrderStatusConsumer` (solo parsean y delegan) + `OrderAnalyticsService` (negocio, idempotente por `event_id`) |
| Manejo de errores (12 %) | `KafkaConsumerErrorConfig.java` (3 reintentos y dead letter topic), `InvalidEventPayloadException` (payload inválido sin reintento), logging en los consumidores |
| Retención, cleanup policy, particiones y replicación ajustados por flujo (12 %) | `KafkaTopicsProperties` + `kafka:` en `orders/application.yaml`: creados = 7 d `delete`; estados = 30 d `compact,delete`; DLT = 30 d `delete` |
| Consumer groups para balancear carga (12 %) | `pedidos-created-group` y `pedidos-status-group`, `spring.kafka.listener.concurrency: 3` (users) |

## Demo sugerida (Kafka UI en http://localhost:8085)

1. **Arquitectura:** `docker compose ps`: 3 Zookeeper (quórum), 3 brokers, Kafka UI. Con `min.insync.replicas=2` y RF=3 se tolera la caída de 1 broker (`docker compose stop kafka-3`).
2. **Tópicos:** Kafka UI > Topics: `pedidos.creados.v1` y `pedidos.estados.v1` con 3 particiones y 3 réplicas; en Settings se ven `retention.ms` y `cleanup.policy` distintos.
3. **Flujo:** crear una orden como CLIENTE; ver el mensaje en `pedidos.creados.v1` (headers `x-event-id`); cambiar su estado como OPERADOR y ver `pedidos.estados.v1`.
4. **Tiempo real:** en `audit_entries` aparece el registro "Kafka | ..." y en `/admin/mensajeria` (pestaña Kafka) el lag vuelve a 0.
5. **Consumer groups:** Kafka UI > Consumers > cada grupo con sus 3 particiones asignadas. CLI:
   `docker exec kafka-1 kafka-consumer-groups --bootstrap-server kafka-1:29092 --describe --group pedidos-created-group`
6. **Errores:** enviar un mensaje inválido y ver que aparece en el DLT sin detener el consumo:
   `docker exec -it kafka-1 kafka-console-producer --bootstrap-server kafka-1:29092 --topic pedidos.creados.v1`
   (escribir `no-es-json` y Enter); revisar `pedidos.creados.v1.DLT` en Kafka UI.
7. **Administración:** `PUT /api/kafka/topics/pedidos.creados.v1/config` con `{"retentionMs": 259200000}` (token ADMIN) y comprobarlo en Kafka UI.
8. **Replay con consumer groups:** `docker compose stop ms-pedidos360-users`, luego `POST /api/kafka/consumer-groups/pedidos-created-group/reset-offsets` con `{"topic": "pedidos.creados.v1", "to": "earliest"}` (token ADMIN) y volver a levantar users: reprocesa los eventos y la idempotencia por `event_id` evita duplicados. Con el grupo activo la API responde 409.

## Por qué Kafka y RabbitMQ conviven

RabbitMQ entrega trabajo a un consumidor concreto, con reintentos y DLQ (notificaciones, tickets). Kafka conserva los eventos ordenados por pedido (clave `orderId`), con retención y replay, para que varios grupos de consumidores los lean de forma independiente.
