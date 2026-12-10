# SecureShop — Guía de despliegue para el ingeniero

Este proyecto se levanta con un solo Docker Compose de demostración:

```text
compose.engineer.yaml
```

Incluye:

- Users Service + PostgreSQL.
- Products Service + PostgreSQL.
- Orders Service + MySQL.
- Frontend.
- Seed automático de usuarios, roles, productos y categorías.
- Usuarios demo para cada rol.

> Esta configuración es para demostración. Usa contraseñas y secretos de ejemplo.

---

## 1. Requisitos

- Docker Desktop o Docker Engine.
- Docker Compose v2.
- Puertos libres:
  - `3000` frontend
  - `3001` users
  - `8000` products
  - `8080` orders

### 1.1. Opción alternativa con `compose.yaml`

El compose recomendado para la demo es `compose.engineer.yaml`. Si prefieres usar el compose estándar:

```bash
cp .env.example .env
docker compose up --build -d
./scripts/seed-all.sh
```

`.env.example` ya trae valores locales de demostración, usuarios `@example.com`, OTP `123456` y un SMTP ficticio. No necesitas configurar un correo real.

---

## 2. Levantar todo

Desde la raíz del proyecto:

```bash
docker compose -f compose.engineer.yaml up --build -d
```

Verificar:

```bash
docker compose -f compose.engineer.yaml ps
```

Deben quedar `healthy`:

```text
users-db
users
product-db
products
order-db
orders
frontend
```

El servicio `users-seed` termina y aparece como `Exited (0)`. Eso es correcto: solo ejecuta el seed una vez.

Ver logs del seed:

```bash
docker compose -f compose.engineer.yaml logs users-seed
```

### Cargar órdenes de ejemplo

El compose demo ya carga usuarios y productos. Para cargar las órdenes de ejemplo:

```bash
./scripts/seed-orders.sh
```

También puedes ejecutar todo el seed manualmente:

```bash
./scripts/seed-all.sh
```

El seed de órdenes crea:

```text
1 orden PENDING
1 orden CONFIRMED
1 orden CANCELLED
```

> Ejecuta `seed-orders.sh` una vez sobre una base vacía. Si lo repites, crea órdenes adicionales.

---

## 3. URLs

| Servicio | URL |
|---|---|
| Frontend | http://localhost:3000 |
| Users API | http://localhost:3001/api/v1 |
| Products API | http://localhost:8000/api/v1 |
| Orders API | http://localhost:8080/api/v1 |
| Users Health | http://localhost:3001/api/v1/health |
| Products Health | http://localhost:8000/health |
| Orders Health | http://localhost:8080/health |
| Swagger Products | http://localhost:8000/docs |

---

## 4. Usuarios de prueba

Todos usan la misma contraseña:

```text
ClaveSegura2026!
```

El código MFA de demostración es:

```text
123456
```

| Usuario | Rol | Correo | Uso |
|---|---|---|---|
| `jperez` | `ADMIN` | `jperez@example.com` | Gestión de usuarios y roles |
| `mgomez` | `CLIENTE` | `mgomez@example.com` | Carrito y pedidos |
| `lcastro` | `CLIENTE` | `lcastro@example.com` | Carrito y pedidos |
| `amendoza` | `OPERADOR` | `amendoza@example.com` | Gestión de productos |
| `rvera` | `RECAUDADOR` | `rvera@example.com` | Aceptar/rechazar órdenes |
| `cvega` | `CLIENTE + OPERADOR` | `cvega@example.com` | Prueba de doble rol |

> El ADMIN de esta demo es `jperez`, no el correo personal del autor.
>
> No se necesita Gmail ni SMTP real. Las cuentas del seed usan el código `123456`.

---

## 5. Login de prueba

```http
POST http://localhost:3001/api/v1/auth/login
Content-Type: application/json
```

```json
{
  "identifier": "jperez",
  "password": "ClaveSegura2026!"
}
```

Respuesta:

```json
{
  "requiresEmailCode": true,
  "challengeId": "UUID",
  "method": "demo"
}
```

Verificar:

