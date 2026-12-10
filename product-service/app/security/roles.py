ROLE_ADMIN = "ADMIN"
ROLE_OPERATOR = "OPERADOR"
ROLE_CLIENT = "CLIENTE"
ROLE_VENDOR = "VENDEDOR"
ROLE_COLLECTOR = "RECAUDADOR"

# Todos los usuarios autenticados
READ_ROLES = (
    ROLE_ADMIN,
    ROLE_OPERATOR,
    ROLE_CLIENT,
    ROLE_VENDOR,
    ROLE_COLLECTOR,
)


# Gestión de productos
# ADMIN trabaja solo en Users.
PRODUCT_WRITE_ROLES = (
    ROLE_OPERATOR,
)

# Gestión de categorias
CATEGORY_WRITE_ROLES = (
    ROLE_OPERATOR,
)

# Gestión de relaciones producto-categoría
PRODUCT_CATEGORY_WRITE_ROLES = (
    ROLE_OPERATOR,
)


# Operaciones exclusivas de productos
OPERATOR_ONLY = (ROLE_OPERATOR,)
