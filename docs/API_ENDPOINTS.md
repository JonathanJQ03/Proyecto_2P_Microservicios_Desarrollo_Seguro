# SecureShop — Documentación de APIs

Documentación de los endpoints implementados en los microservicios.

> En el compose de demostración (`compose.engineer.yaml`), Orders usa el puerto `8080`.
>
> Si estás usando el compose de desarrollo y Orders está en `8081`, cambia `8080` por `8081`.

---

# 1. URLs base

| Servicio | URL base |
|---|---|
| Users | `http://localhost:3001/api/v1` |
| Products | `http://localhost:8000/api/v1` |
| Orders | `http://localhost:8080/api/v1` |

Health:

| Servicio | URL |
|---|---|
| Users | `http://localhost:3001/api/v1/health` |
| Products | `http://localhost:8000/health` |
| Orders | `http://localhost:8080/health` |

Swagger de Products:

```text
http://localhost:8000/docs
```

---

# 2. Usuarios demo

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

---

# 3. Autenticación

## 3.1. Login

```http
POST http://localhost:3001/api/v1/auth/login
Content-Type: application/json
```

```json
{
  "identifier": "mgomez",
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

## 3.2. Verificar código OTP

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

Respuesta:

```json
{
  "accessToken": "eyJ...",
  "tokenType": "Bearer",
  "expiresIn": 900,
  "user": {
    "id": "UUID",
    "username": "mgomez",
    "email": "mgomez@example.com",
    "roles": ["CLIENTE"]
  }
}
```

## 3.3. Perfil autenticado

```http
GET http://localhost:3001/api/v1/auth/me
Authorization: Bearer TOKEN
```

## 3.4. Logout

```http
POST http://localhost:3001/api/v1/auth/logout
Authorization: Bearer TOKEN
```

## 3.5. Google

| Método | URL | Uso |
|---|---|---|
| `GET` | `http://localhost:3001/api/v1/auth/google` | Iniciar login con Google |
| `GET` | `http://localhost:3001/api/v1/auth/google/callback` | Callback de Google |
| `POST` | `http://localhost:3001/api/v1/auth/google/complete` | Completar login |
| `POST` | `http://localhost:3001/api/v1/auth/google/register` | Registro con Google |

Para la demo no se usa Google.

---

# 4. Users

> Todos los endpoints administrativos de Users son solo para `ADMIN`.
>
> `OPERADOR`, `RECAUDADOR` y `CLIENTE` no pueden acceder a Users.

| Método | URL | Rol | Uso |
|---|---|---|---|
| `POST` | `http://localhost:3001/api/v1/users/register` | Público | Registro público como CLIENTE |
| `POST` | `http://localhost:3001/api/v1/users` | ADMIN | Crear usuario |
| `POST` | `http://localhost:3001/api/v1/users/username-preview` | ADMIN | Previsualizar username |
| `GET` | `http://localhost:3001/api/v1/users` | ADMIN | Listar usuarios |
| `GET` | `http://localhost:3001/api/v1/users/cedula/{cedula}` | ADMIN | Buscar por cédula |
| `GET` | `http://localhost:3001/api/v1/users/me` | Autenticado | Perfil propio |
| `PATCH` | `http://localhost:3001/api/v1/users/me` | Autenticado | Editar perfil propio |
| `PATCH` | `http://localhost:3001/api/v1/users/me/password` | Autenticado | Cambiar contraseña propia |
| `GET` | `http://localhost:3001/api/v1/users/{id}` | ADMIN | Ver usuario |
| `GET` | `http://localhost:3001/api/v1/users/{id}/avatar` | ADMIN | Ver avatar |
| `PATCH` | `http://localhost:3001/api/v1/users/{id}` | ADMIN | Actualizar usuario |
| `PATCH` | `http://localhost:3001/api/v1/users/{id}/password` | ADMIN | Resetear contraseña |
| `DELETE` | `http://localhost:3001/api/v1/users/{id}` | ADMIN | Eliminar usuario |

