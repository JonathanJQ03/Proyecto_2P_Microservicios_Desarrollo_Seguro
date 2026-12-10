# SecureShop — Guía de demostración de Órdenes

Guía paso a paso para:

1. Levantar el entorno.
2. Ejecutar los seeds.
3. Autenticarse con usuarios de demostración.
4. Probar los endpoints de Órdenes.
5. Verificar stock, facturas y auditoría.

> **Solo demostración.** Todas las credenciales de esta guía pertenecen a cuentas `@example.com` del seed. No uses estas claves ni el código OTP fijo en producción.

---

## 1. Requisitos

- Docker con Docker Compose v2.
- `curl` para los ejemplos de terminal.
- Opcional: Postman para importar las colecciones de `postman/`.
- Opcional: `./db-menu.sh` para consultar las bases.

---

## 2. Levantar el entorno

### 2.1. Opción recomendada: compose del ingeniero

Desde la raíz del repositorio:

```bash
docker compose -f compose.engineer.yaml down -v
docker compose -f compose.engineer.yaml up --build -d
docker compose -f compose.engineer.yaml ps
```

Servicios esperados:

| Servicio | Puerto host | Estado esperado |
|---|---:|---|
| Frontend | `3000` | `Up` |
| Users API | `3001` | `Up (healthy)` |
| Products API | `8000` | `Up (healthy)` |
| Orders API | `8080` | `Up` |
| `users-seed` | — | `Exited (0)` |

`users-seed` termina con `Exited (0)` porque es un contenedor de una sola ejecución.

Verificar salud:

```bash
curl -sS http://localhost:3001/api/v1/health
curl -sS http://localhost:8000/health
curl -sS http://localhost:8080/health
```

Respuestas esperadas:

```json
{"status":"ok","service":"user-service","timestamp":"2026-12-10T14:47:56.221Z"}
```

```json
{"status":"ok","service":"product-service"}
```

```json
{"status":"ok","service":"order-service"}
```

### 2.2. Opción alternativa: compose estándar

```bash
cp .env.example .env
# Para demo local puedes usar .env.example tal cual.
# Para producción cambia contraseñas, JWT_SECRET, INTERNAL_SERVICE_TOKEN
# y desactiva DEMO_ACCESS_CODE.
docker compose up --build -d
./scripts/seed-all.sh
```

El `.env.example` ya incluye los usuarios de prueba `@example.com`, el OTP `123456` y `MAIL_FROM=demo@example.com`. No necesitas configurar un correo real para la demo.

En este compose, Orders usa el puerto `8081`:

```text
http://localhost:8081/api/v1
```

### 2.3. URLs de demostración

| Servicio | URL |
|---|---|
| Users API | `http://localhost:3001/api/v1` |
| Products API | `http://localhost:8000/api/v1` |
| Orders API, compose ingeniero | `http://localhost:8080/api/v1` |
| Orders API, compose desarrollo | `http://localhost:8081/api/v1` |
| Swagger Products | `http://localhost:8000/docs` |

---

## 3. Ejecutar los seeds

### 3.1. Compose del ingeniero

El compose del ingeniero ejecuta automáticamente el seed de Users y Products.

Luego cargar las órdenes de ejemplo:

```bash
./scripts/seed-orders.sh
```

Salida esperada, con UUID distintos en cada ejecución:

```text
Seed de órdenes completado.

Órdenes creadas:
  PENDING   -> UUID_ORDEN_PENDIENTE
  CONFIRMED -> UUID_ORDEN_CONFIRMADA
  CANCELLED -> UUID_ORDEN_CANCELADA
```

### 3.2. Compose estándar

```bash
./scripts/seed-all.sh
```

Este script ejecuta, en orden:

```text
1. Users: usuarios y roles
2. Products: categorías y productos
3. Orders: órdenes de ejemplo por API
```

### 3.3. Orden manual de seeds

```bash
# 1. Usuarios y roles
docker compose exec -T users node dist/database/seed.js

# 2. Productos y categorías
docker compose exec -T products python -m app.db.seed

# 3. Órdenes de ejemplo
./scripts/seed-orders.sh
```

### 3.4. Datos de órdenes creados

