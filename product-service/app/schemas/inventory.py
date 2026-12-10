from datetime import datetime
from decimal import Decimal
from uuid import UUID

from pydantic import (
    BaseModel,
    ConfigDict,
    Field,
    alias_generators,
)


class CamelModel(BaseModel):
    model_config = ConfigDict(
        alias_generator=alias_generators.to_camel,
        populate_by_name=True,
    )


class ReservationItemRequest(CamelModel):
    product_id: UUID
    quantity: int = Field(gt=0, le=100)


class ReservationRequest(CamelModel):
    order_id: UUID
    user_id: UUID
    items: list[ReservationItemRequest] = Field(min_length=1, max_length=100)


class ReservationItemResponse(CamelModel):
    reservation_id: UUID
    product_id: UUID
    product_sku: str
    product_name: str
    unit_price: Decimal
    quantity: int
    remaining_stock: int


class ReservationResponse(CamelModel):
    reservation_group_id: UUID
    order_id: UUID
    status: str
    expires_at: datetime
    items: list[ReservationItemResponse]


class ReleaseReservationsRequest(CamelModel):
    reservation_ids: list[UUID] = Field(min_length=1, max_length=100)


class ConfirmReservationRequest(CamelModel):
    order_id: UUID


class ResolveProductItem(CamelModel):
    product_id: UUID | None = None
    sku: str | None = None
    nombre: str | None = None


class ResolveProductsRequest(CamelModel):
    items: list[ResolveProductItem] = Field(min_length=1, max_length=100)


class ResolvedProduct(CamelModel):
    product_id: UUID
    sku: str
    nombre: str
    precio_venta: Decimal
    stock: int


class ResolveProductsResponse(CamelModel):
    items: list[ResolvedProduct]
