# CLAUDE.md — Guía para agentes de IA

Proyecto: **Pedidos360**, e-commerce de supermercado con microservicios.
Este documento es la fuente de verdad para que un agente genere código compatible
sin adivinar versiones, comandos, rutas ni convenciones.

---

## 0. Reglas de oro

1. **Idioma**: documentación, comentarios y textos de UI en español. Identificadores
   de código (clases, métodos, variables) en inglés, como en el código existente.
2. **No inventar**: si algo no está en este documento, verifícalo en el repositorio
   antes de usarlo. No agregues dependencias, scripts ni versiones “a ojo”.
3. **El frontend solo habla con el BFF** (`http://localhost:8080`). Nunca llames
   directamente a `:8081`, `:8082`, `:8083` ni `:8084` desde el navegador.
4. **No cambiar el stack sin pedido explícito**: React (no Angular), Context API
   (no Redux/Zustand), CSS global (no Tailwind/CSS Modules), Maven (no Gradle).
5. **No commitear**: `.env`, `target/`, `node_modules/`, `dist/`, credenciales ni
   secretos. El `.gitignore` raíz ya los excluye.
6. **Antes de decir “listo”**: ejecuta `npm run build` en `FRONTEND/` y/o
   `mvn test` / `mvn clean package` en el microservicio tocado.
7. **Mensajería**: conserva la publicación `AFTER_COMMIT`, el ACK manual, la
   idempotencia por `eventId` y el manejo de DLQ/DLT. No hardcodees nombres de
   colas, exchanges, tópicos ni grupos: viven en `application.yaml`.
8. **No expongas secretos**: `JWT_SECRET`, `DB_PASSWORD`, `AZURE_CLIENT_SECRET`,
   `RABBITMQ_PASSWORD` y similares solo se leen de variables de entorno.

---

## 1. Declaración del stack técnico

### Backend

| Área | Tecnología | Versión |
|---|---|---|
| Lenguaje | Java (Eclipse Temurin) | **21** |
| Framework | Spring Boot | **4.1.1** |
| Build | Maven (wrapper por servicio) | **3.9** |
| Web | Spring Web MVC (`spring-boot-starter-webmvc`) | gestionada por Boot |
| Persistencia | Spring Data JPA + Hibernate | gestionada por Boot |
| Base de datos | PostgreSQL | **16** (`postgres:16-alpine`) |
| Seguridad | Spring Security + OAuth2 Client | gestionada por Boot |
| JWT | jjwt (`jjwt-api`, `jjwt-impl`, `jjwt-jackson`) | **0.12.5** |
| RabbitMQ | Spring AMQP | gestionada por Boot |
| Kafka | Spring Kafka (cliente Kafka **4.2.1**) | gestionada por Boot |
| Utilidades | Lombok, spring-dotenv | Lombok por Boot; dotenv **4.0.0** |
| JSON | **Jackson 3** (`tools.jackson.databind.ObjectMapper`) | gestionada por Boot |

> **Importante (Spring Boot 4):** el JSON de la aplicación se arma con
> `tools.jackson.databind.ObjectMapper` (Jackson 3), no con
> `com.fasterxml.jackson` (Jackson 2). `jjwt-jackson` puede traer Jackson 2 como
> dependencia transitiva para el JWT; no lo uses para DTOs, eventos ni respuestas
> REST. Usa `spring-boot-starter-webmvc`, igual que los `pom.xml` existentes.

### Frontend

| Área | Tecnología | Versión |
|---|---|---|
| Librería UI | React + React DOM | **18.3.1** |
| Routing | react-router-dom | **6.28.0** |
| HTTP | axios | **1.7.9** |
| Lenguaje | TypeScript | **5.7.2** |
| Bundler/dev server | Vite | **6.0.7** |
| Plugin React | @vitejs/plugin-react | **4.3.4** |
| Runtime | Node.js | **22+** (`node:22-alpine` en Docker) |
| Gestor de paquetes | npm (con `package-lock.json`) | el incluido con Node 22 |

- Configuración TypeScript **estricta**: `strict`, `noUnusedLocals`,
  `noUnusedParameters`, `noFallthroughCasesInSwitch`.
