# SecureShop — Colecciones Postman

Colecciones listas para probar los microservicios con **URLs completas**, sin environments y sin scripts.

## Archivos

| Archivo | Contenido |
|---|---|
| `SecureShop Users.postman_collection.json` | Login, OTP, usuarios, roles, asignaciones, módulos y pruebas RBAC |
| `SecureShop Productos.postman_collection.json` | Catálogo, stock, CRUD de productos/categorías, relaciones y pruebas RBAC |
| `SecureShop Order.postman_collection.json` | Carrito, checkout, facturas, aceptar/rechazar y pruebas RBAC |

## URLs base

| Servicio | URL |
|---|---|
| Users | `http://localhost:3001/api/v1` |
| Products | `http://localhost:8000` |
| Orders en compose del ingeniero | `http://localhost:8080` |
| Orders en compose de desarrollo | `http://localhost:8081` |

> Las colecciones usan Orders en `8080`. Si estás en desarrollo y Orders está en `8081`, reemplaza el puerto en las solicitudes de órdenes.

## Usuarios demo

Contraseña común:

```text
ClaveSegura2026!
```

Código MFA demo:

```text
123456
```

| Usuario | Rol |
|---|---|
| `jperez` | `ADMIN` |
| `mgomez` | `CLIENTE` |
| `lcastro` | `CLIENTE` |
| `amendoza` | `OPERADOR` |
| `rvera` | `RECAUDADOR` |
| `cvega` | `CLIENTE + OPERADOR` |

## Cómo obtener un token

1. Ejecuta el login del rol que necesitas.
2. Copia el valor de `challengeId` de la respuesta.
3. Pégalo en el request de verificación OTP.
4. Copia el `accessToken` de la respuesta.
5. En los requests privados, reemplaza el placeholder del Bearer:

```text
PEGAR_ACCESS_TOKEN_ADMIN
PEGAR_ACCESS_TOKEN_CLIENTE
PEGAR_ACCESS_TOKEN_OPERADOR
PEGAR_ACCESS_TOKEN_RECAUDADOR
```

El token dura 15 minutos.

Si recibes `429`, espera 60 segundos. El login tiene rate limit de 5 intentos por minuto.

## Placeholders de IDs

Las colecciones no dependen de IDs fijos porque los UUID se generan al sembrar las bases. Reemplaza:

```text
PEGAR_USER_ID
PEGAR_ROLE_ID
PEGAR_MODULO_ID
PEGAR_PRODUCT_ID
PEGAR_CATEGORY_ID
PEGAR_RELATION_ID
PEGAR_ORDER_ID
PEGAR_ORDER_AJENA
PEGAR_ITEM_ID
PEGAR_CHALLENGE_ID_ADMIN
PEGAR_CHALLENGE_ID_CLIENTE
PEGAR_CHALLENGE_ID_OPERADOR
PEGAR_CHALLENGE_ID_RECAUDADOR
```

Puedes obtener los IDs desde las mismas colecciones:

- Usuarios: `02 - Administración de usuarios (ADMIN) → 2.1 Listar usuarios`
- Roles: `03 - Roles y menús (ADMIN) → 3.1 Listar roles`
- Productos: `02 - Catálogo (lectura) → 2.1 Listar productos`
- Categorías: `02 - Catálogo (lectura) → 2.4 Listar categorías`
- Relaciones: `02 - Catálogo (lectura) → 2.6 Listar relaciones producto-categoría`
- Órdenes: `03 - Gestión de órdenes (RECAUDADOR) → 3.1 Listar órdenes`

## Flujo recomendado de compra

1. En **Users**, hacer login de `mgomez` y verificar el OTP.
2. En **Order**, usar el token de `mgomez` en `2.1 Crear carrito`.
3. Ejecutar `2.8 Checkout`.
4. En **Users**, hacer login de `rvera` y verificar el OTP.
5. En **Order**, usar el token de `rvera` en `3.1 Listar órdenes`.
6. Copiar el `id` de una orden `PENDING`.
7. Ejecutar `3.4 Aceptar orden`.
8. Volver a `2.9 Ver factura` con el token del cliente. El estado legible será `ACEPTADA`.

Estados de factura:

| Estado interno | Estado legible |
|---|---|
| `PENDING` | `EN ESPERA` |
| `CONFIRMED` | `ACEPTADA` |
| `COMPLETED` | `COMPLETADA` |
| `CANCELLED` | `RECHAZADA` |
| `CART` | `CARRITO` |

## Pruebas RBAC incluidas

Cada colección tiene una carpeta `Pruebas RBAC` con solicitudes que deben devolver `401` o `403`:

- `CLIENTE` no puede listar usuarios.
- `OPERADOR` no puede listar usuarios.
- `RECAUDADOR` no puede crear roles.
- `CLIENTE` no puede crear productos.
- `RECAUDADOR` no puede reponer stock.
- `ADMIN` no puede actualizar productos.
- `ADMIN` no puede crear órdenes.
- `CLIENTE` no puede listar todas las órdenes.
- `CLIENTE` no puede aceptar órdenes.
- `RECAUDADOR` no puede crear carritos.

## Solicitudes destructivas

Están marcadas con **PRUEBA DESTRUCTIVA**:

- Resetear contraseña.
- Cambiar contraseña propia.
- Eliminar usuario.
- Eliminar rol.
- Eliminar producto.
- Eliminar categoría.
- Eliminar relación.
- Retirar rol o módulo.

No las ejecutes sobre datos que necesites conservar.

## Inventario interno

La colección de Productos incluye una carpeta `99 - Inventario interno (debug)` con el token del compose demo:

```text
DemoInternalServiceToken2026
```

Esos endpoints los usa Orders, no el frontend. En producción el token cambia según `INTERNAL_SERVICE_TOKEN`; el `.env.example` de demo usa el mismo valor que `compose.engineer.yaml`.

## Guía completa de Órdenes

Para el paso a paso de levantamiento, seeds, autenticación, pruebas y respuestas esperadas de Órdenes:

[`docs/GUIA_DEMO_ORDERS.md`](../docs/GUIA_DEMO_ORDERS.md)

## Sembrar datos antes de probar

Desde una base vacía:

```bash
docker compose -f compose.engineer.yaml down -v
docker compose -f compose.engineer.yaml up --build -d
./scripts/seed-orders.sh
```

O con el compose estándar:

```bash
cp .env.example .env
docker compose up --build -d
./scripts/seed-all.sh
```

`.env.example` ya trae los usuarios de prueba, el OTP `123456` y `MAIL_FROM=demo@example.com`. No necesitas un correo real para la demo.
