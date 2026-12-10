#!/usr/bin/env python3
"""Pruebas reproducibles de la evaluación conjunta.

Requiere servicios levantados, cuentas seed y EVAL_USERS_PASSWORD en el
entorno. No imprime ni guarda tokens o contraseñas.
"""
import json, os, subprocess, sys, uuid
from datetime import datetime, timezone
from pathlib import Path
from urllib.error import HTTPError, URLError
from urllib.request import Request, urlopen

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / "tests" / "evidence" / "evaluation-smoke.json"
USERS = os.getenv("USERS_BASE_URL", "http://localhost:3001/api/v1")
PRODUCTS = os.getenv("PRODUCTS_BASE_URL", "http://localhost:8000")
ORDERS = os.getenv("ORDERS_BASE_URL", "http://localhost:8080/api/v1")
PASSWORD = os.getenv("EVAL_USERS_PASSWORD")
if not PASSWORD:
    print("Falta EVAL_USERS_PASSWORD; no se usa ninguna contraseña del repositorio.", file=sys.stderr)
    sys.exit(2)

results = []
def order_counts():
    if os.getenv("EVAL_DB_CHECK") != "1":
        return None
    compose = ["docker", "compose", "--env-file", os.getenv("COMPOSE_ENV_FILE", ".env.example"),
               "-f", os.getenv("COMPOSE_FILE", "compose.yaml"), "exec", "-T",
               os.getenv("ORDER_DB_SERVICE", "order-db"), "sh", "-c",
               'MYSQL_PWD="$MYSQL_PASSWORD" mysql -u "$MYSQL_USER" "$MYSQL_DATABASE" -N -B -e "SELECT COUNT(*) FROM orders; SELECT COUNT(*) FROM order_items;"']
    return subprocess.check_output(compose, text=True).strip()

def call(name, method, url, payload=None, token=None, expected=()):
    headers = {"Content-Type": "application/json", "X-Request-Id": str(uuid.uuid4())}
    if token:
        headers["Authorization"] = "Bearer " + token
    body = None if payload is None else json.dumps(payload).encode()
    try:
        with urlopen(Request(url, data=body, headers=headers, method=method), timeout=20) as response:
            status, raw = response.status, response.read()
    except HTTPError as error:
        status, raw = error.code, error.read()
    except URLError as error:
        status, raw = 0, str(error).encode()
    try:
        data = json.loads(raw)
    except ValueError:
        data = {}
    ok = status in expected
    results.append({"caso": name, "http": status, "esperado": list(expected), "cumple": ok})
    return data, status

def login(identifier):
    data, status = call("login " + identifier, "POST", USERS + "/auth/login",
                        {"identifier": identifier, "password": PASSWORD}, expected=(200,))
    if status != 200 or "accessToken" not in data:
        raise RuntimeError("No se pudo autenticar la cuenta seed " + identifier)
    return data["accessToken"]

orders_origin = ORDERS[:-len("/api/v1")] if ORDERS.endswith("/api/v1") else ORDERS
for name, url in (("usuarios", USERS + "/health"), ("productos", PRODUCTS + "/health"), ("ordenes", orders_origin + "/health")):
    call(name, "GET", url, expected=(200,))
admin, client, collector, other = (login("jperez"), login("mgomez"),
                                   login("rvera"), login("lcastro"))
payload = {"observations": "evaluacion-smoke", "items": [{"sku": "PROD-002", "quantity": 1}]}
call("anónimo no crea", "POST", ORDERS + "/orders", payload, expected=(401,))
call("ADMIN no crea", "POST", ORDERS + "/orders", payload, admin, expected=(403,))
call("cantidad inválida", "POST", ORDERS + "/orders", {"items": [{"sku": "PROD-002", "quantity": 0}]}, client, expected=(400,))
created, status = call("cliente crea checkout", "POST", ORDERS + "/orders?checkout=true", payload, client, expected=(201,))
order_id = created.get("order", {}).get("id")
if order_id:
    call("cliente consulta propia", "GET", ORDERS + "/orders/" + order_id, token=client, expected=(200,))
    call("cliente ajeno rechazado", "GET", ORDERS + "/orders/" + order_id, token=other, expected=(403, 404))
    call("recaudador acepta", "POST", ORDERS + "/orders/" + order_id + "/accept", token=collector, expected=(200,))
    call("factura", "GET", ORDERS + "/orders/" + order_id + "/invoice", token=client, expected=(200,))
before = order_counts()
call("producto inexistente rechazado", "POST", ORDERS + "/orders", {"items": [{"sku": "NO-EXISTE-" + uuid.uuid4().hex[:8], "quantity": 1}]}, client, expected=(404,))
after = order_counts()
if before is not None:
    results[-1].update(bd_antes=before, bd_despues=after, sin_cambios=before == after)
    if before != after:
        raise AssertionError("SKU inexistente alteró orders/order_items")

report = {"fecha": datetime.now(timezone.utc).isoformat(), "pruebas": results,
          "tokens_almacenados": False,
          "alcance": "Smoke HTTP reproducible; requiere complementar rollback SQL y pruebas de concurrencia en CI."}
OUT.parent.mkdir(parents=True, exist_ok=True)
OUT.write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n")
print(f"Pruebas: {sum(1 for r in results if r['cumple'])}/{len(results)} correctas")
print(f"Evidencia: {OUT}")
if not all(r["cumple"] for r in results):
    sys.exit(1)