- No hay framework de componentes visuales, ni Tailwind, ni CSS Modules: los
  estilos globales viven en `FRONTEND/src/styles.css`.
- No hay script de lint ni de test en `package.json`. **No inventes**
  `npm run lint` ni `npm test`.
- En Docker Compose el frontend corre con Vite dev (`npm run dev`), no con
  Nginx. `FRONTEND/nginx.conf` es para el build estático/despliegue en AWS.

### Infraestructura

| Componente | Imagen / versión | Rol |
|---|---|---|
| PostgreSQL | `postgres:16-alpine` | Una base por servicio: `users_db`, `catalog_db`, `orders_db` |
| RabbitMQ | `rabbitmq:3.13-management-alpine` | Cluster de 2 nodos (EP3) |
| Zookeeper | `confluentinc/cp-zookeeper:7.6.1` | 3 nodos para Kafka |
| Kafka | `confluentinc/cp-kafka:7.6.1` | Cluster de 3 brokers (EP5) |
| Kafka UI | `provectuslabs/kafka-ui:v0.7.2` | Consola web de Kafka |
| Docker Compose | Compose v2 | Orquesta **16 contenedores** |

### Puertos y URLs locales

| Servicio | URL / puerto |
|---|---|
| Frontend (Vite dev) | http://localhost:4200 |
| BFF (único punto de entrada API) | http://localhost:8080 |
| Catálogo | http://localhost:8081 (interno; vía BFF `/api/catalog`) |
| Órdenes | http://localhost:8082 (interno; vía BFF `/api/orders`) |
| Usuarios / OAuth2 | http://localhost:8083 (interno; vía BFF `/api/users` y `/oauth2`) |
| Admin de mensajería (Rabbit + Kafka) | http://localhost:8084 (interno; vía BFF `/api/messaging` y `/api/kafka`) |
| Kafka UI | http://localhost:8085 |
| RabbitMQ node1 (AMQP / consola) | `5672` / http://localhost:15672 |
| RabbitMQ node2 (AMQP / consola) | `5673` / http://localhost:15673 |
| Kafka brokers (host) | `9092`, `9093`, `9094` |
| PostgreSQL | **no publicado al host**; usar `docker compose exec db psql ...` |

### Requisitos de ejecución

- **Docker Desktop** con Compose v2. Recomendado: 8 GB de RAM o más (16 contenedores).
- **Java 21 + Maven 3.9** solo si ejecutas microservicios sin Docker.
- **Node.js 22+ + npm** para el frontend.
- Archivo `.env` en la raíz, copiado de `.env.example`. Variables mínimas:
  `JWT_SECRET`, `AZURE_CLIENT_ID`, `AZURE_CLIENT_SECRET`, `AZURE_TENANT_ID`,
  `DB_PASSWORD`. Opcionales: Google OAuth, `SPA_BASE_URL`, credenciales de RabbitMQ.
- El `.env` **no se versiona**.

---

## 2. Mapa de estructura de archivos

