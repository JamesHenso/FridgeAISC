"""Seeded generation of synthetic retail expiry records."""

from __future__ import annotations

import random
import hashlib
from datetime import date, timedelta
from typing import Any

from .distributions import allocate_counts
from .models import InventoryLot, PriceBand, Product, RetailDataset, Store, StoreStaff


DATA_ORIGIN = "SYNTHETIC"
STAFF_ROLES = ("STORE_MANAGER", "INVENTORY_STAFF", "SALES_STAFF")
LOCATION_PREFIXES = {
    "AMBIENT": "AISLE",
    "CHILLED": "CHILLER",
    "FROZEN": "FREEZER",
}


def _price_in_band(rng: random.Random, minimum: int, maximum: int, step: int) -> int:
    return rng.randrange(minimum, maximum + step, step)


def _make_products(
    product_pool: list[dict[str, Any]],
    count: int,
    rng: random.Random,
    economics_rng: random.Random,
    category_economics: dict[str, PriceBand],
) -> list[Product]:
    if count > len(product_pool):
        raise ValueError(f"product_count {count} exceeds enabled product pool size {len(product_pool)}")
    selected = rng.sample(product_pool, count)
    selected.sort(key=lambda item: item["template_id"])
    missing = sorted({item["category"] for item in selected} - set(category_economics))
    if missing:
        raise ValueError(f"missing category economics for: {', '.join(missing)}")
    products: list[Product] = []
    for index, template in enumerate(selected, start=1):
        band = category_economics[template["category"]]
        products.append(Product(
            product_id=f"PROD_{index:04d}",
            template_id=template["template_id"],
            sku=f"SKU_{index:04d}",
            brand=template["brand"],
            name=template["name"],
            package_size=template["package_size"],
            category=template["category"],
            storage_type=template["storage_type"],
            shelf_life_min_days=template["shelf_life_min_days"],
            shelf_life_max_days=template["shelf_life_max_days"],
            unit_cost=_price_in_band(
                economics_rng,
                band.unit_cost_min_vnd,
                band.unit_cost_max_vnd,
                band.price_step_vnd,
            ),
            selling_price=_price_in_band(
                economics_rng,
                band.selling_price_min_vnd,
                band.selling_price_max_vnd,
                band.price_step_vnd,
            ),
        ))
    return products


def _make_stores(count: int) -> list[Store]:
    return [
        Store(
            store_id=f"STORE_{index:04d}",
            name=f"Synthetic Store {index:04d}",
            timezone="Asia/Ho_Chi_Minh",
        )
        for index in range(1, count + 1)
    ]


def _make_staff(stores: list[Store], staff_per_store: int) -> list[StoreStaff]:
    staff: list[StoreStaff] = []
    sequence = 1
    for store in stores:
        for store_index in range(staff_per_store):
            staff.append(StoreStaff(
                staff_id=f"STAFF_{sequence:05d}",
                store_id=store.store_id,
                display_name=f"Synthetic Staff {sequence:05d}",
                role=STAFF_ROLES[store_index % len(STAFF_ROLES)],
                active=True,
            ))
            sequence += 1
    return staff


def _expanded_slots(total: int, weights: dict[str, float], rng: random.Random) -> list[str]:
    counts = allocate_counts(total, weights)
    slots = [key for key, count in counts.items() for _ in range(count)]
    rng.shuffle(slots)
    return slots


def _eligible_products(products: list[Product], minimum_shelf_life: int) -> list[Product]:
    return [product for product in products if product.shelf_life_max_days >= minimum_shelf_life]


def _choose_product(
    products: list[Product],
    *,
    minimum_shelf_life: int,
    scenario: str,
    rng: random.Random,
) -> Product:
    eligible = _eligible_products(products, minimum_shelf_life)
    if not eligible:
        raise ValueError(
            f"no selected product can represent {scenario!r} with minimum shelf life "
            f"{minimum_shelf_life} days"
        )
    return rng.choice(eligible)