## Crear usuario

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
  "roleId": "UUID_DEL_ROL"
}
```

## Cambiar contraseña propia

```http
PATCH http://localhost:3001/api/v1/users/me/password
Authorization: Bearer TOKEN
Content-Type: application/json
```

```json
{
  "currentPassword": "ClaveSegura2026!",
  "password": "NuevaClaveSegura2026!",
  "confirmPassword": "NuevaClaveSegura2026!"
}
```

---

# 5. Roles

Solo `ADMIN`.

| Método | URL | Uso |
|---|---|---|
| `POST` | `http://localhost:3001/api/v1/roles` | Crear rol |
| `GET` | `http://localhost:3001/api/v1/roles` | Listar roles |
| `GET` | `http://localhost:3001/api/v1/roles/summary` | Resumen de roles con cantidad de usuarios |
| `GET` | `http://localhost:3001/api/v1/roles/{id}` | Ver rol |
| `PATCH` | `http://localhost:3001/api/v1/roles/{id}` | Actualizar rol |
| `DELETE` | `http://localhost:3001/api/v1/roles/{id}` | Eliminar rol |

Crear rol:

```json
{
  "rol": "RECAUDADOR",
  "estado": true
}
```

---

# 6. Asignación de roles

Solo `ADMIN`.

| Método | URL | Uso |
|---|---|---|
| `POST` | `http://localhost:3001/api/v1/user-roles` | Asignar rol |
| `GET` | `http://localhost:3001/api/v1/user-roles/user/{userId}` | Ver roles del usuario |
| `PATCH` | `http://localhost:3001/api/v1/user-roles/{userId}/{roleId}` | Actualizar asignación |
| `DELETE` | `http://localhost:3001/api/v1/user-roles/{userId}/{roleId}` | Retirar rol |

Asignar:

```http
POST http://localhost:3001/api/v1/user-roles
Authorization: Bearer TOKEN_ADMIN
Content-Type: application/json
```

```json
{
  "userId": "UUID_USUARIO",
  "roleId": "UUID_ROL"
}
```

Actualizar:

```json
{
  "roleId": "UUID_ROL",
  "estado": false
}
```

---

# 7. Módulos y menús

Solo `ADMIN`.

## Módulos

| Método | URL | Uso |
|---|---|---|
| `POST` | `http://localhost:3001/api/v1/modulos` | Crear módulo |
| `GET` | `http://localhost:3001/api/v1/modulos` | Listar módulos |
| `GET` | `http://localhost:3001/api/v1/modulos/{id}` | Ver módulo |
| `PATCH` | `http://localhost:3001/api/v1/modulos/{id}` | Actualizar módulo |
| `DELETE` | `http://localhost:3001/api/v1/modulos/{id}` | Eliminar módulo |

## Menús

| Método | URL | Uso |
|---|---|---|
| `GET` | `http://localhost:3001/api/v1/modulos/{moduloId}/menus` | Listar menús |
| `GET` | `http://localhost:3001/api/v1/modulos/{moduloId}/menus/{id}` | Ver menú |
| `POST` | `http://localhost:3001/api/v1/modulos/{moduloId}/menus` | Crear menú |
| `PATCH` | `http://localhost:3001/api/v1/modulos/{moduloId}/menus/{id}` | Actualizar menú |
| `DELETE` | `http://localhost:3001/api/v1/modulos/{moduloId}/menus/{id}` | Eliminar menú |
| `GET` | `http://localhost:3001/api/v1/menus/mis-roles` | Menús del usuario autenticado |
| `GET` | `http://localhost:3001/api/v1/roles/{roleId}/menu` | Menú de un rol |

## Módulos por rol

| Método | URL | Uso |
|---|---|---|
| `POST` | `http://localhost:3001/api/v1/roles/{roleId}/modulos` | Asignar módulo |
| `GET` | `http://localhost:3001/api/v1/roles/{roleId}/modulos` | Ver módulos del rol |
| `PATCH` | `http://localhost:3001/api/v1/roles/{roleId}/modulos/{moduloId}` | Actualizar asignación |
| `DELETE` | `http://localhost:3001/api/v1/roles/{roleId}/modulos/{moduloId}` | Retirar módulo |

---

# 8. Products