```text
project-cloud-native-ev1-dev/
├── FRONTEND/                        # SPA React 18 + Vite + TypeScript
│   ├── src/
│   │   ├── api/                     # client.ts (axios + JWT) y módulos por dominio
│   │   ├── auth/                    # AuthContext: token en localStorage, perfil, logout
│   │   ├── cart/                    # CartContext: carrito en memoria (useState)
│   │   ├── components/              # Layout y UI compartida
│   │   ├── pages/                   # Páginas públicas y de cliente
│   │   │   └── admin/               # Dashboard, productos, órdenes, usuarios, mensajería
│   │   ├── routes/                  # AuthGuards: Protected/Operation/Admin
│   │   ├── utils/                   # Helpers (p. ej. orderStatus)
│   │   ├── App.tsx                  # Definición de rutas
│   │   ├── main.tsx                 # Bootstrap de React
│   │   └── styles.css               # Estilos globales
│   ├── vite.config.ts               # Proxy /api y /oauth2 hacia el BFF
│   ├── tsconfig.json                # TypeScript estricto
│   ├── Dockerfile                   # node:22-alpine, npm run dev
│   └── nginx.conf                   # Config para build estático (AWS)
│
├── ms-pedidos360-bff/               # BFF :8080 — JWT, roles, CORS y proxy
│   └── src/main/java/com/pedidos360/bff/
│       ├── config/                  # ProxyForwardFilter, RestClient, CORS
│       └── security/                # JwtService (validación del token)
│
├── ms-pedidos360-users/             # Usuarios, OAuth2 y emisión de JWT :8083
│   └── src/main/java/com/pedidos360/users/
│       ├── config/                  # SecurityConfig, OAuth2 handlers, topología, Kafka
│       ├── controller/              # /api/users, /api/auth
│       ├── dto/                     # DTOs de entrada/salida
│       ├── exception/               # Manejo global de errores
│       ├── messaging/               # Consumidores RabbitMQ y Kafka + eventos
│       ├── model/                   # User, Role, AuditEntry
│       ├── repository/              # Spring Data JPA
│       ├── security/                # JwtService, JwtAuthenticationFilter
│       └── service/                 # Lógica de usuarios y analítica
│
├── ms-pedidos360-catalog/           # Catálogo y stock :8081
│   └── src/main/java/com/pedidos360/catalog/
│       ├── controller/              # /api/catalog/products, /categories
│       ├── exception/               # GlobalExceptionHandler
│       ├── model/                   # Product, Category
│       ├── repository/              # ProductRepository, CategoryRepository
│       └── service/                 # ProductService, CategoryService
│
├── ms-pedidos360-orders/            # Órdenes :8082 + eventos Rabbit/Kafka
│   └── src/main/java/com/pedidos360/orders/
│       ├── config/                  # Topología Rabbit, tópicos Kafka, RestClient
│       ├── controller/              # /api/orders
│       ├── dto/                     # CreateOrderRequest, StatusUpdateRequest (records)
│       ├── event/                   # Eventos de dominio
│       ├── exception/               # GlobalExceptionHandler
│       ├── messaging/               # Publicadores/consumidores Rabbit y Kafka
│       ├── model/                   # Order, OrderItem, OrderStatus, OrderTicket
│       ├── repository/              # OrderRepository, OrderTicketRepository
│       └── service/                 # OrderService, TicketService
│
├── ms-pedidos360-messaging-admin/   # Administración Rabbit/Kafka :8084
│   └── src/main/java/com/pedidos360/messagingadmin/
│       ├── config/                  # KafkaAdminConfig, RabbitManagementConfig
│       ├── controller/              # /api/kafka/**, /api/messaging/**
│       ├── dto/                     # MessagingDtos
│       └── service/                 # KafkaAdminService, RabbitManagementService
│
├── docker/
│   ├── postgres/init.sql            # Crea catalog_db y orders_db al primer arranque
│   └── rabbitmq/rabbitmq.conf       # Configuración del cluster
│
├── docs/                            # EP3-MENSAJERIA.md, EP5-KAFKA.md, DEPLOY_AWS.md, EP6...
├── aws/                             # api-gateway.yaml, userdata-backend.sh, genjwt.js
├── postman/                         # Colecciones/entorno de Postman
├── docker-compose.yml               # 16 servicios, redes, volúmenes y salud
├── .env.example                     # Plantilla de variables (sin secretos reales)
├── .gitignore                       # .env, target/, node_modules/, dist/
├── README.md                        # Arquitectura, rutas y despliegue
└── COMANDOS_LOCAL.md                # Atajos de operación local
```

### Anatomía de un microservicio Spring

```text
src/main/java/com/pedidos360/<servicio>/
├── config/        # @Configuration, @ConfigurationProperties, topología, seguridad
├── controller/    # Endpoints REST delgados
├── dto/           # records de request/response
├── event/         # Eventos de dominio (solo orders)
├── exception/     # Excepciones propias + @RestControllerAdvice
├── messaging/     # @RabbitListener, @KafkaListener, publicadores
├── model/         # Entidades JPA y enums
├── repository/    # Interfaces Spring Data JPA
├── security/      # JWT (users y bff)
└── service/       # Lógica de negocio y transacciones

src/main/resources/application.yaml   # Configuración; secretos por variables de entorno
src/test/java/...                     # Tests (cobertura mínima actual)
```

---

## 3. Convenciones de código

### 3.1 Backend (Java / Spring Boot)

