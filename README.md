# SecureShop

SecureShop es una plataforma de comercio electrónico construida con una **arquitectura de microservicios poliglota**. Cada dominio del negocio (usuarios, catálogo y pedidos) se implementa como un servicio independiente, con su propio lenguaje, framework y base de datos, y todos se integran a través de una interfaz web única.

El objetivo del proyecto es demostrar buenas prácticas de seguridad, autenticación centralizada, separación de responsabilidades y despliegue automatizado sobre contenedores.

## Equipo

- **Jonathan Jaguaco** — Desarrollo del backend, autenticación MFA, RBAC, microservicios de usuarios, productos y órdenes, auditoría, stock, Docker Compose y documentación técnica.
- **Erick Obando** — Integrante del equipo.

## Resumen de implementación

- Autenticación con JWT, Argon2 y MFA por correo.
- Bloqueo de cuenta tras 3 intentos OTP fallidos.
- Roles `ADMIN`, `CLIENTE`, `OPERADOR` y `RECAUDADOR`.
- Separación de responsabilidades entre microservicios.
- Gestión de usuarios, roles, módulos y menús.
- Catálogo de productos, categorías y control de stock.
- Reservas de stock con TTL y liberación automática.
- Carrito acumulativo y checkout.
- Facturas con estados `EN ESPERA`, `ACEPTADA`, `RECHAZADA` y `COMPLETADA`.
- Aceptación y rechazo de órdenes por el recaudador.
- Auditoría de usuarios, roles, stock y órdenes.
- Protección del último `ADMIN` y bloqueo de autoaprobación.
- Docker Compose de demostración con usuarios seed para todos los roles.
- Documentación de APIs y menú interactivo de consultas a base de datos.

---

## Levantar todo para evaluación

### Opción recomendada: demo sin configuración externa

Desde la raíz del repositorio:

```bash
docker compose -f compose.engineer.yaml up --build -d
```

Verificar:

```bash
docker compose -f compose.engineer.yaml ps
```

El servicio `users-seed` termina con `Exited (0)`. Eso es normal: solo ejecuta el seed una vez.

Ver logs del seed:

```bash
docker compose -f compose.engineer.yaml logs users-seed
```

### URLs

| Aplicación | URL |
|---|---|
| Frontend | http://localhost:3000 |
| Users API | http://localhost:3001/api/v1 |
| Products API | http://localhost:8000/api/v1 |
| Orders API | http://localhost:8080/api/v1 |
| Swagger Products | http://localhost:8000/docs |
| Health Users | http://localhost:3001/api/v1/health |
| Health Products | http://localhost:8000/health |
| Health Orders | http://localhost:8080/health |

### Usuarios demo

Contraseña común:

```text
ClaveSegura2026!
```

Código MFA demo:

```text
123456
```

| Usuario | Rol | Correo |
|---|---|---|
| `jperez` | `ADMIN` | `jperez@example.com` |
| `mgomez` | `CLIENTE` | `mgomez@example.com` |
| `lcastro` | `CLIENTE` | `lcastro@example.com` |
| `amendoza` | `OPERADOR` | `amendoza@example.com` |
| `rvera` | `RECAUDADOR` | `rvera@example.com` |
| `cvega` | `CLIENTE + OPERADOR` | `cvega@example.com` |

### Detener

```bash
docker compose -f compose.engineer.yaml down
```

Borrar también los datos:

```bash
docker compose -f compose.engineer.yaml down -v
```

### Si un puerto está ocupado

```bash
DEMO_FRONTEND_PORT=3100 \
DEMO_USERS_PORT=3101 \
DEMO_PRODUCT_PORT=8100 \
DEMO_ORDER_PORT=8180 \
docker compose -f compose.engineer.yaml up --build -d
```

### Compose estándar

También está incluido el compose completo de desarrollo:

```text
compose.yaml
```

Para usarlo:

```bash
cp .env.example .env
# Editar .env y cambiar contraseñas y JWT_SECRET
docker compose up --build -d
docker compose ps
```

### Seed de datos de ejemplo

Los seeds incluidos son:

| Microservicio | Archivo | Comando |
|---|---|---|
| Users | `ms-users-nestjs/src/database/seed.ts` | `node dist/database/seed.js` |
| Products | `product-service/app/db/seed.py` | `python -m app.db.seed` |
| Orders | `scripts/seed-orders.sh` | Usa las APIs reales |
| Orquestador | `scripts/seed-all.sh` | Ejecuta Users, Products y Orders |

