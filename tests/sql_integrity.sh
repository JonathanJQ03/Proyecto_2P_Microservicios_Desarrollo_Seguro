#!/usr/bin/env bash
set -euo pipefail

# Verifica directamente que la base de Órdenes exponga las restricciones
# exigidas por la evaluación. Ejecutar con Compose levantado.
compose_file="${COMPOSE_FILE:-compose.yaml}"
env_file="${COMPOSE_ENV_FILE:-.env.example}"
service="${ORDER_DB_SERVICE:-order-db}"

sql='SELECT TABLE_NAME, CONSTRAINT_TYPE FROM information_schema.TABLE_CONSTRAINTS WHERE CONSTRAINT_SCHEMA = "order_db" ORDER BY TABLE_NAME, CONSTRAINT_TYPE;'
output="$(docker compose --env-file "$env_file" -f "$compose_file" exec -T "$service" sh -c 'MYSQL_PWD="$MYSQL_PASSWORD" mysql -u "$MYSQL_USER" "$MYSQL_DATABASE" -N -B -e "$1"' sh "$sql")"

for expected in "orders|PRIMARY KEY" "orders|FOREIGN KEY" "order_items|PRIMARY KEY" "order_items|FOREIGN KEY" "order_items|UNIQUE"; do
  table="${expected%%|*}"; kind="${expected#*|}"
  grep -F "$table" <<<"$output" | grep -F "$kind" >/dev/null || {
    echo "Falta restricción $kind en $table" >&2
    exit 1
  }
done

check_sql='SELECT COUNT(*) FROM information_schema.TABLE_CONSTRAINTS WHERE CONSTRAINT_SCHEMA = "order_db" AND CONSTRAINT_TYPE = "CHECK";'
checks="$(docker compose --env-file "$env_file" -f "$compose_file" exec -T "$service" sh -c 'MYSQL_PWD="$MYSQL_PASSWORD" mysql -u "$MYSQL_USER" "$MYSQL_DATABASE" -N -B -e "$1"' sh "$check_sql")"
test "${checks//[[:space:]]/}" -ge 1 || { echo "No hay CHECK constraints en order_db" >&2; exit 1; }
echo "Restricciones PK, FK, UNIQUE y CHECK verificadas en order_db."