- **Paquete base**: `com.pedidos360.<servicio>` (por ejemplo
  `com.pedidos360.orders`). Un paquete por capa, no por feature.
- **Inyección de dependencias**: constructor con
  `@RequiredArgsConstructor` de Lombok y campos `private final`. **No** uses
  `@Autowired` en campos.
- **DTOs**: `record` de Java cuando sea posible, con validaciones
  `jakarta.validation` (`@NotNull`, `@Min`, etc.). Ejemplo:
  `CreateOrderRequest` y su record anidado `ItemLine`.
- **Controladores delgados**: reciben, validan y delegan en el servicio. Usan
  `ResponseEntity` cuando el status no es 200 (por ejemplo `201` al crear).
- **Servicios**: concentran la lógica y las transacciones (`@Transactional`).
  Las reglas de negocio se validan ahí, no en el controlador.
- **Errores**: excepción propia (`ResourceNotFoundException`) +
  `@RestControllerAdvice` (`GlobalExceptionHandler`). El cuerpo de error es
  `{"error": "mensaje"}` o un mapa `campo -> mensaje` para validaciones.
  Códigos esperados: `400` validación/estado inválido, `404` no encontrado,
  `409` conflicto cuando corresponda.
- **Persistencia**: entidades JPA con Lombok (`@Builder`, getters/setters).
  `ddl-auto: update` en este laboratorio. Una base por servicio; no consultes
  la base de otro microservicio.
- **Logs**: SLF4J (`LoggerFactory.getLogger(...)`), mensajes en español.
  Nunca loguees secretos ni tokens completos.
- **Imports**: java estándar, luego terceros, luego clases del proyecto. Evita
  wildcards salvo en anotaciones cuando el archivo ya lo hace.
- **Formato**: 4 espacios, llaves en la misma línea, punto y coma.
- **Spring Boot 4 / Jackson 3**: usa `tools.jackson.databind.ObjectMapper` para
  DTOs, eventos y respuestas. No agregues `com.fasterxml.jackson` ni
  serializadores JSON de Jackson 2 en código de negocio.
- **Nota de deuda técnica**: `ms-pedidos360-users/pom.xml` declara
  `mysql-connector-j` por herencia, pero la base real es PostgreSQL. No agregues
  configuración MySQL ni lo uses como referencia.

### 3.2 Frontend (React / TypeScript)

- **Componentes**: funciones + hooks. No class components.
- **Archivos**:
  - Componentes, páginas y contextos: `PascalCase.tsx`
    (`AdminMessagingPage.tsx`, `AuthContext.tsx`).
  - Módulos de API, utilidades y estilos: `camelCase.ts` / `kebab-case.css`
    (`client.ts`, `orderStatus.ts`, `styles.css`).
- **HTTP**: todo pasa por `src/api/*.ts` y por la instancia compartida `api` de
  `src/api/client.ts`. No uses `fetch` suelto en componentes.
  - El interceptor agrega `Authorization: Bearer <token>`.
  - Ante `401`, limpia el token y redirige a `/login`.
- **Auth**: usa `useAuth()` (`AuthContext`). Para proteger rutas usa los guards
  de `src/routes/AuthGuards.tsx`:
  - `ProtectedRoute`: requiere sesión.
  - `OperationRoute`: `ADMIN` u `OPERADOR`.
  - `AdminRoute`: solo `ADMIN`.
  - Las rutas se declaran en `src/App.tsx`.
- **Estado global**: Context API (`AuthContext`, `CartContext`). No agregues
  Redux, Zustand, MobX ni React Query sin pedido explícito.
- **Estilos**: clases globales en `src/styles.css`. Reutiliza las clases
  existentes (`.centered`, `.admin-*`, etc.). No agregues Tailwind, Sass ni CSS
  Modules.
- **TypeScript**: `strict`; el build falla con variables/imports sin usar.
  Tipa props y respuestas de API; evita `any` salvo en errores de axios.
- **Formato**: 2 espacios, comillas simples, **sin punto y coma** (estilo actual).
- **UI**: textos en español, moneda CLP. Mantén el diseño responsive existente.
- **Rutas del frontend**: `/`, `/login`, `/auth/callback`, `/carrito`,
  `/mis-pedidos`, `/operacion/ordenes`, `/admin`, `/admin/productos`,
  `/admin/ordenes`, `/admin/usuarios`, `/admin/mensajeria`.
