from datetime import datetime, timedelta, timezone
from uuid import UUID, uuid4

from fastapi import (
    APIRouter,
    Depends,
    HTTPException,
    status,
)
from sqlalchemy import select, func
from sqlalchemy.orm import Session

from app.api.deps import get_db
from app.models.product import Product
from app.models.stock_reservation import StockReservation
from app.schemas.inventory import (
    ConfirmReservationRequest,
    ReleaseReservationsRequest,
    ReservationItemResponse,
    ReservationRequest,
    ReservationResponse,
    ResolveProductsRequest,
    ResolveProductsResponse,
    ResolvedProduct,
)
from app.security.dependencies import require_internal_token

router = APIRouter(
    prefix="/internal/inventory",
    tags=["Internal Inventory"],
    dependencies=[Depends(require_internal_token)],
)

RESERVATION_TTL_MINUTES = 15


def _product_map(
    db: Session,
    product_ids: list[UUID],
) -> dict[UUID, Product]:

    products = db.scalars(
        select(Product)
        .where(Product.id.in_(product_ids))
        .order_by(Product.id)
    ).all()

    return {
        product.id: product
        for product in products
    }


@router.post(
    "/resolve",
    response_model=ResolveProductsResponse,
    summary="Resolver productos por ID, SKU o nombre",
)
def resolve_products(
    payload: ResolveProductsRequest,
    db: Session = Depends(get_db),
) -> ResolveProductsResponse:

    resolved: list[ResolvedProduct] = []

    for item in payload.items:

        product: Product | None = None

        if item.product_id:

            product = db.scalar(
                select(Product).where(
                    Product.id == item.product_id,
                    Product.estado.is_(True),
                    Product.fecha_eliminacion.is_(None),
                )
            )

        elif item.sku:

            product = db.scalar(
                select(Product).where(
                    func.lower(Product.sku) == item.sku.strip().lower(),
                    Product.estado.is_(True),
                    Product.fecha_eliminacion.is_(None),
                )
            )

        elif item.nombre:

            matches = db.scalars(
                select(Product).where(
                    func.lower(Product.nombre) == item.nombre.strip().lower(),
                    Product.estado.is_(True),
                    Product.fecha_eliminacion.is_(None),
                )
            ).all()

            if len(matches) > 1:

                raise HTTPException(
                    status_code=status.HTTP_409_CONFLICT,
                    detail=(
                        "El nombre del producto es ambiguo. "
                        "Usa el SKU para identificarlo."
                    ),
                )

            product = matches[0] if matches else None

        else:

            raise HTTPException(
                status_code=status.HTTP_400_BAD_REQUEST,
                detail=(
                    "Cada ítem debe indicar productId, sku o nombre"
                ),
            )

        if product is None:

            identificador = (
                str(item.product_id)
                if item.product_id
                else item.sku
                or item.nombre
                or "sin identificador"
            )

            raise HTTPException(
                status_code=status.HTTP_404_NOT_FOUND,
                detail=(
                    "Producto no encontrado o inactivo: "
                    f"{identificador}"
                ),
            )

        resolved.append(
            ResolvedProduct(
                product_id=product.id,
                sku=product.sku,
                nombre=product.nombre,
                precio_venta=product.precio_venta,
                stock=product.stock,
            )
        )

    return ResolveProductsResponse(items=resolved)


def _to_response(
    db: Session,
    reservations: list[StockReservation],
    reservation_status: str | None = None,
) -> ReservationResponse:

    products = _product_map(
        db,
        sorted({reservation.product_id for reservation in reservations}),
    )

    items: list[ReservationItemResponse] = []

    for reservation in reservations:

        product = products.get(reservation.product_id)

        items.append(
            ReservationItemResponse(
                reservation_id=reservation.id,
                product_id=reservation.product_id,
                product_sku=reservation.product_sku,
                product_name=reservation.product_name,
                unit_price=reservation.unit_price,
                quantity=reservation.quantity,
                remaining_stock=product.stock if product else 0,
            )
        )

    first = reservations[0]

    resolved_status = reservation_status or (
        "CONFIRMED"
        if all(item.status == "CONFIRMED" for item in reservations)
        else "ACTIVE"
    )

    return ReservationResponse(
        reservation_group_id=first.group_id,
        order_id=first.order_id,
        status=resolved_status,
        expires_at=first.expires_at,
        items=items,
    )


