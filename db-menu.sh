#!/usr/bin/env bash

# ============================================================
# SecureShop - Menú de consultas de base de datos
# ============================================================
#
# Uso:
#   ./db-menu.sh
#
# Detecta automáticamente si están levantados:
#   - compose.yaml            (desarrollo)
#   - compose.engineer.yaml   (demo para el ingeniero)
#
# También puedes forzar uno:
#   COMPOSE_FILE_OVERRIDE=compose.engineer.yaml ./db-menu.sh
#
# ============================================================

set -uo pipefail

PROJECT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$PROJECT_DIR"

RESET='\033[0m'
BOLD='\033[1m'
CYAN='\033[36m'
GREEN='\033[32m'
YELLOW='\033[33m'
RED='\033[31m'
DIM='\033[2m'

COMPOSE=()

pause() {
  if [[ -t 0 ]]; then
    echo
    read -r -p "Presiona Enter para continuar..." _ || exit 0
  fi
}

detect_compose() {
  if [[ -n "${COMPOSE_FILE_OVERRIDE:-}" ]]; then
    COMPOSE=(docker compose -f "$COMPOSE_FILE_OVERRIDE")
    echo -e "${YELLOW}Usando compose forzado:${RESET} $COMPOSE_FILE_OVERRIDE"
    return
  fi

  local dev demo
  dev="$(docker compose ps --status running --services 2>/dev/null | grep -x 'users-db' || true)"
  demo="$(docker compose -f compose.engineer.yaml ps --status running --services 2>/dev/null | grep -x 'users-db' || true)"

  if [[ -n "$dev" && -n "$demo" ]]; then
    echo -e "${YELLOW}Hay dos entornos levantados: desarrollo y demo.${RESET}"
    read -r -p "¿Usar el compose del ingeniero? [y/N]: " answer
    if [[ "$answer" =~ ^[yY]$ ]]; then
      COMPOSE=(docker compose -f compose.engineer.yaml)
      echo -e "${GREEN}Usando compose.engineer.yaml${RESET}"
    else
      COMPOSE=(docker compose)
      echo -e "${GREEN}Usando compose.yaml${RESET}"
    fi
    return
  fi

  if [[ -n "$demo" ]]; then
    COMPOSE=(docker compose -f compose.engineer.yaml)
    echo -e "${GREEN}Entorno detectado: compose.engineer.yaml${RESET}"
    return
  fi

  if [[ -n "$dev" ]]; then
    COMPOSE=(docker compose)
    echo -e "${GREEN}Entorno detectado: compose.yaml${RESET}"
    return
  fi

  echo -e "${RED}No hay contenedores de SecureShop levantados.${RESET}"
  echo "Levanta uno de estos:"
  echo "  docker compose up -d"
  echo "  docker compose -f compose.engineer.yaml up -d"
  exit 1
}

users_sql() {
  "${COMPOSE[@]}" exec -T users-db \
    psql -U users_app -d users_db -P pager=off -c "$1"
}

products_sql() {
  "${COMPOSE[@]}" exec -T product-db \
    psql -U product_app -d product_db -P pager=off -c "$1"
}

orders_sql() {
  "${COMPOSE[@]}" exec -T order-db sh -c '
    MYSQL_PWD="$MYSQL_PASSWORD" mysql \
      --protocol=tcp -h 127.0.0.1 \
      -u "$MYSQL_USER" "$MYSQL_DATABASE" \
      --table -e "$1"
  ' _ "$1"
}

show_users() {
  users_sql "
    SELECT
      u.id,
      u.username,
      u.email,
      u.estado,
      string_agg(r.rol, ' + ' ORDER BY r.rol) AS roles
    FROM users u
    LEFT JOIN user_roles ur ON ur.user_id = u.id AND ur.estado = TRUE
    LEFT JOIN roles r ON r.id = ur.role_id AND r.estado = TRUE
    WHERE u.fecha_eliminacion IS NULL
    GROUP BY u.id, u.username, u.email, u.estado
    ORDER BY u.username;
  "
}

show_roles() {
  users_sql "
    SELECT id, rol, estado, fecha_creacion
    FROM roles
    WHERE fecha_eliminacion IS NULL
    ORDER BY rol;
  "
}

show_user_roles() {
  users_sql "
    SELECT
      u.username,
      r.rol,
      ur.estado,
      ur.fecha_asignacion
    FROM user_roles ur
    JOIN users u ON u.id = ur.user_id
    JOIN roles r ON r.id = ur.role_id
    ORDER BY u.username, r.rol;
  "
}