| Orden | Cliente | Items | Total | Estado final |
|---|---|---|---:|---|
| 1 | `mgomez` | `PROD-001` x1, `PROD-002` x2 | `1251.80` | `PENDING` |
| 2 | `mgomez` | `PROD-003` x1 | `65.00` | `CONFIRMED` |
| 3 | `mgomez` | `PROD-004` x1 | `95.50` | `CANCELLED` |

La segunda orden se acepta con `rvera` y la tercera se cancela con `mgomez`.

Auditorías generadas:

```text
ACCEPT        rvera    PENDING -> CONFIRMED
CLIENT_CANCEL mgomez   PENDING -> CANCELLED
```

### 3.5. Verificar los seeds

```bash
./db-menu.sh
```

Opciones recomendadas:

| Opción | Uso |
|---:|---|
| `3` | Auditoría de órdenes |
| `11` | Órdenes/facturas |
| `15` | Reservas de stock |
| `16` | Resumen general |

> `seed-orders.sh` está pensado para ejecutarse una vez sobre una base vacía. Si lo ejecutas varias veces, crea órdenes adicionales. Para reiniciar desde cero usa `down -v`.

---

## 4. Credenciales exclusivamente de demostración

Contraseña común:

```text
ClaveSegura2026!
```

Código OTP de demostración:

```text
123456
```

| Usuario | Rol | Correo | Uso en la demo |
|---|---|---|---|
| `jperez` | `ADMIN` | `jperez@example.com` | Gestiona Users; no crea ni acepta órdenes |
| `mgomez` | `CLIENTE` | `mgomez@example.com` | Crea carrito, checkout y consulta sus facturas |
| `lcastro` | `CLIENTE` | `lcastro@example.com` | Cliente adicional |
| `amendoza` | `OPERADOR` | `amendoza@example.com` | Gestiona Products y stock |
| `rvera` | `RECAUDADOR` | `rvera@example.com` | Lista, acepta, rechaza y cambia estados |
| `cvega` | `CLIENTE + OPERADOR` | `cvega@example.com` | Puede comprar y gestionar Products |

> Los usuarios `@example.com` usan el código demo `123456`. Las cuentas reales configuradas fuera del seed usan MFA por correo real.

### 4.1. Variables para los ejemplos

Para el compose del ingeniero:

```bash
export USERS_BASE="http://localhost:3001/api/v1"
export ORDERS_BASE="http://localhost:8080/api/v1"
```

Para el compose de desarrollo:

```bash
export USERS_BASE="http://localhost:3001/api/v1"
export ORDERS_BASE="http://localhost:8081/api/v1"
```

Después del login pega los tokens:

```bash
export TOKEN_CLIENTE="PEGAR_ACCESS_TOKEN_CLIENTE"
export TOKEN_RECAUDADOR="PEGAR_ACCESS_TOKEN_RECAUDADOR"
```

---

## 5. Autenticación

### 5.1. Login del cliente

```bash
curl -sS -X POST "$USERS_BASE/auth/login" \
  -H "Content-Type: application/json" \
  -d '{
    "identifier": "mgomez",
    "password": "ClaveSegura2026!"
  }'
```

Respuesta esperada:

```json
{
  "requiresEmailCode": true,
  "challengeId": "UUID_CHALLENGE",
  "method": "demo"
}
```

### 5.2. Verificar OTP del cliente

```bash
curl -sS -X POST "$USERS_BASE/auth/email-code/verify" \
  -H "Content-Type: application/json" \
  -d '{
    "challengeId": "PEGAR_CHALLENGE_ID",
    "code": "123456"
  }'
```

Respuesta esperada:

```json
{
  "accessToken": "eyJ...",
  "tokenType": "Bearer",
  "expiresIn": 900,
  "user": {
    "id": "UUID_CLIENTE",
    "username": "mgomez",
    "email": "mgomez@example.com",
    "roles": ["CLIENTE"]
  }
}
```

Guardar el `accessToken` en `TOKEN_CLIENTE`.

### 5.3. Login del recaudador

Repetir el login y la verificación con:

```json
{
  "identifier": "rvera",
  "password": "ClaveSegura2026!"
}
```

Guardar el token en `TOKEN_RECAUDADOR`.

> El token dura 15 minutos. Si recibes `429`, espera 60 segundos. El login tiene rate limit de 5 intentos por minuto.

### 5.4. Alternativa con Postman

Importar:

```text
postman/SecureShop Users.postman_collection.json
postman/SecureShop Order.postman_collection.json
```