```http
POST http://localhost:3001/api/v1/auth/email-code/verify
Content-Type: application/json
```

```json
{
  "challengeId": "UUID",
  "code": "123456"
}
```

Guardar el `accessToken`.

En Postman:

```text
Authorization → Bearer Token → pegar accessToken
```

También puedes importar las colecciones incluidas en `postman/`:

```text
postman/SecureShop Users.postman_collection.json
postman/SecureShop Productos.postman_collection.json
postman/SecureShop Order.postman_collection.json
```

Usan URLs completas y no requieren environments. Después del login debes copiar el `challengeId` al request de verificación y el `accessToken` a los requests con `PEGAR_ACCESS_TOKEN_*`. La guía está en `postman/README.md`.

---

## 6. Flujo rápido de demostración

> Para el detalle completo de Órdenes, con solicitudes, respuestas esperadas y pruebas, consulta [`docs/GUIA_DEMO_ORDERS.md`](docs/GUIA_DEMO_ORDERS.md).

### 6.1. Cliente

Login con `mgomez`.

Ver productos:

```http
GET http://localhost:8000/api/v1/products/available
Authorization: Bearer TOKEN_CLIENTE
```

Crear carrito:

```http
POST http://localhost:8080/api/v1/orders
Authorization: Bearer TOKEN_CLIENTE
Content-Type: application/json
```

```json
{
  "observations": "pedido de demostración",
  "items": [
    {
      "sku": "PROD-001",
      "quantity": 2
    },
    {
      "sku": "PROD-002",
      "quantity": 1
    }
  ]
}
```

Ver carrito:

```http
GET http://localhost:8080/api/v1/orders/cart
Authorization: Bearer TOKEN_CLIENTE
```

Checkout:

```http
POST http://localhost:8080/api/v1/orders/cart/checkout
Authorization: Bearer TOKEN_CLIENTE
```

### 6.2. Recaudador

Login con `rvera`.

Ver órdenes:

```http
GET http://localhost:8080/api/v1/orders
Authorization: Bearer TOKEN_RECAUDADOR
```

Aceptar:

```http
POST http://localhost:8080/api/v1/orders/UUID_DE_LA_ORDEN/accept
Authorization: Bearer TOKEN_RECAUDADOR
```

Rechazar:

```http
POST http://localhost:8080/api/v1/orders/UUID_DE_LA_ORDEN/reject
Authorization: Bearer TOKEN_RECAUDADOR
Content-Type: application/json
```

```json
{
  "reason": "Pago no confirmado"
}
```

La respuesta incluye el detalle de la orden y el registro de auditoría.

### 6.3. Operador

Login con `amendoza`.

Actualizar producto:

```http
PATCH http://localhost:8000/api/v1/products/3599259e-4f2b-450f-8c1d-1b583945be92
Authorization: Bearer TOKEN_OPERADOR
Content-Type: application/json
```

```json
{
  "stock": 25
}
```

### 6.4. Administrador

Login con `jperez`.

Listar usuarios:

```http
GET http://localhost:3001/api/v1/users
Authorization: Bearer TOKEN_ADMIN
```

Crear usuario:

```http
POST http://localhost:3001/api/v1/users
Authorization: Bearer TOKEN_ADMIN
Content-Type: application/json
```

```json
{
  "cedula": "0102030406",
  "nombres": "Usuario",
  "apellidos": "Demo",
  "fechaNacimiento": "1995-01-15",
  "email": "usuario.demo@example.com",
  "telefono": "0991234568",
  "estado": true,
  "roleId": "ID_DEL_ROL_CLIENTE"
}
```

> El ADMIN no puede modificar productos ni aceptar órdenes.

---

## 7. Ver auditoría

### Usuarios y roles

```bash
docker compose -f compose.engineer.yaml exec -T users-db psql -U users_app -d users_db -c "
SELECT action, actor_username, target_username, role_name, created_at
FROM audit_logs
ORDER BY created_at DESC;
"
```

### Órdenes

