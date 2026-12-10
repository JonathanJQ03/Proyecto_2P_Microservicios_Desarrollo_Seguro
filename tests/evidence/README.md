# Evidencias de evaluación

Ejecuta el smoke test desde la raíz del repositorio:

```bash
EVAL_USERS_PASSWORD='contraseña-del-seed-local' python3 tests/evaluation_smoke.py
```

El resultado se guarda en `evaluation-smoke.json`. El archivo no incluye
tokens ni contraseñas. Las pruebas que alteran datos deben ejecutarse sobre
una base de demostración, no sobre producción.

La evidencia versionada debe contener resultados reproducibles. No se deben
subir secretos, tokens, dumps de bases de datos ni credenciales reales.