- **Dev server**: Vite hace proxy de `/api` y `/oauth2` al BFF
  (`VITE_BFF_URL`, por defecto `http://localhost:8080`).

### 3.3 Autenticación y autorización

- `ms-pedidos360-users` es el **emisor** del JWT (OAuth2 Authorization Code +
  PKCE con Microsoft Entra ID y Google). Claim `role`: `CLIENTE`,
  `OPERADOR` o `ADMIN`. Google siempre entra como `CLIENTE`.
- El **BFF valida el JWT** (firma, `iss=pedidos360-users`,
  `aud=pedidos360-bff`, expiración) y aplica roles antes de reenviar. `users`
  además protege `GET /api/users` con `@PreAuthorize("hasRole('ADMIN')")` como
  defensa en profundidad. No agregues filtros de autenticación ad hoc.
- El BFF inyecta `X-User-Email` **solo** hacia `orders`; `catalog` y `orders`
  confían en la red de Docker. No llames a esos puertos desde el navegador.
- Reglas del BFF en `ProxyForwardFilter.resolveTarget`:
  - `/api/auth/**`, `/oauth2/**`, `/login/oauth2/**` → users, público.
  - `/api/users/**` → users; `GET /api/users` (listado) → ADMIN y
    `/api/users/profile` → autenticado. El registro/login local vive en
    `/api/auth/**` y es público.
  - `/api/catalog/**` → catalog; GET/HEAD público, escritura → ADMIN.
  - `/api/orders/**` → orders; `/api/orders/all` y cambio de estado →
    OPERADOR/ADMIN; el resto requiere sesión.
  - `/api/messaging/**` y `/api/kafka/**` → messaging-admin, solo ADMIN.
- **Si agregas una ruta API nueva**, actualiza también `resolveTarget` en el BFF
  y el módulo correspondiente de `FRONTEND/src/api/`.

### 3.4 Mensajería (RabbitMQ EP3 + Kafka EP5)

- **Nombres centralizados en `application.yaml`**:
  - `messaging.*`: exchanges, colas, routing keys, DLQ y tipo de cola.
  - `kafka.*`: tópicos, consumer groups, particiones, réplicas y retención.
  - No escribas nombres literales en el código; usa
    `@RabbitListener(queues = "${messaging.queues...}")` y
    `@KafkaListener(topics = "${kafka.topics...}")`.
- **Publicación después del commit**: `OrderEventBridge` escucha eventos de
  dominio con `@TransactionalEventListener(phase = AFTER_COMMIT)`. Si la
  transacción falla, no se publica nada. Rabbit y Kafka se publican de forma
  independiente: un fallo en uno no bloquea al otro.
- **RabbitMQ**:
  - Colas tipo `quorum` para replicación entre los 2 nodos.
  - ACK/NACK manual (`ackMode = "MANUAL"`).
  - Éxito → ACK. Fallo transitorio → reintento con `MessageRetrySupport`.
    Payload inválido o reintentos agotados → NACK sin requeue → DLQ.
  - No cambies `default-requeue-rejected: false` sin entender el efecto.
- **Kafka**:
  - `StringSerializer`/`StringDeserializer` + `ObjectMapper` de Jackson 3.
    No uses `JsonSerializer` para no duplicar Jackson.
  - Productor: `acks=all`, idempotencia activada, clave = `orderId` para
    conservar el orden por pedido.
  - Consumidor: `ack-mode: manual` (commit de offsets en bloque por poll; no
    volver a `manual_immediate`, ver `docs/STRESS-TEST-KAFKA.md`); ACK solo cuando el efecto se
    guardó. Idempotencia por `eventId` en la auditoría.
  - Errores: payload inválido → `InvalidEventPayloadException` → DLT;
    fallo transitorio → reintentos acotados → DLT (`<topico>.DLT`).
- **Tópicos**:
  - `pedidos.creados.v1`: 3 particiones, 3 réplicas, `cleanup.policy=delete`.
  - `pedidos.estados.v1`: 3 particiones, 3 réplicas, `compact,delete`.
  - `*.DLT`: dead letter topics.
