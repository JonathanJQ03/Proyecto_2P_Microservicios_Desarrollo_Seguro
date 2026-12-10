from datetime import datetime
from decimal import Decimal
from uuid import UUID

from pydantic import BaseModel, ConfigDict, Field


class ProductBase(BaseModel):
    sku: str = Field(min_length=2, max_length=50)
    nombre: str = Field(min_length=2, max_length=150)
    descripcion: str | None = Field(default=None, max_length=1000)
    marca: str | None = Field(default=None, max_length=100)
    precio_venta: Decimal = Field(gt=0)
    stock: int = Field(ge=0)
    stock_minimo: int = Field(ge=0)
    estado: bool = True


class ProductCreate(ProductBase):
    pass


class ProductUpdate(BaseModel):
    sku: str | None = Field(default=None, min_length=2, max_length=50)
    nombre: str | None = Field(default=None, min_length=2, max_length=150)
    descripcion: str | None = Field(default=None, max_length=1000)
    marca: str | None = Field(default=None, max_length=100)
    precio_venta: Decimal | None = Field(default=None, gt=0)
    stock: int | None = Field(default=None, ge=0)
    stock_minimo: int | None = Field(default=None, ge=0)
    estado: bool | None = None


class ProductRead(ProductBase):
    id: UUID
    fecha_creacion: datetime
    fecha_actualizacion: datetime
    fecha_eliminacion: datetime | None = None

    model_config = ConfigDict(from_attributes=True)


class ProductSummary(BaseModel):
    sku: str
    nombre: str
    precio_venta: Decimal
    stock: int

    model_config = ConfigDict(from_attributes=True)


class OperatorProductStockRead(BaseModel):
    sku: str
    nombre: str
    precio_venta: Decimal
    stock: int
    stock_minimo: int
    low_stock: bool
    alert: str | None


class RestockItemRequest(BaseModel):
    sku: str = Field(min_length=2, max_length=50)
    quantity: int = Field(gt=0, le=10000)


class RestockRequest(RestockItemRequest):
    pass


class BulkRestockRequest(BaseModel):
    items: list[RestockItemRequest] = Field(min_length=1, max_length=100)


class RestockResponse(BaseModel):
    sku: str
    nombre: str
    previous_stock: int
    added: int
    new_stock: int
    low_stock: bool
    alert: str | None
    message: str


class BulkRestockResponse(BaseModel):
    items: list[RestockResponse]