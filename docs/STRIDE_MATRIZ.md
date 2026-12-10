# Matriz STRIDE - SecureShop

Documento de referencia: `STRIDE_Secure_Shop.docx` y `STRIDE_Secure_Shop.pdf`.
La matriz relaciona cada amenaza con su CWE, control aplicado y prueba
reproducible. Las pruebas automatizadas se ejecutan con
`python3 tests/evaluation_smoke.py`.

| ID | Categoría | Amenaza y escenario | Impacto | CWE y justificación | Control aplicado | Prueba / resultado esperado |
|---|---|---|---|---|---|---|
| STR001 | Spoofing | Suplantar a un administrador con credenciales robadas | Cambios de usuarios y privilegios | CWE-308, autenticación de un solo factor | MFA para cuentas privilegiadas | Login con MFA; sin segundo factor no se emite sesión |
| STR002 | Spoofing | Adivinar códigos OTP de seis dígitos | Toma de cuenta | CWE-307, intentos de autenticación excesivos | Expiración, contador persistente, bloqueo y rate limit | Tres OTP erróneos bloquean la cuenta |
| STR003 | Spoofing | Enviar `userId` de otro cliente en una orden | Orden atribuida a otra persona | CWE-639, clave controlada por usuario | Identidad derivada de JWT y consulta `/auth/me` | El body no cambia el propietario; respuesta 403/propietario real |
| STR004 | Tampering | Alterar precio o nombre del producto en el payload | Factura manipulada | CWE-472, parámetro inmutable controlado externamente | Products resuelve precio/nombre y Orders guarda snapshot | Precio enviado por cliente se ignora |
| STR005 | Tampering | Dos compras concurrentes de la última unidad | Sobreventa o stock negativo | CWE-362, sincronización inadecuada | Reserva y descuento atómicos con bloqueo de stock | Una reserva gana y la otra recibe rechazo |
| STR006 | Tampering | Cliente modifica stock mediante Products | Inventario alterado | CWE-863, autorización incorrecta | RBAC: escritura solo ADMIN/OPERADOR | Cliente recibe 403 y stock no cambia |
| STR007 | Repudiation | Administrador niega un cambio de roles | No hay trazabilidad | CWE-778, registro insuficiente | `audit_logs` con actor, objetivo, IP y request ID | Cambio genera fila auditable |
| STR008 | Repudiation | Recaudador niega aceptación/rechazo | Aprobación no atribuible | CWE-778, registro insuficiente | `order_audit_logs` con actor, estado, total y snapshot | Cambio de estado genera auditoría completa |
| STR009 | Repudiation | Operador niega una reposición de stock | Fraude interno | CWE-778, registro insuficiente | Auditoría de stock anterior, cantidad y nuevo stock | Reposición genera `STOCK_RESTOCK` coherente |
| STR010 | Information Disclosure | Cliente consulta una orden ajena por UUID | Exposición de factura y datos | CWE-863, autorización incorrecta | Validación de propietario y rol en cada consulta | Cliente ajeno recibe 403/404 |
| STR011 | Information Disclosure | Acceso público a auditorías | Filtra IP y acciones internas | CWE-200, información sensible expuesta | Sin controlador público de auditoría | Endpoint inexistente o protegido |
| STR012 | Information Disclosure | Enumerar usuarios mediante diferencias de login | Descubrimiento de cuentas | CWE-204, discrepancia observable | Hash ficticio para usuarios inexistentes, mensaje uniforme y rate limit | Usuario inexistente y clave errónea devuelven el mismo 401 |
| STR013 | Denial of Service | Retirar o desactivar el último ADMIN | Se pierde administración | CWE-269, gestión inadecuada de privilegios | Se exige otro ADMIN activo; operación devuelve 409 y audita | Último ADMIN no puede eliminarse/desactivarse |
| STR014 | Denial of Service | Carrito abandonado retiene stock indefinidamente | Inventario no disponible | CWE-400, consumo no controlado | TTL de reservas y liberación de expiradas | Reserva vencida pasa a `EXPIRED` y libera stock |
| STR015 | Denial of Service | Payload masivo o cantidades enormes | Saturación de CPU/BD | CWE-770, recursos sin límites | Límites de ítems, cantidades, total y paginación | 101 ítems o cantidad 101 devuelven 400 |
| STR016 | Elevation of Privilege | Cliente se autoasigna un rol privilegiado | Acceso administrativo | CWE-269, privilegios mal gestionados | Solo ADMIN gestiona roles; ADMIN exclusivo | Intento de autoasignación devuelve 403 |
| STR017 | Elevation of Privilege | Usuario con doble rol aprueba su propia orden | Se rompe la separación de funciones | CWE-269, privilegios incompatibles | Se rechaza si actor y comprador coinciden | Aceptación propia devuelve 403 y no cambia estado |
| STR018 | Elevation of Privilege | ADMIN modifica Products u OPERADOR entra a Users | Mezcla de responsabilidades | CWE-863, autorización por rol incorrecta | Permisos separados por microservicio y rol | ADMIN/OPERADOR fuera de su dominio reciben 403 |

## Límites de confianza y evidencia

- Users es la autoridad de identidad y roles; Orders deriva el actor de cada
  token y valida las dependencias mediante APIs internas.
- Products es la autoridad de catálogo y stock; Orders no acepta precios del
  cliente y solicita reserva, confirmación o liberación.
- Cada rechazo debe mantener el estado final de la base de datos. La prueba
  automatizada guarda HTTP esperado, estado observado y conteos antes/después
  en `tests/evidence/evaluation-smoke.json`.
- Esta matriz documenta controles y pruebas; no sustituye la ejecución del
  script ni afirma controles que aún no estén verificados en CI.