En Postman:

1. Ejecutar `1.1 Login CLIENTE`.
2. Copiar `challengeId` a `1.2 Verificar OTP CLIENTE`.
3. Copiar `accessToken` a los requests con `PEGAR_ACCESS_TOKEN_CLIENTE`.
4. Repetir con `rvera` para el token del recaudador.

La guía de Postman está en [`postman/README.md`](../postman/README.md).

---

## 6. Endpoints de Órdenes

Base URL:

```text
http://localhost:8080/api/v1
```

En desarrollo:

```text
http://localhost:8081/api/v1
```

### 6.1. Roles

| Acción | CLIENTE | OPERADOR | RECAUDADOR | ADMIN |
|---|---:|---:|---:|---:|
| Crear carrito | Sí | No | No | No |
| Ver su propia orden | Sí | No | Sí | No |
| Listar todas las órdenes | No | No | Sí | No |
| Aceptar/rechazar | No | No | Sí | No |
| Cambiar estado | No | No | Sí | No |
| Ver factura propia | Sí | No | Sí | No |
| Ver factura cancelada | No | No | Sí | No |
| Gestionar usuarios | No | No | No | Sí |
| Gestionar productos | No | Sí | No | No |

`ADMIN` no crea ni acepta órdenes. `userId` se obtiene del JWT, nunca del body.

---

## 7. Flujo del cliente

> Los ejemplos muestran los campos principales. Jackson puede devolver los campos en otro orden y agregar campos calculados como `version`, `remainingStock` o `audit`.

### 7.1. Crear carrito

```bash
curl -sS -X POST "$ORDERS_BASE/orders" \
  -H "Authorization: Bearer $TOKEN_CLIENTE" \
  -H "Content-Type: application/json" \
  -d '{
    "observations": "Pedido demo",
    "items": [
      { "sku": "PROD-001", "quantity": 1 },
      { "sku": "PROD-002", "quantity": 2 }
    ]
  }'
```

Respuesta esperada `201`:

```json
{
  "message": "Pedido guardado en el carrito y stock apartado correctamente",
  "order": {
    "id": "UUID_CARRITO",
    "userId": "UUID_CLIENTE",
    "status": "CART",
    "observations": "Pedido demo",
    "total": 1251.80,
    "items": [
      {
        "id": "UUID_ITEM_1",
        "productId": "UUID_PROD_001",
        "productName": "Laptop Lenovo ThinkPad",
        "productSku": "PROD-001",
        "unitPrice": 1200.00,
        "quantity": 1,
        "subtotal": 1200.00,
        "remainingStock": 8
      },
      {
        "id": "UUID_ITEM_2",
        "productId": "UUID_PROD_002",
        "productName": "Mouse Inalámbrico",
        "productSku": "PROD-002",
        "unitPrice": 25.90,
        "quantity": 2,
        "subtotal": 51.80,
        "remainingStock": 46
      }
    ],
    "version": 1,
    "createdAt": "2026-12-10T14:41:22Z",
    "updatedAt": "2026-12-10T14:41:22Z"
  },
  "audit": null
}
```

> El orden de los campos JSON puede variar. Lo importante es el estado `CART` y el stock reservado. `remainingStock` depende del stock real; con los seeds de órdenes ya cargados los valores son aproximadamente 8 y 46. También puedes identificar el producto con `productId` en lugar de `sku`.

### 7.2. Consultar carrito actual

```bash
curl -sS "$ORDERS_BASE/orders/cart" \
  -H "Authorization: Bearer $TOKEN_CLIENTE"
```

Respuesta esperada `200`: mismo formato de orden con `status: "CART"`.

Si no hay carrito:

```json
{
  "status": 404,
  "error": "Not Found",
  "message": "El carrito está vacío",
  "path": "/api/v1/orders/cart",
  "fieldErrors": {}
}
```

### 7.3. Agregar producto al carrito

```bash
curl -sS -X POST "$ORDERS_BASE/orders/cart/items" \
  -H "Authorization: Bearer $TOKEN_CLIENTE" \
  -H "Content-Type: application/json" \
  -d '{
    "sku": "PROD-003",
    "quantity": 1
  }'
```

Respuesta esperada `201`:

```json
{
  "message": "Producto agregado o actualizado en el carrito correctamente",
  "order": {
    "status": "CART",
    "total": 1316.80
  },
  "audit": null
}
```

