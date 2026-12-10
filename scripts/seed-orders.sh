#!/usr/bin/env bash

# ============================================================
# Seed de órdenes de ejemplo usando las APIs reales
# ============================================================
#
# Requisitos:
#   - Users y Products ya sembrados.
#   - Orders levantado.
#   - curl disponible.
#
# Uso:
#   ./scripts/seed-orders.sh
#
# Variables opcionales:
#   USERS_BASE_URL=http://localhost:3001/api/v1
#   ORDERS_BASE_URL=http://localhost:8081/api/v1
#
# El script crea:
#   1. Orden PENDING para mgomez.
#   2. Orden CONFIRMED para mgomez, aceptada por rvera.
#   3. Orden CANCELLED para mgomez.
#
# Usa el código demo 123456.
# ============================================================

set -euo pipefail

USERS_BASE_URL="${USERS_BASE_URL:-http://localhost:3001/api/v1}"

detect_orders_base() {
  if [[ -n "${ORDERS_BASE_URL:-}" ]]; then
    return
  fi

  if curl -fsS --max-time 3 http://localhost:8080/health 2>/dev/null | grep -q '"service":"order-service"'; then
    ORDERS_BASE_URL="http://localhost:8080/api/v1"
  elif curl -fsS --max-time 3 http://localhost:8081/health 2>/dev/null | grep -q '"service":"order-service"'; then
    ORDERS_BASE_URL="http://localhost:8081/api/v1"
  else
    echo "No se encontró Orders en 8080 ni 8081." >&2
    exit 1
  fi
}

login() {
  local username="$1"
  local password="ClaveSegura2026!"
  local login_response challenge verify_response token

  login_response="$(
    curl -fsS --max-time 10 \
      -X POST "$USERS_BASE_URL/auth/login" \
      -H "Content-Type: application/json" \
      -d "{\"identifier\":\"$username\",\"password\":\"$password\"}"
  )"

  challenge="$(
    printf '%s' "$login_response" |
      sed -n 's/.*"challengeId":"\([^"]*\)".*/\1/p'
  )"

  if [[ -z "$challenge" ]]; then
    echo "No se pudo obtener challengeId para $username." >&2
    echo "$login_response" >&2
    exit 1
  fi

  verify_response="$(
    curl -fsS --max-time 10 \
      -X POST "$USERS_BASE_URL/auth/email-code/verify" \
      -H "Content-Type: application/json" \
      -d "{\"challengeId\":\"$challenge\",\"code\":\"123456\"}"
  )"

  token="$(
    printf '%s' "$verify_response" |
      sed -n 's/.*"accessToken":"\([^"]*\)".*/\1/p'
  )"

  if [[ -z "$token" ]]; then
    echo "No se pudo obtener accessToken para $username." >&2
    echo "$verify_response" >&2
    exit 1
  fi

  printf '%s' "$token"
}

create_cart() {
  local token="$1"
  local body="$2"
  local response order_id

  response="$(
    curl -fsS --max-time 15 \
      -X POST "$ORDERS_BASE_URL/orders" \
      -H "Authorization: Bearer $token" \
      -H "Content-Type: application/json" \
      -d "$body"
  )"

  order_id="$(
    printf '%s' "$response" |
      grep -Eo '"id":"[0-9a-f-]{36}"' |
      head -1 |
      cut -d'"' -f4
  )"

  if [[ -z "$order_id" ]]; then
    echo "No se pudo obtener el ID de la orden." >&2
    echo "$response" >&2
    exit 1
  fi

  printf '%s' "$order_id"
}

checkout() {
  local token="$1"

  curl -fsS --max-time 15 \
    -X POST "$ORDERS_BASE_URL/orders/cart/checkout" \
    -H "Authorization: Bearer $token" >/dev/null
}

accept_order() {
  local token="$1"
  local order_id="$2"

  curl -fsS --max-time 15 \
    -X POST "$ORDERS_BASE_URL/orders/$order_id/accept" \
    -H "Authorization: Bearer $token" >/dev/null
}

cancel_pending() {
  local token="$1"

  curl -fsS --max-time 15 \
    -X DELETE "$ORDERS_BASE_URL/orders/cart" \
    -H "Authorization: Bearer $token" >/dev/null
}

detect_orders_base

echo "Usando Users:  $USERS_BASE_URL"
echo "Usando Orders: $ORDERS_BASE_URL"
echo

echo "1) Login de mgomez (CLIENTE)"
MGOMEZ_TOKEN="$(login mgomez)"

echo "2) Creando orden PENDING para mgomez"
PENDING_ID="$(
  create_cart "$MGOMEZ_TOKEN" '{
    "observations": "SEED-DEMO PENDING",
    "items": [
      { "sku": "PROD-001", "quantity": 1 },
      { "sku": "PROD-002", "quantity": 2 }
    ]
  }'
)"
checkout "$MGOMEZ_TOKEN"
echo "   PENDING_ID=$PENDING_ID"

echo "3) Creando orden CONFIRMED para mgomez"
CONFIRMED_ID="$(
  create_cart "$MGOMEZ_TOKEN" '{
    "observations": "SEED-DEMO CONFIRMED",
    "items": [
      { "sku": "PROD-003", "quantity": 1 }
    ]
  }'
)"
checkout "$MGOMEZ_TOKEN"

echo "4) Login de rvera (RECAUDADOR)"
RVERA_TOKEN="$(login rvera)"

echo "5) Aceptando orden CONFIRMED"
accept_order "$RVERA_TOKEN" "$CONFIRMED_ID"
echo "   CONFIRMED_ID=$CONFIRMED_ID"

echo "6) Creando orden CANCELLED para mgomez"
CANCELLED_ID="$(
  create_cart "$MGOMEZ_TOKEN" '{
    "observations": "SEED-DEMO CANCELLED",
    "items": [
      { "sku": "PROD-004", "quantity": 1 }
    ]
  }'
)"
checkout "$MGOMEZ_TOKEN"
cancel_pending "$MGOMEZ_TOKEN"
echo "   CANCELLED_ID=$CANCELLED_ID"

echo
echo "Seed de órdenes completado."
echo
echo "Órdenes creadas:"
echo "  PENDING   -> $PENDING_ID"
echo "  CONFIRMED -> $CONFIRMED_ID"
echo "  CANCELLED -> $CANCELLED_ID"
echo
echo "Puedes verificarlas con:"
echo "  GET $ORDERS_BASE_URL/orders"
