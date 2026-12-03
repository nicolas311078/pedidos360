<div align="center">

# Pedidos360

**E-commerce de supermercado con arquitectura de microservicios** — SPA en React, backend Java con 3 microservicios + BFF, login con **Microsoft Entra ID** y **Google**, y despliegue completo en **AWS** (API Gateway + ALB + EC2 + ECR).

![Arquitectura](https://img.shields.io/badge/Arquitectura-Microservicios-7c3aed)
![Frontend](https://img.shields.io/badge/Frontend-React%20%2B%20Vite-61dafb)
![Backend](https://img.shields.io/badge/Backend-Java%2021%20%2F%20Spring%20Boot-7c3aed)
![Auth](https://img.shields.io/badge/Auth-OAuth2%20%2B%20JWT-a855f7)
![DB](https://img.shields.io/badge/DB-PostgreSQL-316192)
![Cloud](https://img.shields.io/badge/Cloud-AWS-f59e0b)
![Ramas](https://img.shields.io/badge/GitHub-main%20%7C%20dev-231f3d)

</div>

---

## Qué es

**Pedidos360** es un e-commerce de supermercado con arquitectura de microservicios: el cliente navega el catálogo, arma un carrito y crea órdenes; el **OPERADOR** gestiona el estado de las órdenes; y el **ADMIN** administra productos, categorías, usuarios y ve un dashboard con KPIs.

La autorización está **centralizada en un BFF** que valida el JWT emitido en el login (OAuth2 Authorization Code + PKCE) y enruta cada petición al microservicio correcto, separando **autenticación** (quién eres) de **autorización** (qué puedes hacer).

La parte **asíncrona** (EP3) usa **RabbitMQ** con un **cluster de 2 nodos**: los pedidos publican eventos (`pedido.creado`, `pedido.estado.actualizado`) y otros microservicios los consumen para notificar, auditar y generar comprobantes, con reintentos y **colas de mensajes no entregados (DLQ)**.

### Características

| | |
|---|---|
| **Login doble** | Microsoft Entra ID (con roles) y Google (siempre como **CLIENTE**) |
| **3 roles** | `CLIENTE` · `OPERADOR` · `ADMIN`, mapeados desde los App Roles de Entra ID |
| **Catálogo** | Categorías y productos con foto por categoría, precio en CLP y stock |
| **Carrito + órdenes** | Flujo completo hasta crear la orden; el stock se descuenta al aceptarla y se devuelve si se cancela |
| **Dashboard admin** | KPIs de venta, distribución por estado, top productos y clientes |
| **Estados legibles** | "En preparación" en vez de `EN_PREPARACION` en toda la UI |
| **UI moderna** | Paleta violeta/fucsia, tarjetas y pills redondeadas, navbar con degradado |
| **Cloud-native** | API Gateway con JWT Authorizer, ALB, EC2 (Docker) y ECR |
| **Mensajería asíncrona** | RabbitMQ en cluster de 2 nodos, 3 colas quorum con DLQ, exchange direct + topic |

---

## Arquitectura

```mermaid
flowchart TB
    U([Usuario])
    SPA["SPA React<br/>(nginx · puerto 4200)"]
    GW["API Gateway HTTPS<br/>JWT Authorizer · OAuth público"]
    ALB["ALB HTTP<br/>reglas de path"]
    BFF["ms-pedidos360-bff · :8080<br/>JWT · roles · CORS · ruteo"]
    USERS["ms-pedidos360-users · :8083"]
    CAT["ms-pedidos360-catalog · :8081"]
    ORD["ms-pedidos360-orders · :8082"]
    RMQ[["RabbitMQ cluster<br/>node1 :5672 · node2 :5673"]]
    ADM["ms-pedidos360-messaging-admin · :8084<br/>admin de RabbitMQ y Kafka"]
    DB[("PostgreSQL 16<br/>users_db · catalog_db · orders_db")]
    IDP["Microsoft Entra ID / Google"]

    U -->|"login / API"| GW
    U -->|"SPA"| SPA
    GW --> ALB
    SPA --> ALB
    ALB -->|"/api /oauth2 /login"| BFF
    ALB -->|"resto (SPA)"| SPA
    BFF --> USERS & CAT & ORD & ADM
    USERS --> DB
    CAT --> DB
    ORD --> DB
    ORD -->|"valida precio y descuenta stock"| CAT
    USERS <-->|"OAuth2 callback"| IDP
    ORD -->|"publica eventos"| RMQ
    RMQ -->|"notificaciones"| USERS
    RMQ -->|"tickets"| ORD
    ADM <-->|"AMQP + API de administración"| RMQ
```

> **Regla de oro:** la aplicación solo habla con el **BFF** (o el gateway). Los puertos internos (8081–8083) se exponen únicamente para depuración. Los microservicios internos confían en la red interna; el BFF inyecta `X-User-Email` para las órdenes.

---

## Stack tecnológico

| Capa | Tecnología |
|---|---|
| **Frontend** | React 18 · React Router · Vite · nginx (producción) |
| **Backend** | Java 21 · Spring Boot 4.1 · Spring Security · Maven |
| **Persistencia** | PostgreSQL 16 · Spring Data JPA (una DB por microservicio) |
| **Mensajería** | RabbitMQ 3.13 (cluster de 2 nodos) · Spring AMQP · colas quorum + DLQ |
| **Seguridad** | Spring Authorization Server (OAuth2 client) · JWT HS256 |
| **Entrega** | Docker · Docker Compose · AWS ECR / EC2 |
| **AWS** | API Gateway HTTP (v2) · Lambda (JWT Authorizer) · ALB · SSM |

---

## Estructura del proyecto

```
project-cloud-native-ev1-dev
├── FRONTEND/                  # SPA React + Vite (nginx en prod)
│   ├── src/pages/             # Login, catálogo, carrito, mis pedidos
│   │   └── admin/             # Dashboard KPIs, productos, órdenes, usuarios
│   ├── src/api/               # Clientes HTTP (auth, catalog, orders)
│   ├── src/auth/              # AuthContext + guards por rol
│   └── src/utils/orderStatus.ts  # Util compartida de estados legibles
├── ms-pedidos360-bff/         # Gateway: JWT, roles, CORS y ruteo (public :8080)
├── ms-pedidos360-users/       # Usuarios, login OAuth2, emisión de JWT (:8083)
├── ms-pedidos360-catalog/     # Categorías, productos y stock (:8081)
├── ms-pedidos360-orders/      # Órdenes, reglas de negocio y productor de eventos (:8082)
├── ms-pedidos360-messaging-admin/ # Administrador de RabbitMQ y Kafka (:8084)
├── docs/EP3-MENSAJERIA.md     # Diseño de mensajería asíncrona (topología, DLQ, demo)
├── docker-compose.yml         # Orquestación local
├── docker/postgres/init.sql   # Crea users_db, catalog_db y orders_db
├── aws/                       # Despliegue cloud
│   ├── api-gateway.yaml       # API Gateway + Lambda authorizer (CloudFormation)
│   ├── userdata-backend.sh    # Bootstrap de la EC2 (Docker + seed UTF-8 seguro)
│   ├── genjwt.js              # Generador de JWT de prueba
│   └── README.md              # Guía completa del despliegue AWS
└── .env.example               # Plantilla de variables (sin secretos)
```

---

## Componentes

| Componente | Puerto (interno) | Base de datos | Función |
|---|:---:|---|:---|
| **FRONTEND** (React + Vite) | 4200 | — | SPA: catálogo, carrito, órdenes y panel admin |
| **ms-pedidos360-bff** | 8080 `público` | — | Valida JWT y roles, CORS y enruta a los servicios internos |
| **ms-pedidos360-users** | 8083 | `users_db` | Usuarios, OAuth2 con Entra ID/Google y emisión de JWT |
| **ms-pedidos360-catalog** | 8081 | `catalog_db` | CRUD de categorías y productos, control de stock |
| **ms-pedidos360-orders** | 8082 | `orders_db` | Órdenes, estados, descuento de stock y publicación de eventos |
| **ms-pedidos360-messaging-admin** | 8084 | — | API REST para administrar RabbitMQ (colas, exchanges, bindings) y Kafka (tópicos, grupos, brokers) |

> **Base de datos:** un mismo PostgreSQL con **una base por microservicio** (`users_db`, `catalog_db`, `orders_db`) — independencia de datos con footprint mínimo.

---

## Empezando

### Requisitos

- Docker Desktop (con Docker Compose)
- Node.js 22+ (solo si corres el frontend sin Docker)
- Java 21 + Maven (solo si corres los microservicios sin Docker)

### 1) Con Docker (recomendado)

```bash
# 1. Copia la plantilla y completa los valores (sin secretos reales en git)
cp .env.example .env

# 2. Levanta PostgreSQL + los 5 servicios
docker compose up --build
```

Una vez arriba:

| Recurso | URL |
|---|---|
| Aplicación web | http://localhost:4200 |
| BFF (único punto de entrada de la API) | http://localhost:8080 |
| Login Microsoft (OAuth2) | http://localhost:8080/oauth2/authorization/azure |
| Catálogo (vía BFF) | http://localhost:8080/api/catalog/products |
| Consola RabbitMQ (node1 / node2) | http://localhost:15672 · http://localhost:15673 |
| Consola Kafka (Kafka UI) | http://localhost:8085 |
| Admin de mensajería (vía BFF, rol ADMIN) | http://localhost:8080/api/messaging/queues |
| Admin de Kafka (vía BFF, rol ADMIN) | http://localhost:8080/api/kafka/topics |

> Las variables requeridas en `.env`: `JWT_SECRET`, `AZURE_CLIENT_ID`, `AZURE_CLIENT_SECRET`, `AZURE_TENANT_ID`. `SPA_BASE_URL` define a dónde redirige el backend tras el login (por defecto `http://localhost:4200`).

```bash
# Parar todo
docker compose down

# Reset total (borra las bases de datos)
docker compose down -v
```

### 2) Sin Docker (dev)

Cada microservicio necesita su base en PostgreSQL y un `.env` con los valores local:

```bash
cd ms-pedidos360-bff        && ./mvnw spring-boot:run   # :8080
cd ms-pedidos360-users      && ./mvnw spring-boot:run   # :8083
cd ms-pedidos360-catalog    && ./mvnw spring-boot:run   # :8081
cd ms-pedidos360-orders     && ./mvnw spring-boot:run   # :8082
cd ms-pedidos360-messaging-admin && ./mvnw spring-boot:run # :8084
cd FRONTEND                 && npm install && npm run dev
```

> RabbitMQ también se puede levantar solo: `docker compose up -d rabbitmq-node1 rabbitmq-node2`.

---

## Autenticación y roles

### Roles

| Rol | ¿Quién lo tiene? | Qué puede hacer |
|---|---|---|
| **CLIENTE** | Registro local, o login por **Google** (siempre) | Comprar, ver sus órdenes y su perfil |
| **OPERADOR** | App role de Entra ID `OPERADOR` | Cambiar el estado de cualquier orden |
| **ADMIN** | App role de Entra ID `ADMIN` | Todo lo del OPERADOR + CRUD de catálogo, usuarios y dashboard KPIs |

> **Google siempre entra como `CLIENTE`** (OAuth2 no trae claim de roles). Microsoft, en cambio, mapea el claim `roles` del token usando `AZURE_ROLE_ADMIN_ID`, `AZURE_ROLE_OPERADOR_ID` y `AZURE_ROLE_CLIENTE_ID` (por defecto, el **VALUE** del App Role: `CLIENTE`/`OPERADOR`/`ADMIN`).

### Matriz de autorización (BFF)

| Ruta | Público | Autenticado | OPERADOR | ADMIN |
|---|:---:|:---:|:---:|:---:|
| `/oauth2/**` · `/login/oauth2/**` · `/api/auth/**` | Sí | — | — | — |
| `GET /api/catalog/**` | Sí | Sí | Sí | Sí |
| `GET /api/users/profile` | — | Sí | Sí | Sí |
| `GET/POST /api/orders` · `GET /api/orders/{id}` | — | Sí | Sí | Sí |
| `PUT /api/orders/{id}/status` | — | — | Sí | Sí |
| `POST/PUT/PATCH/DELETE /api/catalog/**` | — | — | — | Sí |
| `GET /api/users` | — | — | — | Sí |
| `/api/messaging/**` | — | — | — | Sí |

### Configurar roles en Microsoft Entra ID (una sola vez)

1. **Portal de Azure → App registrations → tu app → App roles** → crea 3 app roles con *values* `CLIENTE`, `OPERADOR` y `ADMIN` (pueden ser solo para "Members" de tu app).
2. **Enterprise applications → tu app → Users and groups** → asigna usuarios a los roles.
3. Si falta **admin consent**, entrégalo desde la vista de Enterprise application del tenant.
4. Vuelve a iniciar sesión (pestaña de incógnito) para que el token traiga el nuevo claim `roles`.

> La verificación de roles (login ADMIN/OPERADOR real) se documenta en `EP1-CHECKLIST.md`.

---

## API (a través del BFF)

### Auth y usuarios

| Método | Ruta | Acceso | Descripción |
|---|---|---|---|
| `POST` | `/api/auth/register` | público | Crea usuario local (`username`, `email`, `password`) con rol `CLIENTE` y devuelve JWT |
| `POST` | `/api/auth/login` | público | Valida credenciales locales y devuelve JWT |
| `GET` | `/api/users/profile` | autenticado | Perfil del usuario actual |
| `GET` | `/api/users` | ADMIN | Lista de usuarios |

Las contraseñas de las cuentas locales se guardan usando BCrypt; el registro público solo crea usuarios con rol `CLIENTE`. Las cuentas de `OPERADOR` y `ADMIN` deben provisionarse administrativamente. El login con Microsoft y Google sigue disponible.

### Catálogo

| Método | Ruta | Acceso | Descripción |
|---|---|---|---|
| `GET` | `/api/catalog/products?categoryId=` | público | Productos (con filtro por categoría) |
| `GET` | `/api/catalog/products/{id}` | público | Detalle de un producto |
| `POST` | `/api/catalog/products` | ADMIN | Crea producto |
| `PUT` | `/api/catalog/products/{id}` | ADMIN | Actualiza producto |
| `PATCH` | `/api/catalog/products/{id}/stock` | ADMIN | Ajusta stock |
| `DELETE` | `/api/catalog/products/{id}` | ADMIN | Elimina producto |
| `GET/POST/PUT/DELETE` | `/api/catalog/categories[/{id}]` | GET: público<br/>resto: ADMIN | CRUD de categorías |

### Órdenes

| Método | Ruta | Acceso | Descripción |
|---|---|---|---|
| `POST` | `/api/orders` | autenticado | Crea orden (descuenta stock del catálogo) |
| `GET` | `/api/orders` | autenticado | Órdenes del usuario actual |
| `GET` | `/api/orders/{id}` | autenticado | Detalle (solo de órdenes propias) |
| `PUT` | `/api/orders/{id}/status` | OPERADOR/ADMIN | Cambia el estado (`CREADO` → `ACEPTADO` → `EN_PREPARACION` → `DESPACHADO` → `ENTREGADO`, o `CANCELADO`) |
| `GET` | `/api/orders/all` | OPERADOR/ADMIN | Todas las órdenes (un CLIENTE recibe `403`) |

> El BFF agrega los headers `X-Forwarded-*` y `X-User-Email` automáticamente.

### Mensajería (microservicio administrador de RabbitMQ)

| Método | Ruta | Acceso | Descripción |
|---|---|---|---|
| `GET` | `/api/messaging/queues` | ADMIN | Colas del broker con mensajes pendientes y consumidores |
| `POST` | `/api/messaging/queues` | ADMIN | Crea una cola (`name`, `durable`, `quorum`, DLQ opcional) |
| `DELETE` | `/api/messaging/queues/{name}` | ADMIN | Elimina una cola |
| `GET` | `/api/messaging/exchanges` | ADMIN | Exchanges del broker |
| `POST` | `/api/messaging/exchanges` | ADMIN | Crea un exchange (`name`, `type`: direct/topic/fanout/headers) |
| `DELETE` | `/api/messaging/exchanges/{name}` | ADMIN | Elimina un exchange |
| `GET` | `/api/messaging/bindings` | ADMIN | Bindings exchange → cola |
| `POST` | `/api/messaging/bindings` | ADMIN | Crea un binding (`exchange`, `queue`, `routingKey`) |
| `DELETE` | `/api/messaging/bindings?exchange=&queue=&routingKey=` | ADMIN | Elimina un binding |
| `GET` | `/api/messaging/nodes` | ADMIN | Nodos del cluster RabbitMQ |

> Las colas y exchanges de la propia aplicación están **protegidos**: se pueden listar pero no eliminar (responde `409`).

### Kafka (EP5, microservicio `ms-pedidos360-messaging-admin` :8084)

| Método | Ruta | Acceso | Descripción |
|---|---|---|---|
| `GET` | `/api/kafka/topics` | ADMIN | Tópicos con particiones y réplicas |
| `POST` | `/api/kafka/topics` | ADMIN | Crea tópico (`name`, `partitions`, `replicationFactor`) |
| `PUT` | `/api/kafka/topics/{name}/config` | ADMIN | Actualiza `retentionMs` y/o `cleanupPolicy` |
| `PUT` | `/api/kafka/topics/{name}/partitions` | ADMIN | Aumenta las particiones (`partitions` = nuevo total) |
| `DELETE` | `/api/kafka/topics/{name}` | ADMIN | Elimina tópico |
| `GET` | `/api/kafka/consumer-groups` | ADMIN | Estado, miembros y lag por grupo |
| `DELETE` | `/api/kafka/consumer-groups/{groupId}` | ADMIN | Elimina un grupo sin consumidores activos (409 si está activo) |
| `POST` | `/api/kafka/consumer-groups/{groupId}/reset-offsets` | ADMIN | Reinicia offsets (`to`: `earliest`/`latest`, `topic` opcional) con el grupo detenido |
| `GET` | `/api/kafka/brokers` | ADMIN | Brokers del cluster |

> Kafka **complementa** a RabbitMQ: `OrderEventBridge` publica en ambos. Un fallo de Kafka no afecta al evento Rabbit. Detalle completo en [`docs/EP5-KAFKA.md`](docs/EP5-KAFKA.md).

---

## Frontend

| Ruta | Acceso | Descripción |
|---|:---:|---|
| `/login` | público | Login/registro local + botones Microsoft/Google |
| `/auth/callback` | público | Guarda el JWT devuelto por OAuth2 y entra |
| `/` | público | Catálogo con filtro por categoría. Un visitante sin sesión puede explorar; para agregar al carrito se le exige iniciar sesión |
| `/carrito` | autenticado | Cantidades, total (CLP) y creación de la orden |
| `/mis-pedidos` | autenticado | Órdenes del usuario con estados legibles |
| `/operacion/ordenes` | OPERADOR/ADMIN | Cambio de estado de cualquier orden |
| `/admin` | ADMIN | **Dashboard con KPIs** (ventas, distribución por estado, top productos) |
| `/admin/productos` | ADMIN | CRUD de productos y categorías |
| `/admin/ordenes` | ADMIN | Gestión de órdenes (alias del panel de operación) |
| `/admin/usuarios` | ADMIN | Listado de usuarios |
| `/admin/mensajeria` | ADMIN | Consola de mensajería: pestaña RabbitMQ (colas, exchanges, bindings y nodos) y pestaña Kafka (tópicos, brokers y consumer groups) |

> **Acceso sin sesión:** el catálogo (`/`) es público. El navbar muestra el botón **Iniciar sesión** y, al intentar comprar, la SPA redirige a `/login` con un aviso; tras autenticarse vuelve al catálogo. Carrito, pedidos y paneles administrativos siguen protegidos.

**Flujo OAuth2:** la SPA navega a `/oauth2/authorization/{azure|google}` → el IdP autentica → redirige al callback → `ms-pedidos360-users` emite el JWT y redirige a `${SPA_BASE_URL}/auth/callback?token=…`, donde la SPA guarda el token y navega al catálogo. El JWT viaja en `localStorage` y se envía como `Authorization: Bearer`.

---

## Despliegue en AWS

```
Usuario ──► API Gateway HTTPS (JWT Authorizer + rutas OAuth públicas)
                 │
                 ▼
              ALB HTTP ──┬─ /api /oauth2 /login ──► BFF :8080  (EC2 · Docker)
                         └─ resto (SPA) ──────────► nginx :4200 (EC2 · Docker)
```

| Recurso | Detalle |
|---|---|
| **API Gateway** | `https://821dbjhp16.execute-api.us-east-1.amazonaws.com/prod` — JWT authorizer (Lambda HS256) + OAuth público |
| **ALB** | `http://pedidos360-alb-571995876.us-east-1.elb.amazonaws.com` — reglas de path `/api|/oauth2|/login` → BFF; resto → SPA |
| **EC2** | `i-035eb3939d3abbf02` — Docker: frontend (nginx :4200), bff (:8080), users (:8083), catalog (:8081), orders (:8082), db |
| **ECR** | `324523428924.dkr.ecr.us-east-1.amazonaws.com/pedidos360-*` (frontend se publica como tag `:prod`) |

**Desplegar el frontend (restyle/UI):**

```bash
REG=324523428924.dkr.ecr.us-east-1.amazonaws.com
aws ecr get-login-password --region us-east-1 | docker login --username AWS --password-stdin $REG
docker build -f FRONTEND/Dockerfile.prod \
  --build-arg VITE_PUBLIC_BFF_URL=https://821dbjhp16.execute-api.us-east-1.amazonaws.com/prod \
  -t $REG/pedidos360-frontend:prod FRONTEND
docker push $REG/pedidos360-frontend:prod
# En la EC2: docker pull + docker rm -f pedidos360-frontend + docker run (ver aws/userdata-backend.sh)
```

**Levantar el backend en una EC2 nueva:** el script `aws/userdata-backend.sh` instala Docker, levanta los 6 contenedores y **siembra el catálogo** (5 categorías + 18 productos) con `PGCLIENTENCODING=UTF8` para garantizar UTF-8 correcto.

**Publicar el API Gateway:** sección completa paso a paso (incluido el authorizer y los curl de prueba) en [`aws/README.md`](aws/README.md).

> **Herramienta:** `aws/genjwt.js` genera un JWT HS256 de prueba con la misma `JWT_SECRET` para emular cualquier rol:
> ```bash
> node aws/genjwt.js "<JWT_SECRET>" "ADMIN" "admin@tudominio.cl"
> ```

---

## Variables de entorno

| Variable | Obligatoria | Descripción |
|---|---|:---:|
| `JWT_SECRET` | Sí | Secreto HS256 **idéntico** en users, bff y parámetro `JwtSecret` del stack |
| `JWT_EXPIRATION` | | Validez del JWT (ms). Default `86400000` (24 h) |
| `DB_USER` / `DB_PASSWORD` | | Credenciales PostgreSQL (una DB por servicio) |
| `AZURE_CLIENT_ID` / `AZURE_CLIENT_SECRET` / `AZURE_TENANT_ID` | Sí | App Registration de Entra ID |
| `AZURE_REDIRECT_URI` | Sí | `http://localhost:8080/login/oauth2/code/azure` (web: la del gateway) |
| `SPA_BASE_URL` | Sí | A dónde redirige users tras el login (`http://localhost:4200` o el ALB) |
| `AZURE_ROLE_ADMIN_ID` / `AZURE_ROLE_OPERADOR_ID` / `AZURE_ROLE_CLIENTE_ID` | | Value del App Role a mapear (default: `ADMIN`/`OPERADOR`/`CLIENTE`) |
| `GOOGLE_CLIENT_ID` / `GOOGLE_CLIENT_SECRET` / `GOOGLE_REDIRECT_URI` | | Opcionales; vacíos ⇒ Google deshabilitado (los usuarios Google entran como CLIENTE) |
| `RABBITMQ_USER` / `RABBITMQ_PASSWORD` | | Credenciales del broker (por defecto `pedidos360` / `pedidos360`) |
| `RABBITMQ_ERLANG_COOKIE` | | Cookie de Erlang compartida por los 2 nodos del cluster |
| `MESSAGING_DLQ_MONITOR_ENABLED` | | `true` (default): el monitor de DLQ registra los mensajes fallidos en logs y los libera. `false`: quedan retenidos en la DLQ para inspección |

> Los secretos reales **nunca** se versionan: `.env` está en `.gitignore`. El repo solo contiene `.env.example` con placeholders.