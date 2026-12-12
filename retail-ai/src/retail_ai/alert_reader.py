"""Read-only adapter for generated retail CSV files."""

from __future__ import annotations

import csv
import hashlib
import json
from datetime import date
from pathlib import Path

from .alert_models import AlertSourceDataset, SourceLot, SourceProduct


PRODUCT_COLUMNS = {
    "product_id", "brand", "name", "package_size", "category", "unit_cost",
    "selling_price", "data_origin"
}
LOT_COLUMNS = {
    "lot_id", "store_id", "product_id", "quantity_on_hand", "received_at",
    "expiry_date", "shelf_location", "status", "data_origin",
}
LOT_STATUSES = {"ACTIVE", "DEPLETED"}
SOURCE_FILES = ("products.csv", "inventory_lots.csv", "manifest.json")


def _sha256(path: Path) -> str:
    return hashlib.sha256(path.read_bytes()).hexdigest()


def _read_csv(path: Path, required: set[str]) -> list[dict[str, str]]:
    try:
        with path.open(encoding="utf-8", newline="") as stream:
            reader = csv.DictReader(stream)
            columns = set(reader.fieldnames or [])
            missing = required - columns
            if missing:
                raise ValueError(f"{path.name} missing columns: {sorted(missing)}")
            return list(reader)
    except FileNotFoundError as exc:
        raise ValueError(f"missing source file: {path}") from exc


def _iso_date(value: str, field: str, *, allow_blank: bool = False) -> str | None:
    if allow_blank and value == "":
        return None
    try:
        date.fromisoformat(value)
    except (TypeError, ValueError) as exc:
        raise ValueError(f"invalid {field}: {value!r}") from exc
    return value


def _load_as_of(path: Path) -> str:
    try:
        payload = json.loads(path.read_text(encoding="utf-8"))
        as_of = payload["as_of"]
    except (FileNotFoundError, json.JSONDecodeError, KeyError, TypeError) as exc:
        raise ValueError(f"invalid source manifest: {path}") from exc
    parsed = _iso_date(as_of, "manifest as_of")
    assert parsed is not None
    return parsed


def read_alert_source(input_dir: str | Path) -> AlertSourceDataset:
    source = Path(input_dir)
    product_rows = _read_csv(source / "products.csv", PRODUCT_COLUMNS)
    lot_rows = _read_csv(source / "inventory_lots.csv", LOT_COLUMNS)
    as_of = _load_as_of(source / "manifest.json")

    products: dict[str, SourceProduct] = {}
    for row in product_rows:
        product_id = row["product_id"]
        if not product_id:
            raise ValueError("product_id must not be blank")
        if product_id in products:
            raise ValueError(f"duplicate product_id: {product_id}")
        if row["data_origin"] != "SYNTHETIC":
            raise ValueError(f"product {product_id} data_origin must be SYNTHETIC")
        try:
            unit_cost = int(row["unit_cost"])
            selling_price = int(row["selling_price"])
        except (TypeError, ValueError) as exc:
            raise ValueError(f"product {product_id} has invalid economics") from exc
        if unit_cost <= 0 or selling_price <= unit_cost:
            raise ValueError(f"product {product_id} has invalid economics")
        products[product_id] = SourceProduct(
            product_id=product_id,
            brand=row["brand"],
            name=row["name"],
            package_size=row["package_size"],
            category=row["category"],
            unit_cost=unit_cost,
            selling_price=selling_price,
            data_origin=row["data_origin"],
        )

    lots: list[SourceLot] = []
    lot_ids: set[str] = set()
    for row in lot_rows:
        lot_id = row["lot_id"]
        if not lot_id:
            raise ValueError("lot_id must not be blank")
        if lot_id in lot_ids:
            raise ValueError(f"duplicate lot_id: {lot_id}")
        lot_ids.add(lot_id)
        product_id = row["product_id"]
        if product_id not in products:
            raise ValueError(f"lot {lot_id} references unknown product {product_id}")
        try:
            quantity = int(row["quantity_on_hand"])
        except (TypeError, ValueError) as exc:
            raise ValueError(f"lot {lot_id} has invalid quantity_on_hand") from exc
        if quantity < 0:
            raise ValueError(f"lot {lot_id} has invalid quantity_on_hand")
        status = row["status"]
        if status not in LOT_STATUSES:
            raise ValueError(f"lot {lot_id} has unsupported status {status!r}")
        if row["data_origin"] != "SYNTHETIC":
            raise ValueError(f"lot {lot_id} data_origin must be SYNTHETIC")
        received_at = _iso_date(row["received_at"], f"received_at for lot {lot_id}")
        expiry_date = _iso_date(
            row["expiry_date"], f"expiry_date for lot {lot_id}", allow_blank=True
        )
        assert received_at is not None
        lots.append(SourceLot(
            lot_id=lot_id,
            store_id=row["store_id"],
            product_id=product_id,
            quantity_on_hand=quantity,
            received_at=received_at,
            expiry_date=expiry_date,
            shelf_location=row["shelf_location"],
            status=status,
            data_origin=row["data_origin"],
        ))

    source_hashes = {filename: _sha256(source / filename) for filename in SOURCE_FILES}
    return AlertSourceDataset(
        products=products,
        lots=tuple(lots),
        as_of=as_of,
        source_hashes=source_hashes,
    )