Si el SKU ya existe en el carrito, se suma la cantidad.

### 7.4. Quitar cantidad por SKU

```bash
curl -sS -X POST "$ORDERS_BASE/orders/cart/items/remove" \
  -H "Authorization: Bearer $TOKEN_CLIENTE" \
  -H "Content-Type: application/json" \
  -d '{
    "sku": "PROD-003",
    "quantity": 1
  }'
```

Respuesta esperada `200`:

```json
{
  "message": "Producto eliminado del carrito y stock liberado correctamente",
  "order": {
    "status": "CART"
  },
  "audit": {
    "action": "CART_ITEM_REMOVED",
    "actorUsername": "mgomez",
    "actorRole": "CLIENTE",
    "previousStatus": "CART",
    "newStatus": "CART"
  }
}
```

Si la cantidad a eliminar supera la cantidad del carrito:

```json
{
  "status": 409,
  "error": "Conflict",
  "message": "La cantidad a eliminar supera la cantidad en el carrito. Revisa la cantidad de productos."
}
```

### 7.5. Quitar item por `itemId`

```bash
curl -sS -X DELETE "$ORDERS_BASE/orders/cart/items/PEGAR_ITEM_ID" \
  -H "Authorization: Bearer $TOKEN_CLIENTE"
```

Respuesta esperada `200`:

```json
{
  "message": "Producto eliminado del carrito y stock liberado correctamente",
  "order": {
    "status": "CART"
  },
  "audit": null
}
```

### 7.6. Checkout

```bash
curl -sS -X POST "$ORDERS_BASE/orders/cart/checkout" \
  -H "Authorization: Bearer $TOKEN_CLIENTE"
```

Respuesta esperada `200`:

```json
{
  "message": "Compra confirmada correctamente",
  "order": {
    "id": "UUID_ORDEN",
    "status": "PENDING",
    "total": 1251.80,
    "items": []
  },
  "audit": null
}
```

La orden pasa de `CART` a `PENDING` y queda visible para el recaudador.

### 7.7. Crear y confirmar en un solo paso

```bash
curl -sS -X POST "$ORDERS_BASE/orders?checkout=true" \
  -H "Authorization: Bearer $TOKEN_CLIENTE" \
  -H "Content-Type: application/json" \
  -d '{
    "observations": "Pedido directo demo",
    "items": [
      { "sku": "PROD-005", "quantity": 1 }
    ]
  }'
```

Respuesta esperada `201`:

```json
{
  "message": "Pedido creado y stock descontado correctamente",
  "order": {
    "status": "PENDING",
    "total": 89.99
  },
  "audit": null
}
```

### 7.8. Ver carrito o pedido por ID

```bash
curl -sS "$ORDERS_BASE/orders/cart/PEGAR_ORDER_ID" \
  -H "Authorization: Bearer $TOKEN_CLIENTE"
```

Respuesta esperada `200`: orden completa. El cliente solo puede consultar sus propias órdenes.

### 7.9. Ver factura

```bash
curl -sS "$ORDERS_BASE/orders/PEGAR_ORDER_ID/invoice" \
  -H "Authorization: Bearer $TOKEN_CLIENTE"
```

Respuesta esperada para una orden `PENDING`:

```json
{
  "invoiceId": "UUID_ORDEN",
  "invoiceNumber": "FAC-2026-ABC12345",
  "orderId": "UUID_ORDEN",
  "status": "EN ESPERA",
  "statusCode": "PENDING",
  "issuedAt": "2026-12-10T14:41:22.026211Z",
  "updatedAt": "2026-12-10T14:41:22.232880Z",
  "customer": {
    "id": "UUID_CLIENTE",
    "username": "mgomez",
    "email": "mgomez@example.com"
  },
  "items": [
    {
      "productId": "UUID_PROD_001",
      "productName": "Laptop Lenovo ThinkPad",
      "productSku": "PROD-001",
      "quantity": 1,
      "unitPrice": 1200.00,
      "subtotal": 1200.00
    },
    {
      "productId": "UUID_PROD_002",
      "productName": "Mouse Inalámbrico",
      "productSku": "PROD-002",
      "quantity": 2,
      "unitPrice": 25.90,
      "subtotal": 51.80
    }
  ],
  "subtotal": 1251.80,
  "tax": 0.00,
  "total": 1251.80,
  "observations": "SEED-DEMO PENDING",
  "acceptedBy": null,
  "acceptedAt": null,
  "rejectedBy": null,
  "rejectedAt": null,
  "rejectionReason": null
}
```