#### Desde una base vacía con el compose demo

```bash
docker compose -f compose.engineer.yaml down -v
docker compose -f compose.engineer.yaml up --build -d
```

El compose demo ya ejecuta el seed de Users y Products. Luego carga las órdenes de ejemplo:

```bash
./scripts/seed-orders.sh
```

#### Desde una base vacía con el compose estándar

```bash
cp .env.example .env
# Editar .env y cambiar contraseñas y JWT_SECRET
docker compose up --build -d
./scripts/seed-all.sh
```

#### Orden de ejecución manual

```bash
# 1. Usuarios y roles
docker compose exec -T users node dist/database/seed.js

# 2. Productos y categorías
docker compose exec -T products python -m app.db.seed

# 3. Órdenes de ejemplo
./scripts/seed-orders.sh
```

El seed de órdenes crea:

```text
1 orden PENDING
1 orden CONFIRMED
1 orden CANCELLED
```

Usa los usuarios demo y el código `123456`. No requiere Postman.

> `seed-orders.sh` está pensado para ejecutarse una vez sobre una base vacía. Si lo ejecutas varias veces, crea órdenes adicionales.
>
> Para reiniciar desde cero: `docker compose -f compose.engineer.yaml down -v`.

### Colecciones Postman

Las colecciones están incluidas en `postman/` y usan URLs completas, sin environments ni scripts:

| Archivo | Contenido |
|---|---|
| `SecureShop Users.postman_collection.json` | Login, OTP, usuarios, roles, asignaciones, módulos y pruebas RBAC |
| `SecureShop Productos.postman_collection.json` | Catálogo, stock, CRUD de productos/categorías, relaciones y pruebas RBAC |
| `SecureShop Order.postman_collection.json` | Carrito, checkout, facturas, aceptar/rechazar y pruebas RBAC |

Para usarlas:

1. Importar los tres archivos en Postman.
2. Ejecutar el login del rol que se necesite.
3. Copiar el `challengeId` al request de verificación OTP.
4. Copiar el `accessToken` y pegarlo en los requests con `PEGAR_ACCESS_TOKEN_*`.
5. Reemplazar los placeholders `PEGAR_USER_ID`, `PEGAR_PRODUCT_ID`, `PEGAR_ORDER_ID`, etc. con los UUID obtenidos de las listas.

Las colecciones usan Orders en `8080` (compose del ingeniero). En desarrollo, si Orders está en `8081`, cambia el puerto en las solicitudes de órdenes.

La guía detallada está en [`postman/README.md`](postman/README.md).

### Guía de demostración de Órdenes

La guía paso a paso para levantar el entorno, ejecutar los seeds, autenticarse, probar los endpoints de Órdenes, revisar facturas y consultar auditoría está en:

- [`docs/GUIA_DEMO_ORDERS.md`](docs/GUIA_DEMO_ORDERS.md)

Incluye ejemplos de solicitudes, respuestas esperadas y credenciales exclusivamente de demostración.

### Dockerfiles incluidos

| Componente | Dockerfile |
|---|---|
| Usuarios | `ms-users-nestjs/Dockerfile` |
| Productos | `product-service/Dockerfile` |
| Órdenes | `order/Dockerfile` |
| Frontend | `sakai-react/Dockerfile` |

Las bases de datos se levantan con imágenes oficiales desde los compose:

```text
users-db    → PostgreSQL
product-db  → PostgreSQL
order-db    → MySQL
```

La guía detallada está en [`README_INGE.md`](README_INGE.md).

---

## Tabla de contenido

