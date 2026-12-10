# Matriz STRIDE - SecureShop

La matriz cumple las columnas mínimas solicitadas en la evaluación:
**ID**, **Categoría STRIDE**, **Activo u operación**, **Escenario e impacto**,
**CWE y justificación**, **Control de mitigación**, **Evidencia de
implementación** y **Prueba y resultado esperado**.

## Activos y operaciones cubiertos

| ID | Activo u operación | Implementación | Criticidad | Categorías | Controles aplicados |
|---|---|---|---|---|---|
| A01 | Credenciales de usuario | `users_db`, MS Users | Crítica | S, T | Argon2id, MFA, rate limit y bloqueo OTP. |
| A02 | Datos personales | `users_db` | Crítica | S, I, T | DTOs, CORS, `/users/me` y acceso por rol. |
| A03 | JWT de sesión | Cliente y APIs | Crítica | S, T, I, E | Expiración, issuer/audience, tokenVersion y `/auth/me`. |
| A04 | Secretos de firma e integración | `.env`, Compose y runtime | Crítica | S, E | Variables de entorno, `.env` ignorado y rotación. |
| A05 | MFA y OTP | `auth_challenges` | Crítica | S, T, D | OTP de 5 minutos, 3 intentos, bloqueo y rate limit. |
| A06 | Roles y permisos | `users_db` | Crítica | E, T | Solo ADMIN gestiona roles, último ADMIN protegido y separación. |
| A07 | Auditoría de Users | `audit_logs` | Alta | R, I | Actor, objetivo, rol, IP y request ID; sin API pública. |
| A08 | Catálogo y precios | `product_db` | Alta | T, I, D | RBAC, validación Pydantic, precio de servidor y auditoría. |
| A09 | Stock y reservas | Products, `stock_reservations` | Alta | T, D | Bloqueo, reserva atómica, TTL, liberación y stock no negativo. |
| A10 | Auditoría de stock | `product_audit_logs` | Alta | R, T | Actor, SKU, stock anterior, cantidad y stock nuevo. |
| A11 | Órdenes, ítems y facturas | `order_db` | Alta | S, T, I, D, R | Identidad JWT, dueño, estados, total servidor, FKs y versión. |
| A12 | Auditoría de órdenes | `order_audit_logs` | Alta | R, I | Actor, estado anterior/nuevo, total, motivo, IP y request ID. |
| A13 | Tablas espejo | `known_users`, `known_products` | Alta | T, I | Upsert por APIs, FKs locales y snapshot de nombre/precio. |
| A14 | Bases de datos de dominios | Users, Products y Orders DB | Crítica | T, I, D | Red interna, credenciales por servicio, volúmenes y privilegios mínimos. |
| A15 | Red, contenedores y volúmenes | Docker Compose | Alta | I, R | Puertos loopback, red interna y healthchecks. |
| A16 | Logs de aplicación | Users, Products y Orders | Alta | S, I, D | No registrar secretos; correlación `X-Request-Id`. |
| A17 | Proveedores externos | Google OAuth, Gmail y SMTP | Media | S, I, D | State/nonce, TLS y contraseña de aplicación. |
| A18 | Datos de demostración | Seeds, scripts y Postman | Baja, demo | S, I | Cuentas `@example.com`; nunca usar credenciales demo en producción. |

