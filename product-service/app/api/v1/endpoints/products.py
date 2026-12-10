from uuid import UUID

from fastapi import (
    APIRouter,
    Depends,
    HTTPException,
    Query,
    status,
)

from sqlalchemy import func, select
from sqlalchemy.exc import (
    IntegrityError,
)

from sqlalchemy.orm import Session

from app.api.deps import get_db

from app.crud.product import (
    create_product,
    delete_product,
    get_product,
    get_products,
    update_product,
)

from app.models.product import Product
from app.models.product_audit_log import ProductAuditLog

from app.schemas.auth import (
    AuthenticatedUser,
)

from app.schemas.product import (
    BulkRestockRequest,
    BulkRestockResponse,
    OperatorProductStockRead,
    ProductCreate,
    ProductRead,
    ProductSummary,
    ProductUpdate,
    RestockRequest,
    RestockResponse,
)

from app.security.dependencies import (
    require_roles,
)

from app.security.roles import (
    OPERATOR_ONLY,
    PRODUCT_WRITE_ROLES,
    READ_ROLES,
)

router = APIRouter(
    prefix="/products",
    tags=["Products"],
)


# ============================================================
# CREAR
# ADMIN / OPERADOR
# ============================================================


@router.post(
    "/",
    response_model=ProductRead,
    status_code=status.HTTP_201_CREATED,
)
def create_product_endpoint(
    payload: ProductCreate,
    _current_user: AuthenticatedUser = Depends(require_roles(*PRODUCT_WRITE_ROLES)),
    db: Session = Depends(get_db),
):

    try:

        return create_product(
            db,
            payload,
        )

    except IntegrityError:

        db.rollback()

        raise HTTPException(
            status_code=409,
            detail=("Ya existe un producto " "con ese SKU"),
        )


# ============================================================
# LISTAR
# ADMIN / OPERADOR / CLIENTE
# ============================================================


@router.get(
    "/",
    response_model=list[ProductSummary],
)
def list_products_endpoint(
    page: int = Query(
        1,
        ge=1,
    ),
    limit: int = Query(
        20,
        ge=1,
        le=100,
    ),
    only_available: bool = Query(
        False,
        description="Si es true, solo devuelve productos con stock mayor a cero",
    ),
    _current_user: AuthenticatedUser = Depends(require_roles(*READ_ROLES)),
    db: Session = Depends(get_db),
):

    skip = (page - 1) * limit

    return get_products(
        db,
        skip=skip,
        limit=limit,
        only_available=only_available,
    )


@router.get(
    "/available",
    response_model=list[ProductSummary],
    summary="Listar productos disponibles",
)
def list_available_products_endpoint(
    page: int = Query(
        1,
        ge=1,
    ),
    limit: int = Query(
        20,
        ge=1,
        le=100,
    ),
    _current_user: AuthenticatedUser = Depends(require_roles(*READ_ROLES)),
    db: Session = Depends(get_db),
):

    skip = (page - 1) * limit

    return get_products(
        db,
        skip=skip,
        limit=limit,
        only_available=True,
    )


@router.get(
    "/operator/stock",
    response_model=list[OperatorProductStockRead],
    summary="Listar stock para operador",
)
def operator_stock_list(
    page: int = Query(1, ge=1),
    limit: int = Query(100, ge=1, le=100),
    _current_user: AuthenticatedUser = Depends(require_roles(*OPERATOR_ONLY)),
    db: Session = Depends(get_db),
):

    skip = (page - 1) * limit

    products = db.scalars(
        select(Product)
        .where(
            Product.estado.is_(True),
            Product.fecha_eliminacion.is_(None),
        )
        .order_by(Product.stock.asc(), Product.nombre.asc())
        .offset(skip)
        .limit(limit)
    ).all()

    result: list[OperatorProductStockRead] = []

    for product in products:

        low_stock = product.stock <= 3

        result.append(
            OperatorProductStockRead(
                sku=product.sku,
                nombre=product.nombre,
                precio_venta=product.precio_venta,
                stock=product.stock,
                stock_minimo=product.stock_minimo,
                low_stock=low_stock,
                alert="Se debe llenar el stock" if low_stock else None,
            )
        )

    return result


def _restock_response(
    product: Product,
    previous_stock: int,
    added: int,
) -> RestockResponse:

    low_stock = product.stock <= 3

    return RestockResponse(
        sku=product.sku,
        nombre=product.nombre,
        previous_stock=previous_stock,
        added=added,
        new_stock=product.stock,
        low_stock=low_stock,
        alert="Se debe llenar el stock" if low_stock else None,
        message=(
            f"Stock actualizado para {product.sku}: "
            f"{previous_stock} -> {product.stock}"
        ),
    )