show_users_audit() {
  users_sql "
    SELECT
      action,
      actor_username,
      target_username,
      role_name,
      details,
      ip,
      request_id,
      created_at
    FROM audit_logs
    ORDER BY created_at DESC
    LIMIT 100;
  "
}

show_products() {
  products_sql "
    SELECT
      sku,
      nombre,
      precio_venta,
      stock,
      stock_minimo,
      CASE WHEN stock <= 3 THEN 'SÍ' ELSE 'NO' END AS llenar_stock
    FROM products
    WHERE fecha_eliminacion IS NULL
    ORDER BY stock ASC, nombre ASC;
  "
}

show_categories() {
  products_sql "
    SELECT id, codigo, nombre, estado
    FROM categories
    WHERE fecha_eliminacion IS NULL
    ORDER BY nombre;
  "
}

show_product_categories() {
  products_sql "
    SELECT
      p.sku,
      p.nombre AS producto,
      c.codigo AS categoria,
      pc.estado
    FROM product_categories pc
    JOIN products p ON p.id = pc.product_id
    JOIN categories c ON c.id = pc.category_id
    ORDER BY p.sku, c.codigo;
  "
}

show_reservations() {
  products_sql "
    SELECT
      order_id,
      product_id,
      quantity,
      status,
      expires_at,
      created_at
    FROM stock_reservations
    ORDER BY created_at DESC
    LIMIT 100;
  "
}

show_product_audit() {
  products_sql "
    SELECT
      actor_username,
      action,
      product_sku,
      previous_stock,
      quantity,
      new_stock,
      created_at
    FROM product_audit_logs
    ORDER BY created_at DESC
    LIMIT 100;
  "
}

show_orders() {
  orders_sql "
    SELECT
      o.id,
      o.order_status,
      o.total,
      o.user_id,
      ku.username AS cliente,
      o.created_at
    FROM orders o
    LEFT JOIN known_users ku ON ku.user_id = o.user_id
    ORDER BY o.created_at DESC
    LIMIT 100;
  "
}

show_order_detail() {
  local uuid
  read -r -p "UUID de la orden/factura: " uuid

  if [[ ! "$uuid" =~ ^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$ ]]; then
    echo -e "${RED}UUID inválido.${RESET}"
    return
  fi

  echo
  echo -e "${CYAN}Orden:${RESET}"
  orders_sql "SELECT id, order_status, total, user_id, observations, created_at, updated_at FROM orders WHERE id = '$uuid';"

  echo
  echo -e "${CYAN}Detalle:${RESET}"
  orders_sql "SELECT product_sku, product_name, quantity, unit_price, subtotal FROM order_items WHERE order_id = '$uuid';"

  echo
  echo -e "${CYAN}Auditoría de la orden:${RESET}"
  orders_sql "SELECT actor_username, actor_role, action, previous_status, new_status, total, reason, created_at FROM order_audit_logs WHERE order_id = '$uuid' ORDER BY created_at;"
}

show_order_audit() {
  orders_sql "
    SELECT
      actor_username,
      actor_role,
      action,
      order_id,
      previous_status,
      new_status,
      total,
      customer_username,
      reason,
      request_id,
      created_at
    FROM order_audit_logs
    ORDER BY created_at DESC
    LIMIT 100;
  "
}

show_known_users() {
  orders_sql "
    SELECT user_id, username, email, roles, active, synced_at
    FROM known_users
    ORDER BY username;
  "
}

show_known_products() {
  orders_sql "
    SELECT product_id, sku, name, price, stock_available, synced_at
    FROM known_products
    ORDER BY sku;
  "
}

show_stock_by_sku() {
  local sku
  read -r -p "SKU del producto: " sku
  sku="${sku^^}"

  if [[ ! "$sku" =~ ^[A-Z0-9_-]+$ ]]; then
    echo -e "${RED}SKU inválido.${RESET}"
    return
  fi

  products_sql "
    SELECT
      sku,
      nombre,
      precio_venta,
      stock,
      stock_minimo,
      CASE WHEN stock <= 3 THEN 'SÍ' ELSE 'NO' END AS llenar_stock
    FROM products
    WHERE UPPER(sku) = '$sku'
      AND fecha_eliminacion IS NULL;
  "
}

