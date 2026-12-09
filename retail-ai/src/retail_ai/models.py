"""In-memory records produced by the retail expiry generator."""

from __future__ import annotations

from dataclasses import dataclass, field


@dataclass(frozen=True)
class PriceBand:
    band_id: str
    currency: str
    price_step_vnd: int
    unit_cost_min_vnd: int
    unit_cost_max_vnd: int
    selling_price_min_vnd: int
    selling_price_max_vnd: int


@dataclass(eq=True)
class Product:
    product_id: str
    template_id: str
    sku: str
    brand: str
    name: str
    package_size: str
    category: str
    storage_type: str
    shelf_life_min_days: int
    shelf_life_max_days: int
    unit_cost: int
    selling_price: int
    data_origin: str = "SYNTHETIC"


@dataclass(eq=True)
class Store:
    store_id: str
    name: str
    timezone: str
    data_origin: str = "SYNTHETIC"


@dataclass(eq=True)
class StoreStaff:
    staff_id: str
    store_id: str
    display_name: str
    role: str
    active: bool
    data_origin: str = "SYNTHETIC"


@dataclass(eq=True)
class InventoryLot:
    lot_id: str
    store_id: str
    product_id: str
    quantity_on_hand: int
    received_at: str
    expiry_date: str | None
    shelf_location: str
    status: str
    data_origin: str = "SYNTHETIC"


@dataclass(eq=True)
class RetailDataset:
    products: list[Product] = field(default_factory=list)
    stores: list[Store] = field(default_factory=list)
    store_staff: list[StoreStaff] = field(default_factory=list)
    inventory_lots: list[InventoryLot] = field(default_factory=list)
