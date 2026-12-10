#!/usr/bin/env bash

# ============================================================
# Seed completo de SecureShop
# ============================================================
#
# Orden:
#   1. Usuarios y roles
#   2. Productos y categorías
#   3. Órdenes de ejemplo usando las APIs
#
# Uso:
#   ./scripts/seed-all.sh
#
# Opcional:
#   COMPOSE_FILE_OVERRIDE=compose.engineer.yaml ./scripts/seed-all.sh
#
# Si usas puertos alternos en el compose del ingeniero:
#   DEMO_USERS_PORT=3101 DEMO_ORDER_PORT=8180 ./scripts/seed-all.sh
# ============================================================

set -euo pipefail

PROJECT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$PROJECT_DIR"

COMPOSE=()
IS_DEMO=0

detect_compose() {
  if [[ -n "${COMPOSE_FILE_OVERRIDE:-}" ]]; then
    COMPOSE=(docker compose -f "$COMPOSE_FILE_OVERRIDE")
    [[ "$COMPOSE_FILE_OVERRIDE" == *"compose.engineer.yaml"* ]] && IS_DEMO=1
    echo "Usando compose forzado: $COMPOSE_FILE_OVERRIDE"
    return
  fi

  local dev demo

  dev="$(docker compose ps --status running --services 2>/dev/null | grep -x 'users' || true)"
  demo="$(docker compose -f compose.engineer.yaml ps --status running --services 2>/dev/null | grep -x 'users' || true)"

  if [[ -n "$dev" && -n "$demo" ]]; then
    echo "Hay dos entornos levantados."
    read -r -p "¿Usar compose.engineer.yaml? [y/N]: " answer
    if [[ "$answer" =~ ^[yY]$ ]]; then
      COMPOSE=(docker compose -f compose.engineer.yaml)
      IS_DEMO=1
    else
      COMPOSE=(docker compose)
    fi
    return
  fi

  if [[ -n "$demo" ]]; then
    COMPOSE=(docker compose -f compose.engineer.yaml)
    IS_DEMO=1
    echo "Entorno detectado: compose.engineer.yaml"
    return
  fi

  if [[ -n "$dev" ]]; then
    COMPOSE=(docker compose)
    echo "Entorno detectado: compose.yaml"
    return
  fi

  echo "No hay contenedores de SecureShop levantados." >&2
  exit 1
}

detect_compose

if [[ "$IS_DEMO" -eq 1 ]]; then
  USERS_BASE_URL="${USERS_BASE_URL:-http://localhost:${DEMO_USERS_PORT:-3001}/api/v1}"
  ORDERS_BASE_URL="${ORDERS_BASE_URL:-http://localhost:${DEMO_ORDER_PORT:-8080}/api/v1}"
else
  USERS_BASE_URL="${USERS_BASE_URL:-http://localhost:3001/api/v1}"
  ORDERS_BASE_URL="${ORDERS_BASE_URL:-http://localhost:8081/api/v1}"
fi

echo
echo "============================================================"
echo " 1/3 - Seed de usuarios y roles"
echo "============================================================"
"${COMPOSE[@]}" exec -T users node dist/database/seed.js

echo
echo "============================================================"
echo " 2/3 - Seed de productos y categorías"
echo "============================================================"
"${COMPOSE[@]}" exec -T products python -m app.db.seed

echo
echo "============================================================"
echo " 3/3 - Seed de órdenes de ejemplo"
echo "============================================================"
USERS_BASE_URL="$USERS_BASE_URL" \
ORDERS_BASE_URL="$ORDERS_BASE_URL" \
  "$PROJECT_DIR/scripts/seed-orders.sh"

echo
echo "Seed completo finalizado."