- **No cambies** particiones, réplicas ni `min.insync.replicas` sin justificarlo:
  la demo de EP5 depende de 3/3 y min ISR 2.

### 3.5 Dominio y reglas de negocio

- Roles: `CLIENTE`, `OPERADOR`, `ADMIN`.
- Estados de pedido: `CREADO`, `ACEPTADO`, `EN_PREPARACION`, `DESPACHADO`,
  `ENTREGADO`, `CANCELADO`.
- Transiciones válidas: `CREADO → ACEPTADO` (o `CANCELADO`), `ACEPTADO →
  EN_PREPARACION`, `EN_PREPARACION → DESPACHADO`, `DESPACHADO → ENTREGADO`.
  `CANCELADO` se permite desde cualquier estado activo; `ENTREGADO` y
  `CANCELADO` son terminales.
- El stock se descuenta al pasar a `ACEPTADO` y se devuelve al cancelar un
  pedido que ya había descontado stock. Si falla un producto, se revierte el
  stock de los ya descontados.
- Cada evento de creación/estado se publica en **RabbitMQ y Kafka**. La
  auditoría se guarda en `users` marcando el origen (`RabbitMQ` o `Kafka`).

### 3.6 Git y calidad

- Ramas principales: `main` y `dev`. No hagas commits directos a `main` si el
  flujo del equipo usa PR.
- No versiones artefactos: `target/`, `node_modules/`, `dist/`, `.env`.
- Mantén los cambios acotados al servicio o capa que corresponde.
- No reformatees archivos completos para un cambio pequeño.

---

## 4. Comandos de build y test

### 4.1 Docker Compose (forma recomendada)

```bash
# Levantar todo (primera vez o tras cambiar código/Dockerfile)
docker compose up -d --build

# Estado de los 16 contenedores
docker compose ps

# Logs de un servicio
docker compose logs -f --tail=100 ms-pedidos360-orders
docker compose logs -f --tail=100 kafka-1

# Reiniciar un servicio puntual
docker compose up -d --force-recreate ms-pedidos360-orders

# Parar sin borrar datos
docker compose down

# Reset total (BORRA bases de datos, colas y tópicos)
docker compose down -v
```

> **Arranque de Kafka:** si `kafka-1` falla con
> `org.apache.zookeeper.KeeperException$NodeExistsException`, espera unos
> segundos y ejecuta `docker compose up -d kafka-1`. Es un nodo efímero de
> Zookeeper que quedó de un arranque anterior. Los brokers tienen
> `restart: on-failure`, así que se recuperan solos, pero Compose puede cortar
> antes con `dependency failed to start`: basta con repetir `docker compose up -d`.
> Si persiste, `docker compose down -v` lo limpia (destructivo).

### 4.2 Backend sin Docker

Cada microservicio tiene su propio `pom.xml` y wrapper Maven:

```bash
cd ms-pedidos360-orders
./mvnw clean package          # compila y empaqueta
./mvnw test                   # tests
./mvnw spring-boot:run        # ejecuta en su puerto
```

- Linux/macOS/Git Bash/WSL: `./mvnw`.
- Windows: `mvn` (Maven instalado) o `.\mvnw.cmd` en `ms-pedidos360-users`
  (es el único servicio con el wrapper `.cmd`). Si usas PowerShell en los demás,
  ejecuta `mvn` o usa WSL/Git Bash.
- El build de Docker usa `-DskipTests`; si tocaste lógica, corre `mvn test`
  aparte antes de dar por terminado.

### 4.3 Frontend

```bash
cd FRONTEND
npm install                   # instala dependencias (respeta package-lock.json)
npm run dev                   # Vite en http://localhost:4200
npm run build                 # tsc --noEmit && vite build (verificación obligatoria)
npm run preview               # sirve el build localmente
```

- No hay `npm test` ni `npm run lint` configurados. Si necesitas lint o tests,
  propón la herramienta y justifica antes de agregarla.
- `npm run build` es la verificación mínima antes de entregar cambios de frontend.

### 4.4 Verificación rápida

