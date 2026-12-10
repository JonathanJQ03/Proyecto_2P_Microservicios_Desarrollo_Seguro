# Estado frente a la evaluación conjunta

## Actualización del repositorio

Se ejecutó `git pull --ff-only` antes de esta actualización. Se incorporaron
los cambios remotos de `main`, incluidos `README.md`, `README_INGE.md`,
`scripts/seed-all.sh` y `scripts/seed-orders.sh`.

## Evidencia ejecutada

El entorno Docker fue construido y levantado con los servicios de usuarios,
productos, órdenes, frontend y sus tres bases de datos. Las comprobaciones
sanitizadas están en la carpeta de trabajo externa
`Conjunta/evidencias/preparacion.json`; no contienen tokens ni contraseñas.

Se verificaron correctamente: health checks, login de ADMIN/CLIENTE/
RECAUDADOR, catálogo, rechazo de anónimo, rechazo de ADMIN al crear órdenes,
validación de cantidad, creación de checkout, consulta de propietario,
rechazo de propietario ajeno, aceptación por RECAUDADOR y generación de
factura.

## Pendientes identificados

1. Un SKU inexistente devuelve `404`, pero la prueba observó un cambio en el
   conteo de órdenes. Falta asegurar rollback atómico para que una orden
   inválida no deje registros parciales.
2. Falta completar la matriz STRIDE con 18 amenazas, CWE justificado, control
   implementado y evidencia de prueba para cada fila.
3. Faltan pruebas automatizadas de integridad SQL, rollback, estado final tras
   cada rechazo y respuestas inválidas o indisponibilidad de dependencias.
4. Deben demostrarse los privilegios mínimos de la cuenta de ejecución de
   MySQL y la separación entre migración/esquema y operación.
5. Debe comprobarse la propagación obligatoria de `X-Request-Id`, auditoría y
   ausencia de secretos en logs para todo el flujo.
6. La reproducibilidad mejoró con `scripts/seed-all.sh`,
   `scripts/seed-orders.sh` y `docs/GUIA_DEMO_ORDERS.md`, que ya documentan
   el orden de carga de usuarios, productos y órdenes. Aún debe validarse una
   ejecución completa desde bases vacías en CI y completar la identificación
   de integrantes y aportes exigida por la evaluación.

## Resumen actualizado

La documentación de seeds y demostración ya está incorporada al repositorio.
Los pendientes técnicos siguen siendo rollback atómico, matriz STRIDE con
evidencia por amenaza, pruebas automatizadas de integridad y rollback,
privilegios mínimos de BD, correlación/auditoría completa y ejecución limpia
desde bases vacías. En esta actualización no se modificó el código de los
microservicios.

Este archivo es una actualización de estado; no afirma que los pendientes
estén corregidos.