@router.post(
    "/operator/restock",
    response_model=RestockResponse,
    summary="Agregar stock a un producto por SKU",
)
def operator_restock(
    payload: RestockRequest,
    current_user: AuthenticatedUser = Depends(require_roles(*OPERATOR_ONLY)),
    db: Session = Depends(get_db),
):

    try:

        product = db.scalars(
            select(Product)
            .where(
                func.lower(Product.sku) == payload.sku.strip().lower(),
                Product.estado.is_(True),
                Product.fecha_eliminacion.is_(None),
            )
            .with_for_update()
        ).one_or_none()

        if product is None:

            raise HTTPException(
                status_code=status.HTTP_404_NOT_FOUND,
                detail=f"Producto no encontrado: {payload.sku}",
            )

        previous_stock = product.stock
        product.stock += payload.quantity

        db.add(
            ProductAuditLog(
                actor_id=current_user.userId,
                actor_username=current_user.username,
                action="STOCK_RESTOCK",
                product_id=product.id,
                product_sku=product.sku,
                previous_stock=previous_stock,
                quantity=payload.quantity,
                new_stock=product.stock,
            )
        )

        db.commit()
        db.refresh(product)

        return _restock_response(product, previous_stock, payload.quantity)

    except HTTPException:

        db.rollback()
        raise

    except Exception:

        db.rollback()
        raise


@router.post(
    "/operator/restock/bulk",
    response_model=BulkRestockResponse,
    summary="Agregar stock a varios productos por SKU",
)
def operator_restock_bulk(
    payload: BulkRestockRequest,
    current_user: AuthenticatedUser = Depends(require_roles(*OPERATOR_ONLY)),
    db: Session = Depends(get_db),
):

    skus = [item.sku.strip().upper() for item in payload.items]

    if len(skus) != len(set(skus)):

        raise HTTPException(
            status_code=status.HTTP_400_BAD_REQUEST,
            detail="No se puede repetir el mismo SKU en una reposición masiva",
        )

    try:

        products = db.scalars(
            select(Product)
            .where(
                func.upper(Product.sku).in_(skus),
                Product.estado.is_(True),
                Product.fecha_eliminacion.is_(None),
            )
            .order_by(Product.sku)
            .with_for_update()
        ).all()

        products_by_sku = {
            product.sku.upper(): product
            for product in products
        }

        missing = [
            sku
            for sku in skus
            if sku not in products_by_sku
        ]

        if missing:

            raise HTTPException(
                status_code=status.HTTP_404_NOT_FOUND,
                detail=(
                    "Productos no encontrados: "
                    + ", ".join(missing)
                ),
            )

        responses: list[RestockResponse] = []

        for item in payload.items:

            product = products_by_sku[item.sku.strip().upper()]
            previous_stock = product.stock
            product.stock += item.quantity

            db.add(
                ProductAuditLog(
                    actor_id=current_user.userId,
                    actor_username=current_user.username,
                    action="STOCK_RESTOCK_BULK",
                    product_id=product.id,
                    product_sku=product.sku,
                    previous_stock=previous_stock,
                    quantity=item.quantity,
                    new_stock=product.stock,
                )
            )

            responses.append(
                _restock_response(
                    product,
                    previous_stock,
                    item.quantity,
                )
            )

        db.commit()

        for product in products:
            db.refresh(product)

        return BulkRestockResponse(items=responses)

    except HTTPException:

        db.rollback()
        raise

    except Exception:

        db.rollback()
        raise


# ============================================================
# CONSULTAR
# ADMIN / OPERADOR / CLIENTE
# ============================================================


@router.get(
    "/{product_id}",
    response_model=ProductRead,
)
def get_product_endpoint(
    product_id: UUID,
    _current_user: AuthenticatedUser = Depends(require_roles(*READ_ROLES)),
    db: Session = Depends(get_db),
):

    db_obj = get_product(
        db,
        product_id,
    )

    if not db_obj:

        raise HTTPException(
            status_code=404,
            detail=("Producto no encontrado"),
        )

    return db_obj


# ============================================================
# ACTUALIZAR
# ADMIN / OPERADOR
# ============================================================


@router.patch(
    "/{product_id}",
    response_model=ProductRead,
)
def update_product_endpoint(
    product_id: UUID,
    payload: ProductUpdate,
    _current_user: AuthenticatedUser = Depends(require_roles(*PRODUCT_WRITE_ROLES)),
    db: Session = Depends(get_db),
):

    db_obj = get_product(
        db,
        product_id,
    )

    if not db_obj:

        raise HTTPException(
            status_code=404,
            detail=("Producto no encontrado"),
        )

    try:

        return update_product(
            db,
            db_obj,
            payload,
        )

    except IntegrityError:

        db.rollback()

        raise HTTPException(
            status_code=409,
            detail=("Conflicto al actualizar " "el producto"),
        )


# ============================================================
# ELIMINAR
# SOLO ADMIN
# ============================================================


@router.delete(
    "/{product_id}",
    response_model=ProductRead,
)
def delete_product_endpoint(
    product_id: UUID,
    _current_user: AuthenticatedUser = Depends(require_roles(*OPERATOR_ONLY)),
    db: Session = Depends(get_db),
):

    db_obj = get_product(
        db,
        product_id,
    )

    if not db_obj:

        raise HTTPException(
            status_code=404,
            detail=("Producto no encontrado"),
        )

    return delete_product(
        db,
        db_obj,
    )
