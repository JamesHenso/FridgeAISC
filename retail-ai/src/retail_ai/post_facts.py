"""Steps 1-3 of the post workflow: pick near-expiry lots and gather their facts.

Everything numeric in a post comes from here, never from the language model.
"""

from __future__ import annotations

import csv
import json
from dataclasses import dataclass
from datetime import date
from pathlib import Path
from typing import Any

from .alert_policy import load_expiry_policy
from .alert_reader import read_alert_source
from .alert_tools import RuleBasedExpiryDetectionTool
from .marketing_policy import load_marketing_policy
from .marketing_tools import DiscountSimulationTool


STORAGE_NOTES = {
    "AMBIENT": "Bảo quản ở nhiệt độ thường",
    "CHILLED": "Bảo quản lạnh",
    "FROZEN": "Bảo quản đông lạnh",
}


@dataclass(frozen=True)
class PostFacts:
    lot_id: str
    store_id: str
    product_id: str
    product_name: str
    brand: str
    package_size: str
    category: str
    quantity: int
    expiry_date: str
    days_left: int
    original_price: int
    sale_price: int
    discount_percent: int
    store_name: str
    store_address: str
    store_hours: str
    audience: str
    product_notes: tuple[str, ...]

    def placeholders(self) -> dict[str, str]:
        """Values the system substitutes into the text the writer produces."""
        full_name = self.product_name
        if self.brand.lower() not in full_name.lower():
            full_name = f"{full_name} {self.brand}"
        full_name = f"{full_name} {self.package_size}"
        return {
            "ten": full_name,
            "ten_in_hoa": full_name.upper(),
            "tiet_kiem": format_vnd(self.original_price - self.sale_price),
            "gia_goc": format_vnd(self.original_price),
            "gia_giam": format_vnd(self.sale_price),
            "giam": f"{self.discount_percent}%",
            "hsd": date.fromisoformat(self.expiry_date).strftime("%d/%m/%Y"),
            "so_luong": str(self.quantity),
            "cua_hang": self.store_name,
            "dia_chi": self.store_address,
            "gio_mo_cua": self.store_hours,
        }


def format_vnd(amount: int) -> str:
    return f"{amount:,}".replace(",", ".") + "đ"


def load_post_config(path: str | Path) -> dict[str, Any]:
    try:
        config = json.loads(Path(path).read_text(encoding="utf-8"))
    except (OSError, json.JSONDecodeError) as exc:
        raise ValueError(f"cannot load post writer config {path}: {exc}") from exc
    required = {
        "min_days_left", "max_discount_by_days", "max_rewrites", "stores",
        "default_audience", "audiences", "product_notes", "banned_phrases",
        "style_presets",
    }
    missing = required - config.keys()
    if missing:
        raise ValueError(f"post writer config missing fields: {sorted(missing)}")
    return config


class LotCatalog:
    """Read the inventory fresh on every call so approval sees current stock."""

    def __init__(self, data_dir: str | Path, config_dir: str | Path) -> None:
        self.data_dir = Path(data_dir)
        self.config_dir = Path(config_dir)
        self.config = load_post_config(self.config_dir / "post_writer.json")

    def as_of(self) -> str:
        """The date the inventory's days-left are counted from."""
        manifest = json.loads((self.data_dir / "manifest.json").read_text(encoding="utf-8"))
        return str(manifest["as_of"])

    def eligible_lots(self) -> list[PostFacts]:
        """Lots still in stock and near expiry, most urgent and largest first."""
        source = read_alert_source(self.data_dir)
        expiry_policy = load_expiry_policy(self.config_dir / "expiry_policy.json")
        marketing_policy = load_marketing_policy(self.config_dir / "marketing_policy.json")
        storage = self._storage_types()
        simulator = DiscountSimulationTool()
        found: list[PostFacts] = []
        for alert in RuleBasedExpiryDetectionTool().detect(source, expiry_policy):
            if alert.alert_type != "NEAR_EXPIRY":
                continue
            days = alert.days_to_expiry
            if days is None or days < self.config["min_days_left"]:
                continue
            product = source.products[alert.product_id]
            cap = self.config["max_discount_by_days"].get(str(days))
            if cap is None:
                continue
            simulation = simulator.simulate(alert, product, marketing_policy)
            allowed = [c for c in simulation.candidates if c.discount_percent <= cap]
            if not allowed:
                continue
            discount = max(allowed, key=lambda c: c.discount_percent)
            store = self.config["stores"].get(alert.store_id)
            if store is None:
                continue
            notes = []
            storage_note = STORAGE_NOTES.get(storage.get(product.product_id, ""))
            if storage_note:
                notes.append(storage_note)
            notes.extend(self.config["product_notes"].get(product.product_id, []))
            found.append(PostFacts(
                lot_id=alert.lot_id,
                store_id=alert.store_id,
                product_id=product.product_id,
                product_name=product.name,
                brand=product.brand,
                package_size=product.package_size,
                category=product.category,
                quantity=alert.quantity_on_hand,
                expiry_date=str(alert.expiry_date),
                days_left=days,
                original_price=discount.original_unit_price,
                sale_price=discount.discounted_unit_price,
                discount_percent=discount.discount_percent,
                store_name=store["name"],
                store_address=store["address"],
                store_hours=store["hours"],
                audience=self.config["audiences"].get(
                    product.category, self.config["default_audience"]
                ),
                product_notes=tuple(notes),
            ))
        found.sort(key=lambda f: (f.days_left, -f.quantity, f.lot_id))
        return found

    def find(self, lot_id: str) -> PostFacts | None:
        return next((f for f in self.eligible_lots() if f.lot_id == lot_id), None)

    def _storage_types(self) -> dict[str, str]:
        with (self.data_dir / "products.csv").open(encoding="utf-8", newline="") as stream:
            return {
                row["product_id"]: row.get("storage_type", "")
                for row in csv.DictReader(stream)
            }
