"""Build the demo base data: the three tables the app will load.

Inputs are the crawled snapshot (branches, products, which branch sells what at
what listed price) and a reviewed product details file (clean name, unit and a
typical shelf life, estimated per product). The details are estimates written
for the demo, not the shop's or the maker's own figures.

Lots carry quantity, expiry date and the branch's listed price. There is no new
price: staff enter it only when they create a post.

Output, in ``<data>/seed/``:
- ``stores.csv``   ma_cn, ten_cn, dia_chi
- ``products.csv`` ma_sp, ten, danh_muc, don_vi, thoi_han_sd, gia_niem_yet, anh
- ``lots.csv``     ma_lo, ma_sp, ma_cn, so_luong, han_dung, gia_goc
"""

from __future__ import annotations

import json
import random
from datetime import date, timedelta
from pathlib import Path

from .store import LOT_FIELDS, PRODUCT_FIELDS, STORE_FIELDS, Lot, read_csv, write_csv


def load_simulation_config(path: str | Path) -> dict:
    config = json.loads(Path(path).read_text(encoding="utf-8"))
    shares = config["shares"]
    if any(value < 0 for value in shares.values()) or sum(shares.values()) > 1:
        raise ValueError("lot shares must be non-negative and sum to at most 1")
    return config


def simulate_lots(
    offers: list[dict[str, str]],
    products: dict[str, dict[str, str]],
    config: dict,
    as_of: date,
) -> list[Lot]:
    """One or more lots for every product a branch sells.

    ``products`` must carry ``danh_muc`` and ``thoi_han_sd`` (days). A product
    whose whole shelf life fits in the near-expiry window is always near expiry.
    """
    rng = random.Random(config["seed"])
    low, high = config["lots_per_offer"]
    slots: list[tuple[str, str, int]] = []
    for offer in sorted(offers, key=lambda o: (o["ma_cn"], o["ma_sp"])):
        slot = (offer["ma_cn"], offer["ma_sp"], int(offer["gia_goc"]))
        slots.extend([slot] * rng.randint(low, high))

    # Decide each lot's expiry bucket by exact counts, then shuffle the buckets.
    total = len(slots)
    counts = {name: round(total * share) for name, share in config["shares"].items()}
    buckets = [name for name, count in counts.items() for _ in range(count)]
    buckets = (buckets + ["safe"] * total)[:total]
    rng.shuffle(buckets)

    near_days = int(config["near_expiry_days"])
    lots: list[Lot] = []
    for index, ((store, product_id, price), bucket) in enumerate(zip(slots, buckets), 1):
        product = products[product_id]
        shelf = max(1, int(product["thoi_han_sd"]))
        quantity = rng.randint(*config["quantity"][product["danh_muc"]])
        if bucket == "expired":
            days = -rng.randint(1, 2)
        elif bucket == "expires_today":
            days = 0
        elif bucket == "near_expiry" or shelf <= near_days:
            days = rng.randint(1 if bucket == "near_expiry" else 0, min(near_days, shelf))
        else:
            days = rng.randint(near_days + 1, shelf)
        lots.append(Lot(f"L{index:04d}", product_id, store, quantity, as_of + timedelta(days=days), price))
    return lots


def build_products(
    crawled: list[dict[str, str]], details: dict[str, dict[str, str]], offers: list[dict[str, str]]
) -> list[dict[str, str]]:
    first_price: dict[str, str] = {}
    for offer in sorted(offers, key=lambda o: (o["ma_cn"], o["ma_sp"])):
        first_price.setdefault(offer["ma_sp"], offer["gia_goc"])
    missing = sorted(p["ma_sp"] for p in crawled if p["ma_sp"] not in details)
    if missing:
        raise ValueError(f"product details missing for: {', '.join(missing)}")
    rows = []
    for product in crawled:
        detail = details[product["ma_sp"]]
        rows.append({
            "ma_sp": product["ma_sp"],
            "ten": detail["ten"] or product["ten"],
            "danh_muc": product["danh_muc"],
            "don_vi": detail["don_vi"],
            "thoi_han_sd": detail["thoi_han_sd"],
            "gia_niem_yet": first_price.get(product["ma_sp"], product["gia_goc"]),
            "anh": product["anh"],
        })
    return rows


def run(
    data_dir: str | Path, config_path: str | Path, details_path: str | Path, as_of: date
) -> list[Lot]:
    data_dir = Path(data_dir)
    config = load_simulation_config(config_path)
    details = {row["ma_sp"]: row for row in read_csv(Path(details_path))}
    offers = read_csv(data_dir / "offers.csv")
    products = build_products(read_csv(data_dir / "products.csv"), details, offers)
    missing = sorted({p["danh_muc"] for p in products} - config["quantity"].keys())
    if missing:
        raise ValueError(f"lot simulation config has no quantity range for: {', '.join(missing)}")
    lots = simulate_lots(offers, {p["ma_sp"]: p for p in products}, config, as_of)

    seed = data_dir / "seed"
    seed.mkdir(exist_ok=True)
    stores = read_csv(data_dir / "stores.csv")
    write_csv(seed / "stores.csv", STORE_FIELDS, [[s[f] for f in STORE_FIELDS] for s in stores])
    write_csv(seed / "products.csv", PRODUCT_FIELDS, [[p[f] for f in PRODUCT_FIELDS] for p in products])
    write_csv(seed / "lots.csv", LOT_FIELDS, [lot.row() for lot in lots])
    posts = seed / "posts.json"  # posts point at lots that no longer exist
    if posts.exists():
        posts.unlink()
    stale = data_dir / "lots.csv"  # from the earlier layout, which also held a new price
    if stale.exists():
        stale.unlink()
    return lots


__all__ = ["Lot", "build_products", "load_simulation_config", "run", "simulate_lots"]
