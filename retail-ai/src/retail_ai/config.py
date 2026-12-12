"""Load and validate versioned generator configuration."""

from __future__ import annotations

import json
from datetime import date
from pathlib import Path
from typing import Any

from .distributions import validate_weights
from .models import PriceBand


STORAGE_TYPES = {"AMBIENT", "CHILLED", "FROZEN"}
EXPIRY_SCENARIOS = {"missing_expiry", "expired", "expires_today", "near_expiry", "safe"}
PRODUCT_FIELDS = {
    "template_id",
    "brand",
    "name",
    "package_size",
    "category",
    "storage_type",
    "shelf_life_min_days",
    "shelf_life_max_days",
    "enabled",
}


def _read_json(path: str | Path) -> dict[str, Any]:
    resolved = Path(path)
    try:
        payload = json.loads(resolved.read_text(encoding="utf-8"))
    except FileNotFoundError as exc:
        raise ValueError(f"JSON file does not exist: {resolved}") from exc
    except json.JSONDecodeError as exc:
        raise ValueError(f"Invalid JSON in {resolved}: {exc}") from exc
    if not isinstance(payload, dict):
        raise ValueError(f"JSON root must be an object: {resolved}")
    return payload


def _positive_integer(value: object, name: str) -> int:
    if not isinstance(value, int) or isinstance(value, bool) or value <= 0:
        raise ValueError(f"{name} must be a positive integer")
    return value


def load_settings(path: str | Path) -> dict[str, Any]:
    settings = _read_json(path)
    if not isinstance(settings.get("seed"), int) or isinstance(settings.get("seed"), bool):
        raise ValueError("seed must be an integer")
    try:
        date.fromisoformat(settings["as_of"])
    except (KeyError, TypeError, ValueError) as exc:
        raise ValueError("as_of must be an ISO date") from exc

    scale = settings.get("scale")
    if not isinstance(scale, dict):
        raise ValueError("scale must be an object")
    for field in ("store_count", "staff_per_store", "product_count", "lots_per_store"):
        _positive_integer(scale.get(field), f"scale.{field}")

    expiry = settings.get("expiry_distribution")
    if not isinstance(expiry, dict) or set(expiry) != EXPIRY_SCENARIOS:
        raise ValueError(f"expiry_distribution must contain exactly {sorted(EXPIRY_SCENARIOS)}")
    validate_weights(expiry, name="expiry_distribution")

    near_days = settings.get("near_expiry_days")
    if not isinstance(near_days, dict) or not near_days:
        raise ValueError("near_expiry_days must be a non-empty object")
    if any(not str(key).isdigit() or int(key) <= 0 for key in near_days):
        raise ValueError("near_expiry_days keys must be positive integer days")
    validate_weights(near_days, name="near_expiry_days")

    quantity = settings.get("quantity")
    if not isinstance(quantity, dict):
        raise ValueError("quantity must be an object")
    minimum = _positive_integer(quantity.get("minimum"), "quantity.minimum")
    maximum = _positive_integer(quantity.get("maximum"), "quantity.maximum")
    if minimum > maximum:
        raise ValueError("quantity.minimum cannot exceed quantity.maximum")
    zero_rate = quantity.get("zero_quantity_rate")
    if not isinstance(zero_rate, (int, float)) or isinstance(zero_rate, bool) or not 0 <= zero_rate <= 1:
        raise ValueError("quantity.zero_quantity_rate must be between 0 and 1")

    expired_range = settings.get("expired_days_ago", {"minimum": 1, "maximum": 30})
    if not isinstance(expired_range, dict):
        raise ValueError("expired_days_ago must be an object")
    expired_min = _positive_integer(expired_range.get("minimum"), "expired_days_ago.minimum")
    expired_max = _positive_integer(expired_range.get("maximum"), "expired_days_ago.maximum")
    if expired_min > expired_max:
        raise ValueError("expired_days_ago.minimum cannot exceed maximum")
    settings["expired_days_ago"] = expired_range
    return settings