```bash
# Frontend
curl -I http://localhost:4200

# Kafka (admin sin auth al pegarle directo a :8084 en local)
curl http://localhost:8084/api/kafka/brokers
curl http://localhost:8084/api/kafka/topics
curl http://localhost:8084/api/kafka/consumer-groups

# RabbitMQ
docker exec rabbitmq-node1 rabbitmqctl cluster_status
docker exec rabbitmq-node1 rabbitmqctl list_queues -p / name type consumers messages_ready messages_unacknowledged

# PostgreSQL (no está publicado al host)
docker compose exec db psql -U postgres -d users_db -c "select count(*) from audit_entry;"
docker compose exec db psql -U postgres -d orders_db -c "select id, status, total from orders order by id desc limit 10;"
```

- Los root de `:8081`, `:8082`, `:8083` **no son health checks**; devuelven 404/500
  y es esperado. Usa rutas concretas (`/api/catalog/products`, `/api/orders`, etc.).
- El BFF sí expone `:8080`; todo lo que pase por él requiere JWT salvo catálogo
  de lectura y endpoints de login.
- En producción, `:8084` y los puertos internos no deben quedar expuestos:
  el único punto de entrada es el BFF detrás del API Gateway/ALB.

### 4.5 Tests actuales

- Backend: solo existe `UsersApplicationTests` (`contextLoads`). No asumas una
  suite completa. Si agregas tests, usa JUnit 5 + Spring Boot Test y sigue el
  patrón del servicio.
- Frontend: sin runner de tests. No inventes archivos `.test.tsx` que no se
  ejecutan con ningún script.
- La verificación real del flujo es end-to-end: crear pedido, aceptar/cambiar
  estado y revisar RabbitMQ, Kafka y la tabla de auditoría.

---

## 5. Instrucciones por rol de agente

### 5.1 Agente Frontend

**Alcance:** `FRONTEND/` exclusivamente (salvo que se pida tocar el BFF).

- Respeta React 18 + TypeScript + Vite. No migres a Angular, Next.js ni otro
  framework.
- Toda llamada HTTP va en `src/api/*.ts` usando `api` de `client.ts`.
- Usa `useAuth()` y los guards existentes; no implementes auth paralela.
- Reutiliza `styles.css` y las clases existentes. No agregues Tailwind, Sass,
  styled-components ni librerías de UI sin aprobación.
- Mantén el estado global en Context API; no introduzcas Redux/Zustand/React Query.
- Textos de UI en español; moneda CLP.
- Verifica con `npm run build`. Si el cambio es visual, revisa también
  `npm run dev` en http://localhost:4200.
- Si agregas una ruta, declárala en `App.tsx` y protégela con el guard correcto.
- Si consumes un endpoint nuevo, actualiza el módulo de `src/api/` y los tipos.

### 5.2 Agente Backend

**Alcance:** el microservicio indicado (`ms-pedidos360-*`).

- Sigue la estructura por capas: `controller → service → repository`, con
  `dto`, `model`, `exception` y `messaging` según corresponda.
- Inyección por constructor con `@RequiredArgsConstructor`; nada de campos
  `@Autowired`.
- DTOs como `record` + validaciones `jakarta.validation`; controladores delgados.
- Errores con excepción propia + `@RestControllerAdvice`. No devuelvas stack
  traces ni mensajes internos al cliente.
- Lógica de negocio y transacciones en `@Service` con `@Transactional`.
- Si tocas pedidos, respeta las transiciones de estado y el manejo de stock.
- Si tocas mensajería, conserva `AFTER_COMMIT`, ACK manual, idempotencia,
  reintentos y DLQ/DLT. No hardcodees nombres: usa `application.yaml`.
- Si agregas una ruta API, actualiza el BFF (`ProxyForwardFilter.resolveTarget`)
  y la documentación de rutas del README.
- Usa Jackson 3 (`tools.jackson`), no Jackson 2.
- Verifica con `./mvnw test` y `./mvnw clean package` (o `mvn` en Windows).

### 5.3 Agente Messaging / DevOps

**Alcance:** `docker-compose.yml`, `docker/`, configuración de RabbitMQ/Kafka,
`.env.example`, `aws/` y documentación de despliegue.

- Mantén los **16 contenedores** y la topología: RabbitMQ 2 nodos, Kafka 3
  brokers + 3 Zookeeper, Kafka UI, PostgreSQL, 5 apps y frontend.