El campo `status` es el estado legible para el usuario; `statusCode` es el estado interno.

### 7.10. Vaciar carrito o cancelar factura pendiente

```bash
curl -sS -X DELETE "$ORDERS_BASE/orders/cart" \
  -H "Authorization: Bearer $TOKEN_CLIENTE"
```

Si existe un carrito `CART`, respuesta esperada:

```json
{
  "message": "Carrito eliminado y stock liberado correctamente",
  "order": null,
  "audit": {
    "action": "CART_CLEARED",
    "actorUsername": "mgomez",
    "previousStatus": "CART",
    "newStatus": "CANCELLED"
  }
}
```

Si no hay carrito pero existe una factura `PENDING`, respuesta esperada:

```json
{
  "message": "Factura cancelada correctamente y stock liberado",
  "order": {
    "status": "CANCELLED"
  },
  "audit": {
    "action": "CLIENT_CANCEL",
    "actorUsername": "mgomez",
    "previousStatus": "PENDING",
    "newStatus": "CANCELLED"
  }
}
```

El cliente ya no puede consultar la factura cancelada. El recaudador sí puede.

---

## 8. Flujo del recaudador

### 8.1. Listar órdenes

```bash
curl -sS "$ORDERS_BASE/orders?page=0&size=20&sort=createdAt,desc" \
  -H "Authorization: Bearer $TOKEN_RECAUDADOR"
```

Respuesta esperada `200`:

```json
{
  "content": [
    {
      "id": "UUID_ORDEN_PENDIENTE",
      "userId": "UUID_CLIENTE",
      "status": "PENDING",
      "observations": "SEED-DEMO PENDING",
      "total": 1251.80,
      "items": [
        {
          "id": "UUID_ITEM_1",
          "productId": "UUID_PROD_001",
          "productName": "Laptop Lenovo ThinkPad",
          "productSku": "PROD-001",
          "quantity": 1,
          "unitPrice": 1200.00,
          "subtotal": 1200.00,
          "remainingStock": 9
        },
        {
          "id": "UUID_ITEM_2",
          "productId": "UUID_PROD_002",
          "productName": "Mouse Inalámbrico",
          "productSku": "PROD-002",
          "quantity": 2,
          "unitPrice": 25.90,
          "subtotal": 51.80,
          "remainingStock": 48
        }
      ],
      "version": 2,
      "createdAt": "2026-12-10T14:41:22.026211Z",
      "updatedAt": "2026-12-10T14:41:22.232880Z"
    }
  ],
  "totalElements": 3,
  "totalPages": 1,
  "number": 0,
  "size": 20,
  "first": true,
  "last": true
}
```

Incluye órdenes `CANCELLED`; el cliente no puede listarlas.

### 8.2. Ver orden por ID

```bash
curl -sS "$ORDERS_BASE/orders/PEGAR_ORDER_ID" \
  -H "Authorization: Bearer $TOKEN_RECAUDADOR"
```

Respuesta esperada `200`: orden completa.

### 8.3. Ver factura

```bash
curl -sS "$ORDERS_BASE/orders/PEGAR_ORDER_ID/invoice" \
  -H "Authorization: Bearer $TOKEN_RECAUDADOR"
```

Para una orden `CONFIRMED`, los campos relevantes cambian a:

```json
{
  "status": "ACEPTADA",
  "statusCode": "CONFIRMED",
  "acceptedBy": "rvera",
  "acceptedAt": "2026-12-10T14:41:22.864302Z",
  "rejectedBy": null,
  "rejectedAt": null,
  "rejectionReason": null
}
```

### 8.4. Aceptar orden

```bash
curl -sS -X POST "$ORDERS_BASE/orders/PEGAR_ORDER_ID/accept" \
  -H "Authorization: Bearer $TOKEN_RECAUDADOR" \
  -H "X-Request-Id: demo-accept-001"
```

No envía body. La orden debe estar `PENDING`.

Respuesta esperada `200`:

```json
{
  "message": "Orden aceptada y auditoría registrada correctamente",
  "order": {
    "id": "UUID_ORDEN",
    "status": "CONFIRMED",
    "total": 1251.80,
    "items": []
  },
  "audit": {
    "id": "UUID_AUDITORIA",
    "orderId": "UUID_ORDEN",
    "actorId": "UUID_RVERA",
    "actorUsername": "rvera",
    "actorRole": "RECAUDADOR",
    "action": "ACCEPT",
    "previousStatus": "PENDING",
    "newStatus": "CONFIRMED",
    "total": 1251.80,
    "customerId": "UUID_MGOMEZ",
    "customerUsername": "mgomez",
    "reason": null,
    "createdAt": "2026-12-10T14:41:22.864302Z"
  }
}
```

El recaudador no puede aceptar su propia orden. En ese caso responde `403`.

### 8.5. Rechazar orden

```bash
curl -sS -X POST "$ORDERS_BASE/orders/PEGAR_ORDER_ID/reject" \
  -H "Authorization: Bearer $TOKEN_RECAUDADOR" \
  -H "Content-Type: application/json" \
  -H "X-Request-Id: demo-reject-001" \
  -d '{
    "reason": "Pago no confirmado"
  }'
```

Respuesta esperada `200`:

```json
{
  "message": "Orden rechazada, stock liberado y auditoría registrada correctamente",
  "order": {
    "status": "CANCELLED"
  },
  "audit": {
    "action": "REJECT",
    "actorUsername": "rvera",
    "actorRole": "RECAUDADOR",
    "previousStatus": "PENDING",
    "newStatus": "CANCELLED",
    "reason": "Pago no confirmado",
    "customerUsername": "mgomez"
  }
}
```

El stock reservado se libera y la factura queda como `RECHAZADA`.

### 8.6. Cambiar estado

```bash
curl -sS -X PATCH "$ORDERS_BASE/orders/PEGAR_ORDER_ID/status" \
  -H "Authorization: Bearer $TOKEN_RECAUDADOR" \
  -H "Content-Type: application/json" \
  -H "X-Request-Id: demo-status-001" \
  -d '{
    "status": "COMPLETED"
  }'
```

Respuesta esperada `200`:

```json
{
  "message": "Estado de la orden actualizado y auditoría registrada correctamente",
  "order": {
    "status": "COMPLETED"
  },
  "audit": {
    "action": "STATUS_CHANGE",
    "actorUsername": "rvera",
    "actorRole": "RECAUDADOR",
    "previousStatus": "CONFIRMED",
    "newStatus": "COMPLETED"
  }
}
```

No se puede cambiar el estado de un carrito `CART`.

---

## 9. Estados y errores

### 9.1. Estados de factura

| Estado interno | Estado legible | Significado |
|---|---|---|
| `CART` | `CARRITO` | Carrito en edición |
| `PENDING` | `EN ESPERA` | Checkout realizado, pendiente de revisión |
| `CONFIRMED` | `ACEPTADA` | Aceptada por el recaudador |
| `COMPLETED` | `COMPLETADA` | Orden completada |
| `CANCELLED` | `RECHAZADA` | Rechazada o cancelada; stock liberado |

### 9.2. Errores esperados

| Código | Cuándo ocurre | Ejemplo |
|---:|---|---|
| `401` | Falta token o es inválido | `Se requiere un token Bearer` |
| `403` | Rol sin permiso | Cliente intenta listar todas las órdenes |
| `403` | Autoaprobación | Recaudador intenta aceptar su propia orden |
| `403` | Factura cancelada consultada por cliente | Solo el recaudador puede verla |
| `404` | Carrito vacío u orden inexistente | `El carrito está vacío` |
| `409` | Estado inválido | Aceptar una orden que no está `PENDING` |
| `409` | Stock insuficiente | La reserva supera el stock disponible |
| `429` | Rate limit de login | Esperar 60 segundos |

Ejemplo de error RBAC:

```bash
curl -sS "$ORDERS_BASE/orders?page=0&size=20" \
  -H "Authorization: Bearer $TOKEN_CLIENTE"
```

Respuesta esperada `403`:

```json
{
  "status": 403,
  "error": "Forbidden",
  "message": "Solo un usuario con rol RECAUDADOR puede gestionar órdenes",
  "path": "/api/v1/orders",
  "fieldErrors": {}
}
```

---

## 10. Pruebas

### 10.1. Pruebas con Postman

Importar las colecciones:

