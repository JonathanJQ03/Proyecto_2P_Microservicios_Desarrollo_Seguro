from datetime import datetime, timezone

from sqlalchemy import select

from app.db.session import SessionLocal
from app.models.product import Product
from app.models.stock_reservation import StockReservation


def release_expired_reservations() -> int:
    """Libera reservas ACTIVE vencidas y devuelve el stock."""

    db = SessionLocal()

    try:

        now = datetime.now(timezone.utc)

        reservations = db.scalars(
            select(StockReservation)
            .where(
                StockReservation.status == "ACTIVE",
                StockReservation.expires_at < now,
            )
            .order_by(StockReservation.product_id)
            .with_for_update(skip_locked=True)
        ).all()

        for reservation in reservations:

            product = db.scalars(
                select(Product)
                .where(Product.id == reservation.product_id)
                .with_for_update()
            ).one()

            product.stock += reservation.quantity
            reservation.status = "EXPIRED"
            reservation.released_at = now

        if reservations:
            db.commit()
            return len(reservations)

        db.rollback()
        return 0

    except Exception:

        db.rollback()
        raise

    finally:

        db.close()
