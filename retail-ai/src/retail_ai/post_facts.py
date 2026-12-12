"""Scan the stock for near-expiry lots and gather the facts a post needs.

Every number in a post comes from here: the lot data, plus the new price that
staff type when they create the post. The language model never supplies one.
"""

from __future__ import annotations

from dataclasses import dataclass
from datetime import date

from .store import Lot, Product, SeedStore, Store

EXPIRED = "EXPIRED"
EXPIRES_TODAY = "EXPIRES_TODAY"
NEAR_EXPIRY = "NEAR_EXPIRY"
OK = "OK"


def expiry_status(han_dung: date, today: date, near_days: int) -> str:
    days = (han_dung - today).days
    if days < 0:
        return EXPIRED
    if days == 0:
        return EXPIRES_TODAY
    return NEAR_EXPIRY if days <= near_days else OK


@dataclass(frozen=True)
class LotView:
    lot: Lot
    product: Product
    store: Store
    days_left: int
    status: str

    @property
    def postable(self) -> bool:
        """Still sellable and close enough to expiry to advertise."""
        return self.status in (EXPIRES_TODAY, NEAR_EXPIRY) and self.lot.so_luong > 0


def scan(
    store: SeedStore, today: date, near_days: int, ma_cn: str | None = None
) -> list[LotView]:
    """Every lot with its status, most urgent first, then most stock value."""
    products, stores = store.products(), store.stores()
    views = [
        LotView(lot, products[lot.ma_sp], stores[lot.ma_cn], (lot.han_dung - today).days,
                expiry_status(lot.han_dung, today, near_days))
        for lot in store.lots()
        if ma_cn is None or lot.ma_cn == ma_cn
    ]
    views.sort(key=lambda v: (v.days_left, -v.lot.so_luong * v.lot.gia_goc, v.lot.ma_lo))
    return views


@dataclass(frozen=True)
class PostFacts:
    ma_lo: str
    ma_cn: str
    ma_sp: str
    ten: str
    danh_muc: str
    don_vi: str
    so_luong: int
    han_dung: str
    gia_goc: int
    gia_moi: int
    ten_cn: str
    dia_chi: str

    @property
    def giam(self) -> int:
        return round(100 - self.gia_moi * 100 / self.gia_goc)

    def placeholders(self) -> dict[str, str]:
        """The 8 values the system substitutes into a post template."""
        return {
            "ten": self.ten,
            "gia_goc": format_vnd(self.gia_goc),
            "gia_moi": format_vnd(self.gia_moi),
            "giam": f"{self.giam}%",
            "hsd": date.fromisoformat(self.han_dung).strftime("%d/%m/%Y"),
            "so_luong": f"{self.so_luong} {self.don_vi}",
            "cua_hang": self.ten_cn,
            "dia_chi": self.dia_chi,
        }


def format_vnd(amount: int) -> str:
    return f"{amount:,}".replace(",", ".") + "đ"


def build_facts(view: LotView, gia_moi: int) -> PostFacts:
    if not view.postable:
        raise ValueError("Lô này không còn đủ điều kiện đăng bài (hết hạn, hết hàng hoặc còn xa hạn)")
    if not 0 < gia_moi < view.lot.gia_goc:
        raise ValueError(f"Giá mới phải lớn hơn 0 và thấp hơn giá gốc {format_vnd(view.lot.gia_goc)}")
    return PostFacts(
        ma_lo=view.lot.ma_lo,
        ma_cn=view.lot.ma_cn,
        ma_sp=view.lot.ma_sp,
        ten=view.product.ten,
        danh_muc=view.product.danh_muc,
        don_vi=view.product.don_vi,
        so_luong=view.lot.so_luong,
        han_dung=view.lot.han_dung.isoformat(),
        gia_goc=view.lot.gia_goc,
        gia_moi=gia_moi,
        ten_cn=view.store.ten_cn,
        dia_chi=view.store.dia_chi,
    )


__all__ = [
    "EXPIRED", "EXPIRES_TODAY", "LotView", "NEAR_EXPIRY", "OK", "PostFacts",
    "build_facts", "expiry_status", "format_vnd", "scan",
]