## Lectura

Cualquier usuario autenticado.

| Método | URL | Uso |
|---|---|---|
| `GET` | `http://localhost:8000/api/v1/products/` | Lista resumida de productos |
| `GET` | `http://localhost:8000/api/v1/products/available` | Solo productos con stock |
| `GET` | `http://localhost:8000/api/v1/products/{id}` | Detalle completo |

Lista resumida:

```json
[
  {
    "sku": "PROD-001",
    "nombre": "Laptop Lenovo ThinkPad",
    "precio_venta": "1200.00",
    "stock": 10
  }
]
```

## Escritura

Solo `OPERADOR`.

| Método | URL | Uso |
|---|---|---|
| `GET` | `http://localhost:8000/api/v1/products/operator/stock` | Stock con alerta de reposición |
| `POST` | `http://localhost:8000/api/v1/products/operator/restock` | Agregar stock por SKU |
| `POST` | `http://localhost:8000/api/v1/products/operator/restock/bulk` | Agregar stock a varios SKU |
| `POST` | `http://localhost:8000/api/v1/products/` | Crear producto |
| `PATCH` | `http://localhost:8000/api/v1/products/{id}` | Actualizar producto |
| `DELETE` | `http://localhost:8000/api/v1/products/{id}` | Eliminar producto |

### Listar stock para operador

```http
GET http://localhost:8000/api/v1/products/operator/stock
Authorization: Bearer TOKEN_OPERADOR
```

Si el stock es `<= 3`, responde:

```json
{
  "sku": "PROD-004",
  "nombre": "Router WiFi 6",
  "precio_venta": "95.50",
  "stock": 2,
  "stock_minimo": 3,
  "low_stock": true,
  "alert": "Se debe llenar el stock"
}
```

### Reponer stock por SKU

```http
POST http://localhost:8000/api/v1/products/operator/restock
Authorization: Bearer TOKEN_OPERADOR
Content-Type: application/json
```

```json
{
  "sku": "PROD-003",
  "quantity": 5
}
```

Respuesta:

```json
{
  "sku": "PROD-003",
  "nombre": "Teclado Mecánico",
  "previous_stock": 30,
  "added": 5,
  "new_stock": 35,
  "low_stock": false,
  "alert": null,
  "message": "Stock actualizado para PROD-003: 30 -> 35"
}
```

### Reponer stock masivo

```http
POST http://localhost:8000/api/v1/products/operator/restock/bulk
Authorization: Bearer TOKEN_OPERADOR
Content-Type: application/json
```

```json
{
  "items": [
    {
      "sku": "PROD-001",
      "quantity": 2
    },
    {
      "sku": "PROD-002",
      "quantity": 10
    }
  ]
}
```

Cada movimiento queda en `product_audit_logs`.

Crear:

```http
POST http://localhost:8000/api/v1/products/
Authorization: Bearer TOKEN_OPERADOR
Content-Type: application/json
```

```json
{
  "sku": "PROD-100",
  "nombre": "Monitor LG 27",
  "descripcion": "Monitor IPS Full HD",
  "marca": "LG",
  "precio_venta": 249.99,
  "stock": 15,
  "stock_minimo": 3,
  "estado": true
}
```

Actualizar stock:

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

---

# 9. Categorías y relaciones

## Categorías

| Método | URL | Rol | Uso |
|---|---|---|---|
| `POST` | `http://localhost:8000/api/v1/categories/` | OPERADOR | Crear |
| `GET` | `http://localhost:8000/api/v1/categories/` | Autenticado | Listar |
| `GET` | `http://localhost:8000/api/v1/categories/{id}` | Autenticado | Ver |
| `PATCH` | `http://localhost:8000/api/v1/categories/{id}` | OPERADOR | Actualizar |
| `DELETE` | `http://localhost:8000/api/v1/categories/{id}` | OPERADOR | Eliminar |

## Producto-categoría