```bash
docker compose -f compose.engineer.yaml exec -T order-db sh -c '
MYSQL_PWD="OrderDemo2026!" mysql \
  --protocol=tcp -h 127.0.0.1 \
  -u order_app order_db \
  -e "SELECT actor_username, actor_role, action, previous_status,
             new_status, total, customer_username, reason, created_at
      FROM order_audit_logs
      ORDER BY created_at DESC;"
'
```

### Stock

```bash
docker compose -f compose.engineer.yaml exec -T product-db psql -U product_app -d product_db -c "
SELECT sku, stock FROM products ORDER BY sku;
"
```

---

## 8. Documentación de APIs

La lista completa de endpoints está en:

```text
docs/API_ENDPOINTS.md
```

Las colecciones Postman listas para importar están en:

```text
postman/
```

La guía completa de levantamiento, seeds, pruebas y endpoints de Órdenes está en:

```text
docs/GUIA_DEMO_ORDERS.md
```

## 8.1. Menú interactivo de base de datos

También puedes consultar usuarios, productos, órdenes y auditorías desde consola:

```bash
./db-menu.sh
```

El script detecta automáticamente si estás usando `compose.yaml` o `compose.engineer.yaml`.

Opciones del menú:

1. Abrir consola SQL interactiva.
2. Asignaciones usuario-rol.
3. Auditoría de órdenes.
4. Auditoría de stock del operador.
5. Auditoría de usuarios/roles.
6. Categorías.
7. Consultar stock por SKU.
8. Detalle de una orden/factura por UUID.
9. Estado de contenedores.
10. Llenar auditorías con datos de prueba.
11. Órdenes/facturas.
12. Productos espejo en Orders.
13. Productos y stock.
14. Relaciones producto-categoría.
15. Reservas de stock.
16. Resumen general.
17. Roles.
18. Usuarios espejo en Orders.
19. Usuarios y sus roles.
20. Ver tablas de las 3 bases.
21. Salir.

Para forzar un compose:

```bash
COMPOSE_FILE_OVERRIDE=compose.engineer.yaml ./db-menu.sh
```

---

## 9. Detener y reiniciar

Detener sin borrar datos:

```bash
docker compose -f compose.engineer.yaml down
```

Detener y borrar todos los datos:

```bash
docker compose -f compose.engineer.yaml down -v
```

Al volver a levantar, el seed crea otra vez los usuarios de prueba.

---

## 10. Puertos ocupados

Si algún puerto está ocupado, puedes cambiarlo:

```bash
DEMO_FRONTEND_PORT=3100 \
DEMO_USERS_PORT=3101 \
DEMO_PRODUCT_PORT=8100 \
DEMO_ORDER_PORT=8180 \
docker compose -f compose.engineer.yaml up --build -d
```

También puedes crear un archivo `.env.engineer`:

```env
DEMO_FRONTEND_PORT=3000
DEMO_USERS_PORT=3001
DEMO_PRODUCT_PORT=8000
DEMO_ORDER_PORT=8080
```

Y ejecutar:

```bash
docker compose -f compose.engineer.yaml --env-file .env.engineer up --build -d
```

---

## 11. Solución de problemas

### El seed termina con `Exited (0)`

Es correcto. Solo ejecuta la siembra.

### `orders` no levanta

Revisar:

```bash
docker compose -f compose.engineer.yaml logs orders
```

### `users` no levanta

Revisar:

```bash
docker compose -f compose.engineer.yaml logs users-seed
docker compose -f compose.engineer.yaml logs users
```

### Error de puerto ocupado

Cambiar los puertos con las variables `DEMO_*`.

### Quiero empezar desde cero

```bash
docker compose -f compose.engineer.yaml down -v
docker compose -f compose.engineer.yaml up --build -d
```

---

## 12. Nota de seguridad

Esta configuración es de demostración:

- Tiene contraseñas de base de datos de ejemplo.
- Tiene `JWT_SECRET` de ejemplo.
- Tiene token interno de ejemplo.
- El correo SMTP es ficticio.
- Las cuentas seed usan código demo `123456`.

Para producción se deben cambiar todos los secretos y desactivar el código demo.
