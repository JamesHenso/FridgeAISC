"""Data layer: the three base tables plus saved posts.

The tables match the planned Supabase schema (retail_stores, retail_products,
retail_lots, retail_posts). For now they are files in ``<data>/seed/``; only
this module knows that, so moving to Supabase means replacing this module.
"""

from __future__ import annotations

import csv
import json
import os
from dataclasses import dataclass
from datetime import date
from pathlib import Path

STORE_FIELDS = ("ma_cn", "ten_cn", "dia_chi")
PRODUCT_FIELDS = ("ma_sp", "ten", "danh_muc", "don_vi", "thoi_han_sd", "gia_niem_yet", "anh")
LOT_FIELDS = ("ma_lo", "ma_sp", "ma_cn", "so_luong", "han_dung", "gia_goc")


@dataclass(frozen=True)
class Store:
    ma_cn: str
    ten_cn: str
    dia_chi: str


@dataclass(frozen=True)
class Product:
    ma_sp: str
    ten: str
    danh_muc: str
    don_vi: str
    thoi_han_sd: int  # typical shelf life in days
    gia_niem_yet: int  # listed price, the default original price of a new lot
    anh: str


@dataclass(frozen=True)
class Lot:
    ma_lo: str
    ma_sp: str
    ma_cn: str
    so_luong: int
    han_dung: date
    gia_goc: int  # the branch's original price for this lot

    def row(self) -> list:
        return [self.ma_lo, self.ma_sp, self.ma_cn, self.so_luong, self.han_dung.isoformat(), self.gia_goc]


def read_csv(path: Path) -> list[dict[str, str]]:
    with path.open(encoding="utf-8", newline="") as stream:
        return list(csv.DictReader(stream))


def write_csv(path: Path, header: tuple[str, ...], rows) -> None:
    """Write next to the target first so a crash never leaves half a table."""
    partial = path.with_suffix(path.suffix + ".part")
    with partial.open("w", encoding="utf-8", newline="") as stream:
        writer = csv.writer(stream, lineterminator="\n")
        writer.writerow(header)
        writer.writerows(rows)
    os.replace(partial, path)


class SeedStore:
    def __init__(self, data_dir: str | Path) -> None:
        self.seed = Path(data_dir) / "seed"
        self.posts_path = self.seed / "posts.json"

    def stores(self) -> dict[str, Store]:
        return {
            row["ma_cn"]: Store(row["ma_cn"], row["ten_cn"], row["dia_chi"])
            for row in read_csv(self.seed / "stores.csv")
        }

    def products(self) -> dict[str, Product]:
        return {
            row["ma_sp"]: Product(
                row["ma_sp"], row["ten"], row["danh_muc"], row["don_vi"],
                int(row["thoi_han_sd"]), int(row["gia_niem_yet"]), row["anh"],
            )
            for row in read_csv(self.seed / "products.csv")
        }

    def lots(self) -> list[Lot]:
        return [
            Lot(row["ma_lo"], row["ma_sp"], row["ma_cn"], int(row["so_luong"]),
                date.fromisoformat(row["han_dung"]), int(row["gia_goc"]))
            for row in read_csv(self.seed / "lots.csv")
        ]

    def lot(self, ma_lo: str) -> Lot | None:
        return next((lot for lot in self.lots() if lot.ma_lo == ma_lo), None)

    def add_lot(
        self, ma_sp: str, ma_cn: str, so_luong: int, han_dung: date, gia_goc: int | None = None
    ) -> Lot:
        """Staff enter a lot: product, branch, quantity, expiry; price defaults to the listed one."""
        products, stores = self.products(), self.stores()
        if ma_sp not in products:
            raise ValueError(f"Không có sản phẩm {ma_sp}")
        if ma_cn not in stores:
            raise ValueError(f"Không có chi nhánh {ma_cn}")
        if so_luong <= 0:
            raise ValueError("Số lượng phải lớn hơn 0")
        price = products[ma_sp].gia_niem_yet if gia_goc is None else gia_goc
        if price <= 0:
            raise ValueError("Giá gốc phải lớn hơn 0")
        lots = self.lots()
        numbers = [int(lot.ma_lo[1:]) for lot in lots if lot.ma_lo[1:].isdigit()]
        lot = Lot(f"L{max(numbers, default=0) + 1:04d}", ma_sp, ma_cn, so_luong, han_dung, price)
        write_csv(self.seed / "lots.csv", LOT_FIELDS, [item.row() for item in [*lots, lot]])
        return lot

    def load_posts(self) -> list[dict]:
        if not self.posts_path.exists():
            return []
        return json.loads(self.posts_path.read_text(encoding="utf-8"))

    def save_posts(self, posts: list[dict]) -> None:
        partial = self.posts_path.with_suffix(".json.part")
        partial.write_text(json.dumps(posts, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
        os.replace(partial, self.posts_path)


__all__ = [
    "LOT_FIELDS", "Lot", "PRODUCT_FIELDS", "Product", "STORE_FIELDS", "SeedStore", "Store",
    "read_csv", "write_csv",
]