| Método | URL | Rol | Uso |
|---|---|---|---|
| `POST` | `http://localhost:8000/api/v1/product-categories/` | OPERADOR | Asignar categoría |
| `GET` | `http://localhost:8000/api/v1/product-categories/` | Autenticado | Listar relaciones |
| `GET` | `http://localhost:8000/api/v1/product-categories/by-product/{product_id}` | Autenticado | Categorías del producto |
| `GET` | `http://localhost:8000/api/v1/product-categories/by-category/{category_id}` | Autenticado | Productos de la categoría |
| `GET` | `http://localhost:8000/api/v1/product-categories/{relation_id}` | Autenticado | Ver relación |
| `PATCH` | `http://localhost:8000/api/v1/product-categories/{relation_id}` | OPERADOR | Actualizar relación |
| `DELETE` | `http://localhost:8000/api/v1/product-categories/{relation_id}` | OPERADOR | Eliminar relación |

---

# 10. Orders

> Guía paso a paso de demostración, seeds, autenticación, pruebas y respuestas esperadas: [`GUIA_DEMO_ORDERS.md`](GUIA_DEMO_ORDERS.md).

## Cliente

| Método | URL | Uso |
|---|---|---|
| `POST` | `http://localhost:8080/api/v1/orders` | Crear/actualizar carrito |
| `POST` | `http://localhost:8080/api/v1/orders?checkout=true` | Crear y confirmar directo |
| `POST` | `http://localhost:8080/api/v1/orders/cart/items` | Agregar/sumar producto |
| `GET` | `http://localhost:8080/api/v1/orders/cart` | Ver carrito actual |
| `GET` | `http://localhost:8080/api/v1/orders/cart/{orderId}` | Ver carrito/pedido por UUID |
| `DELETE` | `http://localhost:8080/api/v1/orders/cart/items/{itemId}` | Quitar producto |
| `POST` | `http://localhost:8080/api/v1/orders/cart/items/remove` | Quitar cantidad por SKU |
| `DELETE` | `http://localhost:8080/api/v1/orders/cart` | Vaciar carrito o cancelar factura pendiente |
| `POST` | `http://localhost:8080/api/v1/orders/cart/checkout` | Confirmar carrito |

### Crear carrito

```http
POST http://localhost:8080/api/v1/orders
Authorization: Bearer TOKEN_CLIENTE
Content-Type: application/json
```

```json
{
  "observations": "pedido de prueba",
  "items": [
    {
      "sku": "PROD-001",
      "quantity": 2
    },
    {
      "nombre": "Mouse Inalámbrico",
      "quantity": 1
    }
  ]
}
```

También acepta `productId`:

```json
{
  "items": [
    {
      "productId": "3599259e-4f2b-450f-8c1d-1b583945be92",
      "quantity": 2
    }
  ]
}
```

Respuesta `201`:

```json
{
  "message": "Pedido guardado en el carrito y stock apartado correctamente",
  "order": {
    "id": "UUID_DEL_CARRITO",
    "status": "CART",
    "total": 2425.90,
    "items": []
  }
}
```

### Agregar producto al carrito

```http
POST http://localhost:8080/api/v1/orders/cart/items
Authorization: Bearer TOKEN_CLIENTE
Content-Type: application/json
```

```json
{
  "sku": "PROD-002",
  "quantity": 3
}
```

Si el producto ya existe, suma la cantidad.

### Quitar cantidad por SKU

```http
POST http://localhost:8080/api/v1/orders/cart/items/remove
Authorization: Bearer TOKEN_CLIENTE
Content-Type: application/json
```

```json
{
  "sku": "PROD-003",
  "quantity": 2
}
```

Si la cantidad supera la cantidad del carrito:

```json
{
  "status": 409,
  "message": "La cantidad a eliminar supera la cantidad en el carrito. Revisa la cantidad de productos."
}
```

### Vaciar carrito o cancelar factura pendiente

```http
DELETE http://localhost:8080/api/v1/orders/cart
Authorization: Bearer TOKEN_CLIENTE
```

- Si existe carrito `CART`, elimina todos sus productos y libera el stock.
- Si no existe carrito pero hay una factura `PENDING`, la marca como `CANCELLED`, libera stock y la conserva.
- El cliente ya no puede consultar facturas canceladas.
- El recaudador sí puede consultarlas.