- [Equipo](#equipo)
- [Resumen de implementación](#resumen-de-implementación)
- [Levantar todo para evaluación](#levantar-todo-para-evaluación)
- [Seed de datos de ejemplo](#seed-de-datos-de-ejemplo)
- [Colecciones Postman](#colecciones-postman)
- [Guía de demostración de Órdenes](#guía-de-demostración-de-órdenes)
- [Arquitectura](#arquitectura)
- [Tecnologías](#tecnologías)
- [Funcionalidades](#funcionalidades)
- [Requisitos](#requisitos)
- [Inicio rápido con Docker Compose](#inicio-rápido-con-docker-compose)
- [Variables de entorno](#variables-de-entorno)
- [Servicios y puertos](#servicios-y-puertos)
- [API principal](#api-principal)
- [Roles y permisos](#roles-y-permisos)
- [Datos de prueba](#datos-de-prueba)
- [Desarrollo local por servicio](#desarrollo-local-por-servicio)
- [CI/CD](#cicd)
- [Despliegue en Render](#despliegue-en-render)
- [Estructura del repositorio](#estructura-del-repositorio)
- [Documentación adicional](#documentación-adicional)

---

## Arquitectura

```mermaid
flowchart LR
    U[Usuario / Navegador] --> FE[Frontend<br/>Next.js :3000]

    FE -->|REST + JWT| US[Servicio de Usuarios<br/>NestJS :3001]
    FE -->|REST + JWT| PR[Servicio de Productos<br/>FastAPI :8000]
    FE -->|REST| OR[Servicio de Pedidos<br/>Spring Boot :8080]

    PR -->|Valida token<br/>/auth/me| US

    US --> UDB[(PostgreSQL 18<br/>users_db)]
    PR --> PDB[(PostgreSQL 16<br/>product_db)]
    OR --> ODB[(MySQL 8.4<br/>order_db)]
```

| Componente | Dominio | Stack | Base de datos |
| --- | --- | --- | --- |
| `sakai-react` | Interfaz web (login, registro, panel administrativo) | Next.js 13, React 18, PrimeReact | — |
| `ms-users-nestjs` | Usuarios, autenticación, roles, módulos y menús | NestJS 12, TypeORM, JWT, Argon2 | PostgreSQL 18 |
| `product-service` | Catálogo de productos y categorías | FastAPI, SQLAlchemy, Pydantic | PostgreSQL 16 |
| `order` | Gestión de pedidos y sus ítems | Spring Boot 4, JPA/Hibernate | MySQL 8.4 |

El **servicio de usuarios es el proveedor de identidad**: emite los JWT y centraliza roles. El **servicio de productos** consume `/api/v1/auth/me` del servicio de usuarios para validar el token y aplicar autorización por rol.

---

## Tecnologías

- **Frontend:** Next.js, React, TypeScript, PrimeReact, PrimeFlex, PrimeIcons, Sass.
- **Usuarios:** NestJS, TypeORM, PostgreSQL, Passport JWT, Argon2, Zod, Swagger.
- **Productos:** Python 3.12, FastAPI, SQLAlchemy, psycopg, Pydantic Settings, Uvicorn.
- **Pedidos:** Java 21, Spring Boot, Spring Data JPA, Bean Validation, MySQL/H2, Lombok.
- **Infraestructura:** Docker, Docker Compose, GitHub Actions, Render Blueprints.

---

## Funcionalidades

### Autenticación y usuarios
- Registro de usuarios con validación de cédula ecuatoriana.
- Inicio de sesión con JWT y contraseñas hasheadas con Argon2.
- Inicio de sesión con **Google OAuth**.
- **MFA por correo electrónico** con códigos de verificación enviados vía Gmail.
- Bloqueo temporal de la cuenta tras **3 códigos OTP fallidos**: 30 minutos, con respuesta HTTP `423 Locked` y `retryAfterSeconds`.
- Gestión de perfil, cambio de contraseña, avatar y recuperación de cuenta.
- Administración de usuarios, roles, relaciones usuario-rol, módulos y menús.
- Control de acceso basado en roles (RBAC).
- **Auditoría interna de acciones administrativas** en la tabla `audit_logs`, sin endpoint de lectura ni edición.
- Protección del **último ADMIN activo**, prohibición de auto-modificación de roles y bloqueo de cambios de correo de otro ADMIN.

### Catálogo
- CRUD de productos y categorías.
- Relaciones producto-categoría.
- Lectura para usuarios autenticados; escritura para administradores y operadores.
- Seed idempotente de datos de ejemplo.

### Pedidos
- Creación de pedidos con múltiples ítems.
- Cálculo automático de subtotales y total.
- Estados: `PENDING`, `CONFIRMED`, `COMPLETED`, `CANCELLED`.
- Validación de productos duplicados y montos máximos.
- Borrado lógico y bloqueo optimista.
- Listado paginado de pedidos.

---

## Requisitos

- [Docker](https://docs.docker.com/get-docker/) y Docker Compose v2 (recomendado para levantar todo el sistema).
- Opcional para desarrollo individual:
  - Node.js 24+
  - Python 3.12+
  - Java 21 + Maven (o el wrapper `mvnw` incluido)

---

## Inicio rápido con Docker Compose

Desde la raíz del repositorio:

```bash
# 1. Crea tu archivo de entorno a partir del ejemplo
cp .env.example .env

# 2. Para demo local puedes usar los valores tal cual.
#    Para producción cambia las contraseñas, JWT_SECRET,
#    INTERNAL_SERVICE_TOKEN y desactiva DEMO_ACCESS_CODE.

# 3. Construye y levanta todos los servicios
docker compose up --build -d

# 4. Carga usuarios, productos y órdenes de ejemplo
./scripts/seed-all.sh

# 5. Verifica el estado
docker compose ps
```

El `.env.example` ya incluye usuarios de prueba `@example.com`, el OTP `123456` y un SMTP local ficticio. No necesitas configurar tu correo real para la demo.

Una vez que los contenedores estén saludables:

| Aplicación | URL |
| --- | --- |
| Frontend | http://localhost:3000 |
| Login | http://localhost:3000/auth/login |
| Servicio de usuarios | http://localhost:3001/api/v1 |
| Health de usuarios | http://localhost:3001/api/v1/health |
| Swagger de usuarios (solo desarrollo) | http://localhost:3001/docs |
| Servicio de productos | http://localhost:8000/api/v1 |
| Swagger de productos | http://localhost:8000/docs |
| Health de productos | http://localhost:8000/health |
| Servicio de pedidos | http://localhost:8080/api/v1/orders |

> **Nota:** en el primer arranque del servicio de usuarios ejecuta el bootstrap del rol `CLIENTE` si necesitas habilitar el registro:
>
> ```bash
> docker compose exec users node dist/database/bootstrap-client-role.js
> ```

Para detener el entorno:

```bash
docker compose down          # conserva los volúmenes
docker compose down -v       # elimina también los datos
```

### Demo para evaluación sin configuración externa

Si necesitas levantar el proyecto en otra máquina sin configurar Gmail, SMTP ni secretos manualmente, usa:

```bash
docker compose -f compose.engineer.yaml up --build -d
```

Este compose incluye usuarios demo para todos los roles, seed automático y documentación de prueba:

- `jperez` — `ADMIN`
- `mgomez` — `CLIENTE`
- `lcastro` — `CLIENTE`
- `amendoza` — `OPERADOR`
- `rvera` — `RECAUDADOR`
- `cvega` — `CLIENTE + OPERADOR`

Contraseña común: `ClaveSegura2026!`
Código MFA demo: `123456`

Estas mismas cuentas son las que usan las colecciones de `postman/`. No se envía correo real para ellas.

Consulta [`README_INGE.md`](README_INGE.md) para el procedimiento completo y [`docs/API_ENDPOINTS.md`](docs/API_ENDPOINTS.md) para la lista de endpoints.

---

## Variables de entorno

El archivo `.env` de la raíz alimenta a `compose.yaml`.

El archivo `.env.example` incluido es una configuración de **demostración local**: contiene contraseñas demo, secretos demo, usuarios `@example.com`, OTP `123456` y `MAIL_FROM=demo@example.com`. Para producción debes reemplazar esos valores.

Las variables mínimas son:

| Variable | Descripción |
| --- | --- |
| `USERS_DB_PASSWORD` | Contraseña del usuario `users_app` en PostgreSQL. |
| `PRODUCT_DB_PASSWORD` | Contraseña del usuario `product_app` en PostgreSQL. |
| `ORDER_DB_PASSWORD` | Contraseña del usuario `order_app` en MySQL. |
| `ORDER_DB_ROOT_PASSWORD` | Contraseña de `root` en MySQL. |
| `JWT_SECRET` | Secreto para firmar los JWT (mínimo 32 caracteres). |

Variables opcionales relevantes:

| Variable | Descripción |
| --- | --- |
| `FRONTEND_PORT`, `USERS_PORT`, `PRODUCT_PORT`, `ORDER_PORT` | Puertos publicados en el host. |
| `USERS_NODE_ENV` | Entorno de Users. `development` habilita el OTP demo para cuentas del seed. |
| `INTERNAL_SERVICE_TOKEN` | Token compartido entre Products y Orders para inventario interno. |
| `CORS_ORIGINS` | Orígenes permitidos por el servicio de usuarios. |
| `NEXT_PUBLIC_USERS_API_URL` | URL del API de usuarios que consume el frontend. |
| `PRODUCT_ENABLE_SEED` | Activa el seed del catálogo (`true`/`false`). |
| `MAIL_TRANSPORT` | Transporte de correo: `gmail` (API de Gmail con OAuth) o `smtp`. |
| `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET` | Credenciales de Google OAuth (solo `MAIL_TRANSPORT=gmail`). |
| `GMAIL_SENDER_EMAIL`, `GMAIL_REFRESH_TOKEN` | Cuenta y token para el envío de códigos MFA (solo `MAIL_TRANSPORT=gmail`). |
| `SMTP_HOST`, `SMTP_PORT`, `SMTP_SECURE` | Servidor SMTP (solo `MAIL_TRANSPORT=smtp`). |
| `SMTP_USER`, `SMTP_PASS` | Credenciales SMTP; opcionales para relays locales sin autenticación. |
| `MAIL_FROM` | Remitente de los correos (solo `MAIL_TRANSPORT=smtp`). |
| `EMAIL_MFA_ENABLED` | Activa el segundo factor por correo. |
| `DEMO_ACCESS_CODE` | Código de seis dígitos reutilizable para cuentas del seed en desarrollo. |

Cada servicio incluye además un archivo `example.env.dist` con las variables específicas para ejecutarlo por separado.

### Envío real de correos por SMTP (sin Google Cloud)

Para enviar códigos a correos reales con una cuenta Gmail:

1. Activa la verificación en dos pasos y genera una **contraseña de aplicación** en <https://myaccount.google.com/apppasswords>. Son **16 caracteres**: úsala sin espacios y sin caracteres extra.
2. En `.env`, cambia el transporte y completa las credenciales:

   ```env
   MAIL_TRANSPORT=smtp
   SMTP_HOST=smtp.gmail.com
   SMTP_PORT=465
   SMTP_SECURE=true
   SMTP_USER=tu-correo@gmail.com
   SMTP_PASS=contraseña-de-aplicación
   MAIL_FROM=tu-correo@gmail.com
   ```

3. Recrea el servicio:

   ```bash
   docker compose up -d --force-recreate users
   ```

El correo de destino es la columna `email` del usuario que inicia sesión; `MAIL_FROM` es solo el remitente. En desarrollo también puedes probar el camino SMTP con un buzón local como [Mailpit](https://mailpit.axllent.org/) (`SMTP_HOST`, puerto `1025`, `SMTP_SECURE=false`, sin usuario ni contraseña).

---

## Servicios y puertos

| Servicio Compose | Carpeta | Puerto host | Puerto interno |
| --- | --- | --- | --- |
| `frontend` | `sakai-react` | `127.0.0.1:3000` | `3000` |
| `users` | `ms-users-nestjs` | `127.0.0.1:3001` | `3001` |
| `products` | `product-service` | `127.0.0.1:8000` | `8000` |
| `orders` | `order` | `127.0.0.1:8080` | `8080` |
| `users-db` | PostgreSQL 18 | Red interna | `5432` |
| `product-db` | PostgreSQL 16 | Red interna | `5432` |
| `order-db` | MySQL 8.4 | Red interna | `3306` |

Los puertos se publican solo en `127.0.0.1`, de modo que el acceso queda restringido al equipo anfitrión.

---

## API principal

Todas las rutas del servicio de usuarios usan el prefijo `/api/v1`.

### Autenticación (`/api/v1/auth`)
- `POST /login` — inicio de sesión.
- `GET /me` — datos del usuario autenticado (requiere JWT).
- `POST /logout` — cierre de sesión.
- `GET /google` y `GET /google/callback` — flujo OAuth de Google.
- `POST /google/complete` y `POST /google/register` — completar o registrar cuenta de Google.
- `POST /email-code/verify` — verificación del código MFA.

### Usuarios (`/api/v1/users`)
- `POST /register` — registro público.
- `POST /`, `GET /`, `GET /:id`, `PATCH /:id`, `DELETE /:id` — administración.
- `GET /me`, `PATCH /me`, `PATCH /me/password` — perfil propio.
- `POST /username-preview` — sugerencia de nombre de usuario.
- `GET /cedula/:cedula`, `GET /:id/avatar`.

### Roles y accesos
- `/api/v1/roles` — CRUD de roles.
- `/api/v1/user-roles` — asignación de roles a usuarios.
- `/api/v1/modulos` y `/api/v1/roles/:roleId/modulos` — módulos y permisos.
- `/api/v1/menus`, `/api/v1/modulos/:moduloId/menus`, `/api/v1/roles/:roleId/menu` — menús dinámicos.

### Catálogo (`/api/v1`)
- `/products` — CRUD de productos.
- `/categories` — CRUD de categorías.
- `/product-categories` — relaciones producto-categoría y consultas por producto o categoría.

### Pedidos (`/api/v1/orders`)
- `POST /` — crear un pedido.
- `GET /` — listado paginado.

---

## Roles y permisos

| Rol | Descripción |
| --- | --- |
| `ADMIN` | Acceso total, incluida la administración de usuarios, roles y módulos. |
| `OPERADOR` | Gestión de productos, categorías y relaciones del catálogo. |
| `CLIENTE` | Lectura del catálogo y operaciones propias de compra. |

En `product-service` la lectura del catálogo está disponible para cualquier usuario autenticado (`ADMIN`, `OPERADOR`, `CLIENTE`, `VENDEDOR`), mientras que la escritura se limita a `ADMIN` y `OPERADOR`.

---

## Datos de prueba

El seed del servicio de usuarios (`npm run seed`) crea los roles `ADMIN`, `CLIENTE` y `OPERADOR`, junto con cuentas de demostración:

| Usuario | Contraseña | Roles |
| --- | --- | --- |
| `jperez` | `ClaveSegura2026!` | `ADMIN` |
| `mgomez` | `ClaveSegura2026!` | `CLIENTE` |
| `cvega` | `ClaveSegura2026!` | `CLIENTE`, `OPERADOR` |
| `amendoza` | `ClaveSegura2026!` | `OPERADOR` |
| `lcastro` | `ClaveSegura2026!` | `CLIENTE` |

El seed del catálogo (`ENABLE_SEED=true`) registra categorías, productos y sus relaciones de forma idempotente.

> ⚠️ Estas credenciales son solo para desarrollo. No las utilices en producción.

---

## Desarrollo local por servicio

### Servicio de usuarios (NestJS)

```bash
cd ms-users-nestjs
cp example.env.dist .env      # ajusta credenciales
npm install
docker compose up -d          # PostgreSQL local del servicio
npm run seed
npm run start:dev
```

- API: http://localhost:3001/api/v1
- Swagger: http://localhost:3001/docs
- Pruebas: `npm test` · E2E: `npm run test:e2e` · Lint: `npm run lint`

### Servicio de productos (FastAPI)

```bash
cd product-service
python -m venv .venv
source .venv/bin/activate      # Windows: .venv\Scripts\Activate.ps1
pip install -r requirements.txt
cp example.env.dist .env
docker compose -f docker-compose.product-db.yml up -d
uvicorn app.main:app --reload
```

- API: http://127.0.0.1:8000/api/v1
- Swagger: http://127.0.0.1:8000/docs
- Health: http://127.0.0.1:8000/health

### Servicio de pedidos (Spring Boot)

```bash
cd order
./mvnw spring-boot:run
```

Por defecto puede usar H2 para desarrollo. Para MySQL configura `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD` y `SPRING_JPA_HIBERNATE_DDL_AUTO`.

### Frontend (Next.js)

```bash
cd sakai-react
npm install
NEXT_PUBLIC_USERS_API_URL=http://localhost:3001/api/v1 npm run dev
```

- Aplicación: http://localhost:3000

---

## CI/CD

El workflow [`.github/workflows/ci.yml`](.github/workflows/ci.yml) se ejecuta en cada `push` y `pull_request` hacia `main`:

1. Valida la configuración de `compose.yaml` con el archivo `.env.example`.
2. Construye y levanta los cuatro servicios con sus bases de datos temporales.
3. Inicializa el rol `CLIENTE`.
4. Comprueba por HTTP el frontend, el health de usuarios, el health de productos y el listado de pedidos.
5. Muestra logs y elimina contenedores y volúmenes al finalizar.

---

## Despliegue en Render

El archivo [`render.yaml`](render.yaml) define un **Blueprint** con:

- `secure-shop-frontend` (web, Next.js).
- `secure-shop-users` (web, NestJS).
- `secure-shop-products` (servicio privado, FastAPI).
- `secure-shop-orders` (servicio privado, Spring Boot).
- Dos bases PostgreSQL gestionadas para usuarios y productos.

Pasos generales:

1. En Render, crea un **New → Blueprint** y conecta el repositorio usando la rama `main`.
2. Revisa los servicios y costos declarados antes de aplicar.
3. Configura las variables marcadas con `sync: false` (URLs, credenciales OAuth, Gmail, MySQL de pedidos).
4. Añade la URL de callback de Google a los orígenes autorizados del cliente OAuth.
5. Verifica que cada despliegue quede en estado **Live** y que el frontend responda en `/auth/login`.

El servicio de pedidos requiere una instancia MySQL externa accesible desde Render.

Consulta [`GUIA-CI-CD-RENDER.md`](GUIA-CI-CD-RENDER.md) para el procedimiento detallado.

---

## Estructura del repositorio

```text
secure-shop/
├── .github/workflows/ci.yml     # Integración continua
├── compose.yaml                 # Orquestación de los 7 servicios
├── compose.engineer.yaml        # Demo para evaluación con seed y usuarios por rol
├── render.yaml                  # Blueprint de despliegue en Render
├── .env.example                 # Variables demo locales (usuarios @example.com)
├── .env.engineer.example        # Puertos y usuarios demo de referencia
├── README_INGE.md               # Guía de despliegue para el ingeniero
├── db-menu.sh                   # Menú interactivo para consultar las bases
├── scripts/                     # Seeds y automatizaciones
│   ├── seed-all.sh              # Users + Products + Orders
│   └── seed-orders.sh           # Órdenes de ejemplo vía API
├── postman/                     # Colecciones Postman listas para importar
│   ├── README.md
│   ├── SecureShop Users.postman_collection.json
│   ├── SecureShop Productos.postman_collection.json
│   └── SecureShop Order.postman_collection.json
├── docs/API_ENDPOINTS.md        # Documentación de APIs
├── docs/GUIA_DEMO_ORDERS.md     # Guía paso a paso de Órdenes
├── GUIA-CI-CD-RENDER.md         # Guía de CI/CD y Render
├── GUIA-DOCKER-COMPOSE.md       # Guía detallada de Docker
├── ms-users-nestjs/             # Microservicio de usuarios (NestJS)
├── product-service/             # Microservicio de catálogo (FastAPI)
├── order/                       # Microservicio de pedidos (Spring Boot)
└── sakai-react/                 # Frontend (Next.js + PrimeReact)
```

---

## Documentación adicional

- [`README_INGE.md`](README_INGE.md) — despliegue de demostración para el ingeniero.
- [`docs/API_ENDPOINTS.md`](docs/API_ENDPOINTS.md) — referencia completa de endpoints.
- [`docs/GUIA_DEMO_ORDERS.md`](docs/GUIA_DEMO_ORDERS.md) — levantamiento, seeds, pruebas y endpoints de Órdenes.
- [`postman/README.md`](postman/README.md) — importación y uso de las colecciones Postman.
- [`GUIA-DOCKER-COMPOSE.md`](GUIA-DOCKER-COMPOSE.md) — construcción de imágenes, Dockerfiles y funcionamiento de Compose.
- [`GUIA-CI-CD-RENDER.md`](GUIA-CI-CD-RENDER.md) — flujo de integración y despliegue continuo.
- [`product-service/README.md`](product-service/README.md) — puesta en marcha detallada del catálogo.
- [`product-service/GuiaEndpoints.md`](product-service/GuiaEndpoints.md) — referencia de endpoints del catálogo.
- [`product-service/TallerJWT.md`](product-service/TallerJWT.md) — integración de autenticación JWT.
- [`ms-users-nestjs/README.md`](ms-users-nestjs/README.md) — arranque del servicio de usuarios.
- [`sakai-react/README.md`](sakai-react/README.md) — documentación de la plantilla Sakai.

---

## Seguridad

- Contraseñas almacenadas con **Argon2**.
- JWT con expiración corta y validación de emisor/audiencia.
- CORS restrictivo y cabeceras de seguridad HTTP.
- Validación estricta de DTOs y rechazo de propiedades no declaradas.
- Limitación de peticiones (*rate limiting*) en endpoints sensibles.
- Swagger deshabilitado en producción.
- Bases de datos y servicios internos no expuestos fuera de la red de Compose.
- Secretos gestionados mediante variables de entorno.

---

Hecho con fines académicos y de demostración. Revisa y rota todas las credenciales antes de usar el proyecto en un entorno real.