- No cambies particiones (3), réplicas (3) ni `min.insync.replicas` (2) sin
  justificarlo: la demo de EP5 depende de esa configuración.
- No publiques PostgreSQL al host ni expongas `:8084` en producción.
- Los secretos van en `.env`; actualiza `.env.example` solo con placeholders.
- Si agregas un servicio, actualiza `docker-compose.yml`, healthchecks,
  dependencias, redes y la tabla de puertos del README.
- Verifica con `docker compose config`, `docker compose up -d --build`,
  `docker compose ps` y logs de los servicios afectados.
- Ante `NodeExists` de Kafka: `docker compose up -d kafka-1` tras unos segundos;
  si persiste, `docker compose down -v` (advertir que borra datos).

### 5.4 Agente QA

**Alcance:** validación funcional end-to-end y de seguridad, sin reescribir
código de producción salvo un bug claro y acotado.

- Prueba siempre a través del BFF (`:8080`) y del frontend (`:4200`), no contra
  puertos internos, salvo para diagnóstico.
- Casos mínimos:
  - Catálogo público sin token (GET 200).
  - `POST/PUT/DELETE` de catálogo sin token → 401; con `CLIENTE` → 403; con
    `ADMIN` → 200/201.
  - `/api/orders/all` y cambio de estado: `CLIENTE` → 403; `OPERADOR`/`ADMIN` → 200.
  - `/api/messaging/**` y `/api/kafka/**`: solo `ADMIN`.
  - Crear pedido → verificar evento en RabbitMQ y Kafka, y registro en
    `audit_entry` con origen correspondiente.
  - Cambiar estado → verificar transición válida, stock y eventos.
  - Transición inválida → 400; pedido inexistente → 404.
- Verifica idempotencia: un evento reentregado no debe duplicar la auditoría.
- Verifica DLQ/DLT: un payload inválido debe terminar en la cola/tópico de
  dead letter sin detener el consumo.
- Reporta evidencia: request, status, body y logs/consultas relevantes.
- No cambies configuración de infraestructura para “hacer pasar” una prueba sin
  documentarlo.

### 5.5 Agente Documentación

**Alcance:** `README.md`, `docs/`, `COMANDOS_LOCAL.md` y este `CLAUDE.md`.

- Escribe en español, con tablas y ejemplos reproducibles.
- Mantén sincronizadas las rutas API, puertos, variables de entorno y comandos.
- No incluyas secretos reales; usa placeholders.
- Al documentar mensajería, distingue claramente **EP3 RabbitMQ** de
  **EP5 Kafka** (son flujos independientes que conviven).
- Si cambias un comando o una URL, actualiza todas las referencias.

### 5.6 Agente Revisor (code review)

**Alcance:** revisar cambios antes de merge.

- Verifica que no se hayan commiteado `.env`, `target/`, `node_modules/` ni `dist/`.
- Verifica que el frontend siga hablando solo con el BFF y que no haya URLs
  hardcodeadas a `:8081`–`:8084`.
- Verifica que los nombres de colas/tópicos/grupos salgan de `application.yaml`.
- Verifica que la mensajería conserve `AFTER_COMMIT`, ACK manual, idempotencia y
  DLQ/DLT.
- Verifica que los cambios de API estén reflejados en el BFF y en el README.
- Exige que `npm run build` y/o `mvn test` pasen según el área tocada.
- Señala riesgos de seguridad: roles, exposición de puertos, secretos y CORS.

---

## 6. Checklist rápido antes de entregar

- [ ] ¿El cambio respeta la arquitectura frontend → BFF → microservicios?
- [ ] ¿Usé las versiones y dependencias existentes, sin agregar otras?
- [ ] ¿Los nombres de colas/tópicos/grupos están en `application.yaml`?
- [ ] ¿La publicación de eventos sigue siendo `AFTER_COMMIT` y con DLQ/DLT?
- [ ] ¿Actualicé el BFF si agregué una ruta API?
- [ ] ¿Actualicé README/docs si cambié comandos, puertos o variables?
- [ ] ¿Corrí `npm run build` y/o `mvn test`?
- [ ] ¿Evité commitear secretos y artefactos?