### Checkout

```http
POST http://localhost:8080/api/v1/orders/cart/checkout
Authorization: Bearer TOKEN_CLIENTE
```

## Recaudador

Solo `RECAUDADOR`.

| Método | URL | Uso |
|---|---|---|
| `GET` | `http://localhost:8080/api/v1/orders` | Listar órdenes |
| `GET` | `http://localhost:8080/api/v1/orders/{id}` | Ver orden |
| `GET` | `http://localhost:8080/api/v1/orders/{id}/invoice` | Ver factura detallada |
| `POST` | `http://localhost:8080/api/v1/orders/{id}/accept` | Aceptar orden |
| `POST` | `http://localhost:8080/api/v1/orders/{id}/reject` | Rechazar orden |
| `PATCH` | `http://localhost:8080/api/v1/orders/{id}/status` | Cambiar estado |

### Factura detallada

```http
GET http://localhost:8080/api/v1/orders/{orderId}/invoice
Authorization: Bearer TOKEN_CLIENTE_O_RECAUDADOR
```

Estados de factura:

| Estado de orden | Estado de factura |
|---|---|
| `PENDING` | `EN ESPERA` |
| `CONFIRMED` | `ACEPTADA` |
| `COMPLETED` | `COMPLETADA` |
| `CANCELLED` | `RECHAZADA` |

Respuesta:

```json
{
  "invoiceId": "UUID_DE_LA_ORDEN",
  "invoiceNumber": "FAC-2026-ABC12345",
  "orderId": "UUID_DE_LA_ORDEN",
  "status": "EN ESPERA",
  "statusCode": "PENDING",
  "issuedAt": "2026-12-10T04:05:14Z",
  "updatedAt": "2026-12-10T04:05:15Z",
  "customer": {
    "id": "UUID_CLIENTE",
    "username": "mgomez",
    "email": "mgomez@example.com"
  },
  "items": [
    {
      "productId": "UUID_PRODUCTO",
      "productSku": "PROD-001",
      "productName": "Laptop Lenovo ThinkPad",
      "quantity": 1,
      "unitPrice": 1200.00,
      "subtotal": 1200.00
    }
  ],
  "subtotal": 1200.00,
  "tax": 0.00,
  "total": 1200.00,
  "observations": "factura de prueba",
  "acceptedBy": null,
  "acceptedAt": null,
  "rejectedBy": null,
  "rejectedAt": null,
  "rejectionReason": null
}
```

Después de aceptar, el mismo endpoint devuelve:

```json
{
  "status": "ACEPTADA",
  "statusCode": "CONFIRMED",
  "acceptedBy": "rvera",
  "acceptedAt": "2026-12-10T04:05:15Z"
}
```

### Aceptar

```http
POST http://localhost:8080/api/v1/orders/UUID_DE_LA_ORDEN/accept
Authorization: Bearer TOKEN_RECAUDADOR
X-Request-Id: prueba-001
```

Respuesta:

```json
{
  "message": "Orden aceptada y auditoría registrada correctamente",
  "order": {
    "id": "UUID_DE_LA_ORDEN",
    "status": "CONFIRMED",
    "total": 2425.90,
    "items": []
  },
  "audit": {
    "id": "UUID_AUDITORIA",
    "actorUsername": "rvera",
    "actorRole": "RECAUDADOR",
    "action": "ACCEPT",
    "previousStatus": "PENDING",
    "newStatus": "CONFIRMED",
    "total": 2425.90,
    "customerUsername": "mgomez",
    "createdAt": "..."
  }
}
```

### Rechazar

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

Devuelve el stock reservado y registra auditoría.

### Cambiar estado

```json
{
  "status": "COMPLETED"
}
```

Estados:

```text
CART
PENDING
CONFIRMED
COMPLETED
CANCELLED
```

## Reglas de acceso

| Acción | CLIENTE | OPERADOR | RECAUDADOR | ADMIN |
|---|---:|---:|---:|---:|
| Crear carrito | Sí | No | No | No |
| Ver su pedido | Sí | No | Sí | No |
| Listar órdenes | No | No | Sí | No |
| Aceptar/rechazar | No | No | Sí | No |
| Modificar productos | No | Sí | No | No |
| Gestionar usuarios | No | No | No | Sí |