| ID | Categoría STRIDE | Activo u operación | Escenario e impacto | CWE y justificación | Control de mitigación | Evidencia de implementación | Prueba y resultado esperado |
|---|---|---|---|---|---|---|---|
| STR001 | Spoofing | Login de ADMIN y sesión JWT | Credenciales robadas permiten suplantar a un administrador y cambiar usuarios o roles. | CWE-308: depender de un solo factor permite tomar la cuenta. | MFA para cuentas privilegiadas y JWT de corta duración. | `AuthService.login`; `EMAIL_MFA_ENABLED`. | Login exige contraseña más OTP y no emite sesión sin ambos factores. |
| STR002 | Spoofing | Verificación de código OTP | Fuerza bruta de códigos de seis dígitos permite tomar una cuenta. | CWE-307: no restringir intentos excesivos facilita automatización. | Expiración, contador persistente, bloqueo temporal y rate limit. | `auth.service.ts`; challenges con expiración y contador de intentos. | Tres OTP erróneos bloquean la cuenta y devuelven rechazo. |
| STR003 | Spoofing | Creación de orden y propietario | Un cliente envía el `userId` de otra persona para crearle una orden. | CWE-639: autorización basada en una clave controlada por el usuario. | Identidad derivada del JWT mediante `/auth/me`; el DTO no acepta `userId`. | `UserServiceClient`; `requireClient`; FK `orders.user_id`. | El `userId` enviado se ignora y la orden queda con el actor autenticado. |
| STR004 | Tampering | Precio, SKU y nombre de producto | El cliente altera precio o nombre para pagar menos o cambiar la factura. | CWE-472: parámetro inmutable controlado externamente. | Products resuelve datos oficiales y Orders guarda un snapshot. | `resolve`; `syncReservedItems`; `OrderItem`. | Precio enviado por cliente no se usa; se conserva el precio oficial. |
| STR005 | Tampering | Reserva y descuento de stock | Dos compras simultáneas obtienen la última unidad y generan sobreventa. | CWE-362: recurso compartido sin sincronización adecuada. | Reserva atómica, bloqueo de stock y confirmación o liberación. | `inventory.reserve`; `confirm`; `release`. | Una solicitud reserva la unidad y la concurrente recibe rechazo. |
| STR006 | Tampering | Actualización de productos y stock | Un CLIENTE intenta modificar inventario mediante Products. | CWE-863: autenticación válida con autorización incorrecta. | RBAC: escritura limitada a ADMIN u OPERADOR. | Guards RBAC de Products. | CLIENTE recibe 403 y el stock permanece igual. |
| STR007 | Repudiation | Cambios administrativos de roles | Un ADMIN cambia roles y después niega haberlo hecho. | CWE-778: registro insuficiente para atribuir acciones. | Auditoría con actor, objetivo, IP y request ID. | Entidad `audit_logs` de Users. | El cambio genera una fila con actor y operación consultables en BD. |
| STR008 | Repudiation | Aceptar o rechazar órdenes | Un RECAUDADOR niega haber cambiado el estado de una orden. | CWE-778: faltan datos de atribución y contexto. | Auditoría de orden con actor, estado anterior/nuevo, total, motivo y snapshot. | `OrderAuditLog`; `recordAudit`; `order_audit_logs`. | Aceptar/rechazar deja una fila con correlación y resultado. |
| STR009 | Repudiation | Reposición de stock | Un OPERADOR niega haber aumentado el inventario. | CWE-778: sin valores anterior/nuevo no se reconstruye el movimiento. | Auditoría de stock con actor, SKU, cantidad y existencias antes/después. | `product_audit_log`; operación `restock`. | Reponer 10 crea evento `STOCK_RESTOCK` coherente con el stock. |
| STR010 | Information Disclosure | Consulta de orden o factura | Un CLIENTE consulta una orden ajena por UUID y obtiene sus datos. | CWE-863: falta de autorización por propietario o rol. | Control de propietario y permisos de ADMIN/RECAUDADOR. | `findById`; `OrderController`. | Cliente ajeno recibe 403/404; el propietario puede consultar 200. |
| STR011 | Information Disclosure | Auditorías e información interna | Un atacante intenta consultar logs con IP, roles y acciones. | CWE-200: exposición de información sensible a un actor no autorizado. | No existe endpoint público; consulta solo interna o directa en BD. | Sin controller público; repositorios internos. | La ruta de auditoría no está publicada o responde 401/403. |
| STR012 | Information Disclosure | Respuesta de login | Diferenciar usuario inexistente de contraseña errónea permite enumerar cuentas. | CWE-204: discrepancia observable en respuesta o tiempo. | Hash ficticio, mensaje uniforme y rate limit. | `AuthService.login` verifica Argon2 contra `dummyHash`. | Ambos casos devuelven 401 con el mismo mensaje. |
| STR013 | Denial of Service | Protección del último ADMIN | El último ADMIN se elimina o desactiva y se pierde la administración. | CWE-269: gestión inadecuada de privilegios críticos. | Bloquear autoeliminación y exigir otro ADMIN activo; auditar 409. | Validaciones Users; transacción de auditoría. | Intento sobre el último ADMIN devuelve 409 y no cambia la BD. |
| STR014 | Denial of Service | Reservas de stock de carritos | Un carrito abandonado retiene stock indefinidamente. | CWE-400: consumo no controlado de recursos. | TTL de reservas y job que libera reservas expiradas. | Reservas de stock; estados ACTIVE/EXPIRED; job. | Reserva vencida pasa a EXPIRED y libera stock. |
| STR015 | Denial of Service | Payload, cantidades y paginación | Cientos de ítems o cantidades enormes agotan CPU, memoria o BD. | CWE-770: recursos asignados sin límites ni throttling. | Límites DTO, cantidades 1..100, total DECIMAL(14,2) y paginación. | DTOs de Orders; validación de entrada. | 101 ítems o quantity 101 devuelven 400. |
| STR016 | Elevation of Privilege | Gestión de roles | Un CLIENTE intenta asignarse ADMIN u otro rol privilegiado. | CWE-269: privilegios gestionados por el propio usuario. | Solo ADMIN gestiona roles; no se permite autoasignación. | Guards Users; endpoint `user-roles`. | Intento de autoasignación devuelve 403 y no crea relación. |
| STR017 | Elevation of Privilege | Aprobación de una orden propia | Un usuario con doble rol compra y aprueba su propia orden. | CWE-269: separación de funciones insuficiente. | Rechazar si actor y comprador tienen el mismo ID. | Regla de actor en `accept`, `reject`, `changeStatus`. | Aprobación propia devuelve 403 y el estado no cambia. |
| STR018 | Elevation of Privilege | Límites entre microservicios | ADMIN modifica Products, OPERADOR entra a Users o RECAUDADOR modifica stock. | CWE-863: autorización incorrecta por rol o dominio. | RBAC y separación estricta entre Users, Products y Orders. | Controllers/guards y token interno. | Cada actor fuera de su dominio recibe 403. |

## Evidencia y alcance

- El smoke test reproducible está en `tests/evaluation_smoke.py` y su última
  ejecución sanitizada en `tests/evidence/evaluation-smoke.json`.
- La evidencia de implementación apunta a archivos, clases, entidades,
  guards y tablas concretas. Las pruebas SQL directas, concurrencia y CI deben
  ampliarse para cerrar completamente la rúbrica.
