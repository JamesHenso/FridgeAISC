"""Cross-table and temporal validation for generated datasets."""

from __future__ import annotations

from collections import Counter
from datetime import date
from typing import Any

from .distributions import allocate_counts
from .models import RetailDataset


def classify_expiry(expiry_date: str | None, as_of: str, *, near_expiry_days: int) -> str:
    if expiry_date is None or expiry_date == "":
        return "missing_expiry"
    delta = (date.fromisoformat(expiry_date) - date.fromisoformat(as_of)).days
    if delta < 0:
        return "expired"
    if delta == 0:
        return "expires_today"
    if delta <= near_expiry_days:
        return "near_expiry"
    return "safe"


def _require_unique(values: list[str], label: str) -> None:
    if len(values) != len(set(values)):
        raise ValueError(f"duplicate {label}")


def validate_dataset(dataset: RetailDataset, settings: dict[str, Any]) -> None:
    scale = settings["scale"]
    expected_lots = scale["store_count"] * scale["lots_per_store"]
    expected_counts = {
        "products": scale["product_count"],
        "stores": scale["store_count"],
        "store_staff": scale["store_count"] * scale["staff_per_store"],
        "inventory_lots": expected_lots,
    }
    for table, expected in expected_counts.items():
        actual = len(getattr(dataset, table))
        if actual != expected:
            raise ValueError(f"{table} row count is {actual}; expected {expected}")

    _require_unique([row.product_id for row in dataset.products], "product_id")
    _require_unique([row.sku for row in dataset.products], "sku")
    _require_unique([row.store_id for row in dataset.stores], "store_id")
    _require_unique([row.staff_id for row in dataset.store_staff], "staff_id")
    _require_unique([row.lot_id for row in dataset.inventory_lots], "lot_id")

    store_ids = {store.store_id for store in dataset.stores}
    products = {product.product_id: product for product in dataset.products}
    for staff in dataset.store_staff:
        if staff.store_id not in store_ids:
            raise ValueError(f"staff {staff.staff_id} references unknown store {staff.store_id}")
        if staff.data_origin != "SYNTHETIC":
            raise ValueError(f"staff {staff.staff_id} must be SYNTHETIC")

    as_of = date.fromisoformat(settings["as_of"])
    near_threshold = max(int(day) for day in settings["near_expiry_days"])
    scenario_counts: Counter[str] = Counter()
    near_counts: Counter[str] = Counter()
    lots_per_store: Counter[str] = Counter()
    for lot in dataset.inventory_lots:
        if lot.store_id not in store_ids:
            raise ValueError(f"lot {lot.lot_id} references unknown store {lot.store_id}")
        if lot.product_id not in products:
            raise ValueError(f"lot {lot.lot_id} references unknown product {lot.product_id}")
        if lot.quantity_on_hand < 0:
            raise ValueError(f"lot {lot.lot_id} has negative quantity")
        expected_status = "DEPLETED" if lot.quantity_on_hand == 0 else "ACTIVE"
        if lot.status != expected_status:
            raise ValueError(f"lot {lot.lot_id} has status inconsistent with quantity")
        if lot.data_origin != "SYNTHETIC":
            raise ValueError(f"lot {lot.lot_id} must be SYNTHETIC")

        received = date.fromisoformat(lot.received_at)
        if received > as_of:
            raise ValueError(f"lot {lot.lot_id} was received after as_of")
        if lot.expiry_date is not None:
            expiry = date.fromisoformat(lot.expiry_date)
            if received > expiry:
                raise ValueError(f"lot {lot.lot_id} expires before it was received")
            product = products[lot.product_id]
            shelf_life = (expiry - received).days
            if not product.shelf_life_min_days <= shelf_life <= product.shelf_life_max_days:
                raise ValueError(f"lot {lot.lot_id} violates product shelf-life range")

        scenario = classify_expiry(lot.expiry_date, settings["as_of"], near_expiry_days=near_threshold)
        scenario_counts[scenario] += 1
        if scenario == "near_expiry":
            expiry = date.fromisoformat(lot.expiry_date or "")
            near_counts[str((expiry - as_of).days)] += 1
        lots_per_store[lot.store_id] += 1

    if set(lots_per_store) != store_ids or any(
        count != scale["lots_per_store"] for count in lots_per_store.values()
    ):
        raise ValueError("inventory lot allocation per store does not match settings")
    expected_scenarios = allocate_counts(expected_lots, settings["expiry_distribution"])
    observed_scenarios = {key: scenario_counts[key] for key in expected_scenarios}
    if observed_scenarios != expected_scenarios:
        raise ValueError(f"expiry scenario counts {observed_scenarios} do not match {expected_scenarios}")
    expected_near = allocate_counts(expected_scenarios["near_expiry"], settings["near_expiry_days"])
    observed_near = {key: near_counts[key] for key in expected_near}
    if observed_near != expected_near:
        raise ValueError(f"near-expiry day counts {observed_near} do not match {expected_near}")

    for product in dataset.products:
        if product.data_origin != "SYNTHETIC":
            raise ValueError(f"product {product.product_id} must be SYNTHETIC")
        if product.unit_cost <= 0:
            raise ValueError(f"product {product.product_id} has non-positive unit cost")
        if product.selling_price <= product.unit_cost:
            raise ValueError(f"product {product.product_id} selling price must exceed unit cost")
    for store in dataset.stores:
        if store.data_origin != "SYNTHETIC":
            raise ValueError(f"store {store.store_id} must be SYNTHETIC")