---

# 11. Endpoints internos de inventario

No se llaman desde el frontend. Los llama Orders.

Requieren:

```http
X-Internal-Token: DemoInternalServiceToken2026
```

| Método | URL | Uso |
|---|---|---|
| `POST` | `http://localhost:8000/api/v1/internal/inventory/reserve` | Reservar/descontar stock |
| `POST` | `http://localhost:8000/api/v1/internal/inventory/release` | Liberar reservas |
| `POST` | `http://localhost:8000/api/v1/internal/inventory/confirm` | Confirmar reservas |
| `POST` | `http://localhost:8000/api/v1/internal/inventory/resolve` | Resolver producto por ID, SKU o nombre |

## Reservar

```json
{
  "orderId": "UUID",
  "userId": "UUID",
  "items": [
    {
      "productId": "UUID",
      "quantity": 2
    }
  ]
}
```

## Liberar

```json
{
  "reservationIds": ["UUID"]
}
```

## Confirmar

```json
{
  "orderId": "UUID"
}
```

## Resolver

```json
{
  "items": [
    {
      "sku": "PROD-001"
    },
    {
      "nombre": "Mouse Inalámbrico"
    }
  ]
}
```

---

# 12. Códigos HTTP

| Código | Significado |
|---|---|
| `200` | OK |
| `201` | Creado |
| `204` | Sin contenido |
| `400` | Datos inválidos |
| `401` | Token ausente, inválido o expirado |
| `403` | Rol sin permiso o autoaprobación |
| `404` | Recurso no encontrado |
| `409` | Conflicto: stock insuficiente, última ADMIN, duplicado, etc. |
| `423` | Cuenta bloqueada por OTP |
| `429` | Rate limit |

---

# 13. Postman

No necesitas environments.

Las colecciones listas para importar están en:

```text
postman/SecureShop Users.postman_collection.json
postman/SecureShop Productos.postman_collection.json
postman/SecureShop Order.postman_collection.json
```

Incluyen URLs completas, autenticación por rol, ejemplos de carrito/factura y pruebas RBAC. La guía de uso está en [`postman/README.md`](../postman/README.md).

Para cada request privado:

```text
Authorization → Bearer Token → pegar accessToken
```

Para POST/PATCH:

```text
Body → raw → JSON
Content-Type: application/json
```

El token dura 15 minutos.

Si recibes `429`, espera 60 segundos por el rate limit de login.

---

# 14. Verificar auditoría

## Auditoría de usuarios/roles

```bash
docker compose -f compose.engineer.yaml exec -T users-db psql -U users_app -d users_db -c "
SELECT action, actor_username, target_username, role_name, created_at
FROM audit_logs
ORDER BY created_at DESC;
"
```

## Auditoría de órdenes

```bash
docker compose -f compose.engineer.yaml exec -T order-db sh -c '
MYSQL_PWD="OrderDemo2026!" mysql \
  --protocol=tcp -h 127.0.0.1 \
  -u order_app order_db \
  -e "SELECT actor_username, actor_role, action, previous_status,
             new_status, total, customer_username, reason, request_id, created_at
      FROM order_audit_logs
      ORDER BY created_at DESC;"
'
```

## Stock

```bash
docker compose -f compose.engineer.yaml exec -T product-db psql -U product_app -d product_db -c "
SELECT sku, stock FROM products ORDER BY sku;
"
```

## Auditoría de stock del operador

```bash
docker compose -f compose.engineer.yaml exec -T product-db psql -U product_app -d product_db -c "
SELECT actor_username, action, product_sku, previous_stock, quantity, new_stock, created_at
FROM product_audit_logs
ORDER BY created_at DESC;
"
```

## Reservas

```bash
docker compose -f compose.engineer.yaml exec -T product-db psql -U product_app -d product_db -c "
SELECT order_id, product_id, quantity, status, expires_at
FROM stock_reservations
ORDER BY created_at DESC;
"
```