show_summary() {
  echo -e "${CYAN}Resumen general${RESET}"

  users_sql "
    SELECT
      (SELECT COUNT(*) FROM users WHERE fecha_eliminacion IS NULL) AS usuarios,
      (SELECT COUNT(*) FROM roles WHERE fecha_eliminacion IS NULL) AS roles,
      (SELECT COUNT(*) FROM audit_logs) AS auditorias_usuarios;
  "

  products_sql "
    SELECT
      (SELECT COUNT(*) FROM products WHERE fecha_eliminacion IS NULL) AS productos,
      (SELECT COUNT(*) FROM stock_reservations) AS reservas_stock,
      (SELECT COUNT(*) FROM product_audit_logs) AS auditorias_productos,
      (SELECT COUNT(*) FROM products WHERE fecha_eliminacion IS NULL AND stock <= 3) AS productos_bajo_stock;
  "

  orders_sql "
    SELECT
      (SELECT COUNT(*) FROM orders) AS ordenes,
      (SELECT COUNT(*) FROM order_items) AS items,
      (SELECT COUNT(*) FROM order_audit_logs) AS auditorias_ordenes,
      (SELECT COUNT(*) FROM orders WHERE order_status = 'PENDING') AS pendientes,
      (SELECT COUNT(*) FROM orders WHERE order_status = 'CANCELLED') AS canceladas;
  "
}

show_tables() {
  echo -e "${CYAN}Tablas Users DB:${RESET}"
  users_sql "\dt"

  echo
  echo -e "${CYAN}Tablas Products DB:${RESET}"
  products_sql "\dt"

  echo
  echo -e "${CYAN}Tablas Orders DB:${RESET}"
  orders_sql "SHOW TABLES;"
}

show_status() {
  "${COMPOSE[@]}" ps
}

open_console() {
  echo "1) Users DB"
  echo "2) Products DB"
  echo "3) Orders DB"
  read -r -p "Opción: " option

  case "$option" in
    1) "${COMPOSE[@]}" exec users-db psql -U users_app -d users_db ;;
    2) "${COMPOSE[@]}" exec product-db psql -U product_app -d product_db ;;
    3)
      "${COMPOSE[@]}" exec order-db sh -c '
        MYSQL_PWD="$MYSQL_PASSWORD" mysql \
          --protocol=tcp -h 127.0.0.1 \
          -u "$MYSQL_USER" "$MYSQL_DATABASE"
      '
      ;;
    *) echo -e "${RED}Opción inválida.${RESET}" ;;
  esac
}

show_menu() {
  clear
  echo -e "${BOLD}${CYAN}"
  echo "============================================================"
  echo "        SecureShop - Menú de Base de Datos"
  echo "============================================================"
  echo -e "${RESET}"
  echo "  1) Usuarios y sus roles"
  echo "  2) Roles"
  echo "  3) Asignaciones usuario-rol"
  echo "  4) Auditoría de usuarios/roles"
  echo "  5) Productos y stock"
  echo "  6) Categorías"
  echo "  7) Relaciones producto-categoría"
  echo "  8) Reservas de stock"
  echo "  9) Auditoría de stock del operador"
  echo " 10) Órdenes/facturas"
  echo " 11) Detalle de una orden/factura por UUID"
  echo " 12) Auditoría de órdenes"
  echo " 13) Usuarios espejo en Orders"
  echo " 14) Productos espejo en Orders"
  echo " 15) Consultar stock por SKU"
  echo " 16) Resumen general"
  echo " 17) Ver tablas de las 3 bases"
  echo " 18) Estado de contenedores"
  echo " 19) Abrir consola SQL interactiva"
  echo " 20) Salir"
  echo
}

main() {
  detect_compose
  pause

  while true; do
    show_menu
    if ! read -r -p "Selecciona una opción: " option; then
      echo
      exit 0
    fi

    case "$option" in
      1) show_users ;;
      2) show_roles ;;
      3) show_user_roles ;;
      4) show_users_audit ;;
      5) show_products ;;
      6) show_categories ;;
      7) show_product_categories ;;
      8) show_reservations ;;
      9) show_product_audit ;;
      10) show_orders ;;
      11) show_order_detail ;;
      12) show_order_audit ;;
      13) show_known_users ;;
      14) show_known_products ;;
      15) show_stock_by_sku ;;
      16) show_summary ;;
      17) show_tables ;;
      18) show_status ;;
      19) open_console ;;
      20)
        echo -e "${GREEN}Hasta luego.${RESET}"
        exit 0
        ;;
      *)
        echo -e "${RED}Opción inválida.${RESET}"
        ;;
    esac

    pause
  done
}

main