def _lot_dates(
    scenario: str,
    product: Product,
    as_of: date,
    near_day: int | None,
    near_threshold: int,
    expired_range: dict[str, int],
    rng: random.Random,
) -> tuple[str, str | None]:
    if scenario == "missing_expiry":
        age = rng.randint(0, product.shelf_life_max_days)
        return (as_of - timedelta(days=age)).isoformat(), None

    required_shelf_life = 1
    if scenario == "near_expiry":
        required_shelf_life = int(near_day or 1)
    elif scenario == "safe":
        required_shelf_life = near_threshold + 1
    shelf_life = rng.randint(
        max(product.shelf_life_min_days, required_shelf_life),
        product.shelf_life_max_days,
    )

    if scenario == "expired":
        offset = -rng.randint(expired_range["minimum"], expired_range["maximum"])
    elif scenario == "expires_today":
        offset = 0
    elif scenario == "near_expiry":
        offset = int(near_day or 1)
    elif scenario == "safe":
        offset = rng.randint(near_threshold + 1, shelf_life)
    else:
        raise ValueError(f"unsupported expiry scenario: {scenario}")

    expiry = as_of + timedelta(days=offset)
    received = expiry - timedelta(days=shelf_life)
    return received.isoformat(), expiry.isoformat()


def generate_dataset(
    settings: dict[str, Any],
    product_pool: list[dict[str, Any]],
    category_economics: dict[str, PriceBand],
) -> RetailDataset:
    """Generate a complete in-memory dataset from already validated inputs."""
    rng = random.Random(settings["seed"])
    economics_seed = int.from_bytes(
        hashlib.sha256(f"{settings['seed']}:economics".encode("utf-8")).digest(),
        "big",
    )
    economics_rng = random.Random(economics_seed)
    scale = settings["scale"]
    products = _make_products(
        product_pool,
        scale["product_count"],
        rng,
        economics_rng,
        category_economics,
    )
    stores = _make_stores(scale["store_count"])
    staff = _make_staff(stores, scale["staff_per_store"])
    total_lots = scale["store_count"] * scale["lots_per_store"]
    scenario_slots = _expanded_slots(total_lots, settings["expiry_distribution"], rng)
    near_total = scenario_slots.count("near_expiry")
    near_slots = _expanded_slots(near_total, settings["near_expiry_days"], rng)
    near_iterator = iter(near_slots)

    zero_weights = {
        "depleted": float(settings["quantity"]["zero_quantity_rate"]),
        "active": 1.0 - float(settings["quantity"]["zero_quantity_rate"]),
    }
    quantity_slots = _expanded_slots(total_lots, zero_weights, rng)
    as_of = date.fromisoformat(settings["as_of"])
    near_threshold = max(int(day) for day in settings["near_expiry_days"])
    lots: list[InventoryLot] = []

    for index, scenario in enumerate(scenario_slots, start=1):
        store_index = (index - 1) // scale["lots_per_store"]
        store = stores[store_index]
        near_day = int(next(near_iterator)) if scenario == "near_expiry" else None
        minimum_shelf_life = (
            near_threshold + 1 if scenario == "safe"
            else near_day if scenario == "near_expiry" and near_day is not None
            else 1
        )
        product = _choose_product(
            products,
            minimum_shelf_life=minimum_shelf_life,
            scenario=scenario,
            rng=rng,
        )
        received_at, expiry_date = _lot_dates(
            scenario,
            product,
            as_of,
            near_day,
            near_threshold,
            settings["expired_days_ago"],
            rng,
        )
        is_depleted = quantity_slots[index - 1] == "depleted"
        quantity = 0 if is_depleted else rng.randint(
            settings["quantity"]["minimum"], settings["quantity"]["maximum"]
        )
        prefix = LOCATION_PREFIXES[product.storage_type]
        location_number = rng.randint(1, 12)
        lots.append(InventoryLot(
            lot_id=f"LOT_{index:06d}",
            store_id=store.store_id,
            product_id=product.product_id,
            quantity_on_hand=quantity,
            received_at=received_at,
            expiry_date=expiry_date,
            shelf_location=f"{prefix}_{location_number:02d}",
            status="DEPLETED" if is_depleted else "ACTIVE",
        ))

    dataset = RetailDataset(
        products=products,
        stores=stores,
        store_staff=staff,
        inventory_lots=lots,
    )
    from .validation import validate_dataset

    validate_dataset(dataset, settings)
    return dataset