@router.post(
    "/reserve",
    response_model=ReservationResponse,
    status_code=status.HTTP_201_CREATED,
    summary="Reservar y descontar stock",
)
def reserve_stock(
    payload: ReservationRequest,
    db: Session = Depends(get_db),
) -> ReservationResponse:

    product_ids = [
        item.product_id
        for item in payload.items
    ]

    if len(product_ids) != len(set(product_ids)):

        raise HTTPException(
            status_code=status.HTTP_400_BAD_REQUEST,
            detail=(
                "No se puede repetir el mismo producto "
                "dentro de una reserva"
            ),
        )

    # Se bloquean las reservas existentes de la orden para
    # poder actualizar cantidades sin duplicar descuentos.
    existing = db.scalars(
        select(StockReservation)
        .where(StockReservation.order_id == payload.order_id)
        .order_by(StockReservation.product_id)
        .with_for_update()
    ).all()

    if any(
        reservation.status != "ACTIVE"
        for reservation in existing
    ):

        raise HTTPException(
            status_code=status.HTTP_409_CONFLICT,
            detail=(
                "La orden ya tiene reservas confirmadas, "
                "liberadas o expiradas y no puede modificarse. "
                "Usa una orden nueva."
            ),
        )

    existing_by_product = {
        reservation.product_id: reservation
        for reservation in existing
    }

    products = db.scalars(
        select(Product)
        .where(
            Product.id.in_(product_ids),
            Product.estado.is_(True),
            Product.fecha_eliminacion.is_(None),
        )
        .order_by(Product.id)
        .with_for_update()
    ).all()

    products_by_id = {
        product.id: product
        for product in products
    }

    missing = [
        str(product_id)
        for product_id in product_ids
        if product_id not in products_by_id
    ]

    if missing:

        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND,
            detail=(
                "Producto no encontrado o inactivo: "
                + ", ".join(missing)
            ),
        )

    deltas: dict[UUID, int] = {}

    # Validar todo antes de descontar.
    for item in payload.items:

        product = products_by_id[item.product_id]
        existing_reservation = existing_by_product.get(item.product_id)
        current_quantity = (
            existing_reservation.quantity
            if existing_reservation
            else 0
        )
        delta = item.quantity - current_quantity

        if delta > 0 and product.stock < delta:

            raise HTTPException(
                status_code=status.HTTP_409_CONFLICT,
                detail=(
                    f"Stock insuficiente para {product.nombre} "
                    f"({product.sku}). Disponible: {product.stock}, "
                    f"adicional solicitado: {delta}"
                ),
            )

        deltas[item.product_id] = delta

    now = datetime.now(timezone.utc)
    expires_at = now + timedelta(minutes=RESERVATION_TTL_MINUTES)
    group_id = (
        existing[0].group_id
        if existing
        else uuid4()
    )
    reservations: list[StockReservation] = list(existing)

    try:

        for item in payload.items:

            product = products_by_id[item.product_id]
            existing_reservation = existing_by_product.get(item.product_id)
            delta = deltas[item.product_id]

            if delta > 0:
                product.stock -= delta
            elif delta < 0:
                product.stock += abs(delta)

            if existing_reservation:

                existing_reservation.quantity = item.quantity
                existing_reservation.unit_price = product.precio_venta
                existing_reservation.product_name = product.nombre
                existing_reservation.product_sku = product.sku
                existing_reservation.expires_at = expires_at

            else:

                reservation = StockReservation(
                    group_id=group_id,
                    order_id=payload.order_id,
                    user_id=payload.user_id,
                    product_id=product.id,
                    quantity=item.quantity,
                    unit_price=product.precio_venta,
                    product_name=product.nombre,
                    product_sku=product.sku,
                    status="ACTIVE",
                    expires_at=expires_at,
                )

                db.add(reservation)
                reservations.append(reservation)

        db.commit()

    except Exception:

        db.rollback()
        raise

    return _to_response(db, reservations)


@router.post(
    "/release",
    response_model=ReservationResponse,
    summary="Liberar reservas y devolver stock",
)
def release_stock(
    payload: ReleaseReservationsRequest,
    db: Session = Depends(get_db),
) -> ReservationResponse:

    reservation_ids = list(set(payload.reservation_ids))

    reservations = db.scalars(
        select(StockReservation)
        .where(StockReservation.id.in_(reservation_ids))
        .order_by(StockReservation.product_id)
        .with_for_update()
    ).all()

    if len(reservations) != len(reservation_ids):

        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND,
            detail="Una o más reservas no existen",
        )

    now = datetime.now(timezone.utc)

    try:

        for reservation in reservations:

            if reservation.status == "RELEASED":
                continue

            if reservation.status == "EXPIRED":
                continue

            if reservation.status not in ("ACTIVE", "CONFIRMED"):

                raise HTTPException(
                    status_code=status.HTTP_409_CONFLICT,
                    detail=(
                        "Solo se pueden liberar reservas ACTIVE o CONFIRMED. "
                        f"Reserva {reservation.id} está "
                        f"{reservation.status}"
                    ),
                )

            product = db.scalars(
                select(Product)
                .where(Product.id == reservation.product_id)
                .with_for_update()
            ).one()

            product.stock += reservation.quantity
            reservation.status = "RELEASED"
            reservation.released_at = now

        db.commit()

    except HTTPException:

        db.rollback()
        raise

    except Exception:

        db.rollback()
        raise

    return _to_response(
        db,
        reservations,
        reservation_status="RELEASED",
    )


@router.post(
    "/confirm",
    response_model=ReservationResponse,
    summary="Confirmar reservas de una orden",
)
def confirm_stock(
    payload: ConfirmReservationRequest,
    db: Session = Depends(get_db),
) -> ReservationResponse:

    reservations = db.scalars(
        select(StockReservation)
        .where(StockReservation.order_id == payload.order_id)
        .order_by(StockReservation.product_id)
        .with_for_update()
    ).all()

    if not reservations:

        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND,
            detail="La orden no tiene reservas de stock",
        )

    now = datetime.now(timezone.utc)

    try:

        for reservation in reservations:

            if reservation.status == "CONFIRMED":
                continue

            if reservation.status != "ACTIVE":

                raise HTTPException(
                    status_code=status.HTTP_409_CONFLICT,
                    detail=(
                        "La reserva ya no está activa: "
                        f"{reservation.id} ({reservation.status})"
                    ),
                )

            reservation.status = "CONFIRMED"
            reservation.confirmed_at = now

        db.commit()

    except HTTPException:

        db.rollback()
        raise

    except Exception:

        db.rollback()
        raise

    return _to_response(
        db,
        reservations,
        reservation_status="CONFIRMED",
    )