def load_product_pool(path: str | Path) -> list[dict[str, Any]]:
    payload = _read_json(path)
    products = payload.get("products")
    if not isinstance(products, list) or not products:
        raise ValueError("product pool must contain a non-empty products array")

    ids: set[str] = set()
    identities: set[tuple[str, str, str]] = set()
    enabled_products: list[dict[str, Any]] = []
    for index, product in enumerate(products):
        if not isinstance(product, dict) or set(product) != PRODUCT_FIELDS:
            raise ValueError(f"product[{index}] has an invalid schema")
        if any(not isinstance(product[field], str) or not product[field].strip() for field in
               ("template_id", "brand", "name", "package_size", "category", "storage_type")):
            raise ValueError(f"product[{index}] contains blank text fields")
        if product["storage_type"] not in STORAGE_TYPES:
            raise ValueError(f"product[{index}] has invalid storage_type")
        minimum = product["shelf_life_min_days"]
        maximum = product["shelf_life_max_days"]
        if (not isinstance(minimum, int) or isinstance(minimum, bool)
                or not isinstance(maximum, int) or isinstance(maximum, bool)
                or minimum <= 0 or minimum > maximum):
            raise ValueError(f"product[{index}] has invalid shelf-life range")
        if not isinstance(product["enabled"], bool):
            raise ValueError(f"product[{index}].enabled must be boolean")
        template_id = product["template_id"]
        identity = (product["brand"].casefold(), product["name"].casefold(), product["package_size"].casefold())
        if template_id in ids or identity in identities:
            raise ValueError(f"product[{index}] duplicates an existing product")
        ids.add(template_id)
        identities.add(identity)
        if product["enabled"]:
            enabled_products.append(dict(product))
    if not enabled_products:
        raise ValueError("product pool has no enabled products")
    return enabled_products


def load_category_economics(path: str | Path) -> dict[str, PriceBand]:
    payload = _read_json(path)
    if payload.get("schema_version") != 1:
        raise ValueError("category economics schema_version must be 1")
    if payload.get("currency") != "VND":
        raise ValueError("category economics currency must be VND")
    step = _positive_integer(payload.get("price_step_vnd"), "price_step_vnd")
    raw_bands = payload.get("bands")
    if not isinstance(raw_bands, list) or not raw_bands:
        raise ValueError("category economics bands must be a non-empty array")

    expected_fields = {
        "band_id", "categories", "unit_cost_min_vnd", "unit_cost_max_vnd",
        "selling_price_min_vnd", "selling_price_max_vnd",
    }
    economics: dict[str, PriceBand] = {}
    band_ids: set[str] = set()
    for index, raw_band in enumerate(raw_bands):
        if not isinstance(raw_band, dict) or set(raw_band) != expected_fields:
            raise ValueError(f"category economics band[{index}] has an invalid schema")
        band_id = _non_blank_text(raw_band["band_id"], f"bands[{index}].band_id")
        if band_id in band_ids:
            raise ValueError(f"duplicate price band: {band_id}")
        band_ids.add(band_id)
        categories = raw_band["categories"]
        if not isinstance(categories, list) or not categories:
            raise ValueError(f"bands[{index}].categories must be a non-empty array")
        if any(not isinstance(category, str) or not category.strip() for category in categories):
            raise ValueError(f"bands[{index}].categories contains a blank category")
        values = {
            field: _positive_integer(raw_band[field], f"bands[{index}].{field}")
            for field in (
                "unit_cost_min_vnd", "unit_cost_max_vnd",
                "selling_price_min_vnd", "selling_price_max_vnd",
            )
        }
        if values["unit_cost_min_vnd"] > values["unit_cost_max_vnd"]:
            raise ValueError(f"bands[{index}] unit cost minimum exceeds maximum")
        if values["selling_price_min_vnd"] > values["selling_price_max_vnd"]:
            raise ValueError(f"bands[{index}] selling price minimum exceeds maximum")
        if values["selling_price_min_vnd"] <= values["unit_cost_max_vnd"]:
            raise ValueError(f"bands[{index}] selling price must exceed unit cost")
        if any(value % step for value in values.values()):
            raise ValueError(f"bands[{index}] price values must align to price_step_vnd")
        band = PriceBand(
            band_id=band_id,
            currency="VND",
            price_step_vnd=step,
            **values,
        )
        for category in categories:
            if category in economics:
                raise ValueError(f"duplicate category in economics: {category}")
            economics[category] = band
    return economics


def _non_blank_text(value: object, field: str) -> str:
    if not isinstance(value, str) or not value.strip():
        raise ValueError(f"{field} must be a non-blank string")
    return value