```text
postman/SecureShop Users.postman_collection.json
postman/SecureShop Productos.postman_collection.json
postman/SecureShop Order.postman_collection.json
```

Flujo recomendado:

1. Login de `mgomez` y verificación OTP.
2. `2.1 Crear carrito`.
3. `2.8 Checkout`.
4. Login de `rvera` y verificación OTP.
5. `3.1 Listar órdenes`.
6. Copiar el ID de la orden `PENDING`.
7. `3.4 Aceptar orden`.
8. `2.9 Ver factura` con el token del cliente.

La colección `SecureShop Order` incluye además una carpeta `04 - Pruebas RBAC`.

### 10.2. Pruebas rápidas con curl

Health:

```bash
curl -sS http://localhost:3001/api/v1/health
curl -sS http://localhost:8000/health
curl -sS http://localhost:8080/health
```

Listar órdenes como recaudador:

```bash
curl -sS "$ORDERS_BASE/orders?page=0&size=20&sort=createdAt,desc" \
  -H "Authorization: Bearer $TOKEN_RECAUDADOR"
```

Ver factura como cliente:

```bash
curl -sS "$ORDERS_BASE/orders/PEGAR_ORDER_ID/invoice" \
  -H "Authorization: Bearer $TOKEN_CLIENTE"
```

Verificar `403` de cliente al listar órdenes:

```bash
curl -sS -o /tmp/orders-rbac.json -w 'HTTP %{http_code}\n' \
  "$ORDERS_BASE/orders?page=0&size=20" \
  -H "Authorization: Bearer $TOKEN_CLIENTE"
cat /tmp/orders-rbac.json
```

Resultado esperado:

```text
HTTP 403
```

### 10.3. Verificar stock

```bash
docker compose -f compose.engineer.yaml exec -T product-db psql \
  -U product_app -d product_db -c "
SELECT sku, stock
FROM products
ORDER BY sku;
"
```

### 10.4. Verificar reservas

```bash
docker compose -f compose.engineer.yaml exec -T product-db psql \
  -U product_app -d product_db -c "
SELECT order_id, product_sku, quantity, status, expires_at
FROM stock_reservations
ORDER BY created_at DESC;
"
```

### 10.5. Verificar auditoría de órdenes

No existe endpoint público de auditoría. Se consulta directamente en la base:

```bash
docker compose -f compose.engineer.yaml exec -T order-db sh -c '
MYSQL_PWD="$MYSQL_PASSWORD" mysql \
  --protocol=tcp -h 127.0.0.1 \
  -u "$MYSQL_USER" "$MYSQL_DATABASE" \
  -e "SELECT actor_username, actor_role, action, previous_status,
             new_status, total, customer_username, reason, request_id, created_at
      FROM order_audit_logs
      ORDER BY created_at DESC;"
'
```

### 10.6. Checklist de aceptación

| Prueba | Resultado esperado |
|---|---|
| Cliente crea carrito | `201`, estado `CART` |
| Cliente hace checkout | `200`, estado `PENDING` |
| Recaudador lista órdenes | `200`, incluye `PENDING` |
| Recaudador acepta orden | `200`, estado `CONFIRMED` |
| Factura del cliente | `status: "ACEPTADA"` |
| Cliente lista todas las órdenes | `403` |
| Admin intenta crear orden | `403` |
| Recaudador rechaza orden | `200`, estado `CANCELLED` |
| Cliente consulta factura cancelada | `403` |
| Recaudador consulta factura cancelada | `200`, `status: "RECHAZADA"` |
| Auditoría | Registros en `order_audit_logs` |

---

## 11. Reiniciar la demostración

```bash
docker compose -f compose.engineer.yaml down -v
docker compose -f compose.engineer.yaml up --build -d
./scripts/seed-orders.sh
```

Esto elimina las bases y vuelve a crear usuarios, productos y órdenes de ejemplo.

---

## 12. Referencias

- [`README.md`](../README.md) — despliegue general.
- [`README_INGE.md`](../README_INGE.md) — guía del ingeniero.
- [`docs/API_ENDPOINTS.md`](API_ENDPOINTS.md) — referencia completa de endpoints.
- [`postman/README.md`](../postman/README.md) — uso de las colecciones Postman.
- [`scripts/seed-orders.sh`](../scripts/seed-orders.sh) — seed de órdenes.
