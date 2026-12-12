"""Crawl a small, real product snapshot from WinMart's public web API.

Only what the shop shows publicly is taken: branch name and address, product
name, category, listed price and one image. Expiry dates, stock and near-expiry
prices are not public; ``lot_simulator`` makes up lots (no new price).

The crawl is deliberately small (a few branches, a few fresh-food categories,
about ten products each) and slow (a pause between requests). Its output is
third-party content: keep it out of git and share it privately.
"""

from __future__ import annotations

import csv
import json
import re
import shutil
import time
from dataclasses import dataclass
from datetime import date
from pathlib import Path, PurePosixPath
from typing import Callable
from urllib.parse import quote, urlencode, urlsplit, urlunsplit
from urllib.request import Request, urlopen

PRODUCT_FIELDS = ("ma_sp", "ten", "danh_muc", "gia_goc", "anh")
STORE_FIELDS = ("ma_cn", "ten_cn", "dia_chi")
# Which branch sells which product, at what listed price.
OFFER_FIELDS = ("ma_cn", "ma_sp", "gia_goc")
IMAGE_HOSTS = {"s3-hcmc02.higiocloud.vn", "cdn-crownx.winmart.vn"}
MAX_RESPONSE = 5 * 1024 * 1024

FetchJson = Callable[[str], dict]
FetchBytes = Callable[[str], bytes]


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
    gia_goc: int
    image_url: str
    uom: str = ""  # unit the price is for (Khay, Hộp, Thùng...)


def load_crawl_config(path: str | Path) -> dict:
    config = json.loads(Path(path).read_text(encoding="utf-8"))
    for key in ("api_base", "user_agent", "stores", "categories", "products_per_category"):
        if key not in config:
            raise ValueError(f"winmart config missing {key}")
    return config


def http_client(user_agent: str) -> tuple[FetchJson, FetchBytes]:
    def get(url: str) -> bytes:
        request = Request(url, headers={"User-Agent": user_agent, "Origin": "https://winmart.vn"})
        with urlopen(request, timeout=30) as response:
            data = response.read(MAX_RESPONSE + 1)
        if len(data) > MAX_RESPONSE:
            raise ValueError(f"response too large: {url}")
        return data

    return (lambda url: json.loads(get(url))), get


def safe_url(url: str) -> str:
    """Percent-encode a path that contains Vietnamese letters or spaces."""
    parts = urlsplit(url)
    return urlunsplit(parts._replace(path=quote(parts.path, safe="/%")))


def thumbnail_url(url: str) -> str:
    """The small picture the shop's own pages load: name-thumb-1.ext."""
    parts = urlsplit(url)
    path = PurePosixPath(parts.path)
    if not path.suffix or path.stem.endswith("-thumb-1"):
        return url
    return urlunsplit(parts._replace(path=str(path.with_name(f"{path.stem}-thumb-1{path.suffix}"))))


def clean_name(text: str) -> str:
    return re.sub(r"\s+", " ", text).strip()


def parse_store(payload: dict, store_code: str) -> Store:
    stores = (payload.get("data") or {}).get("winMartStores") or []
    for item in stores:
        if item.get("storeCode") == store_code:
            address = clean_name(str(item.get("officeAddress", "")))
            address = re.sub(r"\s*Việt Nam$", "", address)
            return Store(store_code, clean_name(str(item["storeName"])), address)
    raise ValueError(f"store {store_code} not found near the configured lookup ward")


def parse_products(payload: dict, category: str, limit: int) -> list[Product]:
    items = (payload.get("data") or {}).get("items") or []
    found: list[Product] = []
    for item in items:
        price = item.get("price")
        url = str(item.get("mediaUrl") or "")
        if not item.get("itemNo") or not item.get("name") or not price or not url:
            continue
        if urlsplit(url).hostname not in IMAGE_HOSTS:
            continue
        found.append(Product(
            ma_sp=str(item["itemNo"]),
            ten=clean_name(str(item["name"])),
            danh_muc=category,
            gia_goc=int(round(float(price))),
            image_url=url,
            uom=str(item.get("uomName") or item.get("uom") or ""),
        ))
        if len(found) == limit:
            break
    return found


def crawl(
    config: dict,
    output: str | Path,
    fetch_json: FetchJson,
    fetch_bytes: FetchBytes,
    sleep: Callable[[float], None] = time.sleep,
    log: Callable[[str], None] = print,
) -> dict:
    """Crawl into a staging folder, then replace ``output`` in one step."""
    output = Path(output)
    stage = output.with_name(output.name + ".stage")
    if stage.exists():
        shutil.rmtree(stage)
    (stage / "images").mkdir(parents=True)
    base = config["api_base"].rstrip("/")
    delay = float(config.get("request_delay_seconds", 2.0))
    image_delay = float(config.get("image_delay_seconds", 0.5))
    limit = int(config["products_per_category"])
    # Products left out on purpose, e.g. all-white packaging whose picture cannot be cut out.
    excluded = set(config.get("exclude_products", []))

    stores: list[Store] = []
    products: dict[str, Product] = {}
    offers: list[tuple[str, str, int]] = []
    for entry in config["stores"]:
        lookup = entry["lookup"]
        query = urlencode({
            "provinceCode": lookup["province"], "districtCode": lookup["district"],
            "wardCode": lookup["ward"], "pageNumber": 1, "pageSize": 100,
        })
        store = parse_store(
            fetch_json(f"{base}/mt/api/web/v1/store-by-chain?{query}"), entry["store_code"]
        )
        stores.append(store)
        log(f"Chi nhánh {store.ma_cn}: {store.ten_cn}")
        sleep(delay)
        for category in config["categories"]:
            query = urlencode({
                "orderByDesc": "true", "pageNumber": 1, "pageSize": limit,
                "slug": category["slug"], "storeCode": entry["store_code"],
                "storeGroupCode": entry["store_group"],
            })
            found = parse_products(
                fetch_json(f"{base}/it/api/web/v3/item/category?{query}"),
                category["name"], limit + len(excluded),
            )
            found = [p for p in found if p.ma_sp not in excluded][:limit]
            log(f"  {category['name']}: {len(found)} sản phẩm")
            for product in found:
                first = products.setdefault(product.ma_sp, product)
                if first.uom != product.uom:
                    # e.g. one branch lists a carton, the other a 4-pack: prices not comparable.
                    log(f"  Bỏ {product.ma_sp} ở {store.ma_cn}: đơn vị {product.uom} khác {first.uom}")
                    continue
                offers.append((store.ma_cn, product.ma_sp, product.gia_goc))
            sleep(delay)

    image_names: dict[str, str] = {}
    for index, product in enumerate(products.values(), 1):
        suffix = PurePosixPath(urlsplit(product.image_url).path).suffix.lower()
        name = product.ma_sp + (suffix if suffix in {".jpg", ".jpeg", ".png", ".webp"} else ".jpg")
        for url in (thumbnail_url(product.image_url), product.image_url):
            try:
                (stage / "images" / name).write_bytes(fetch_bytes(safe_url(url)))
                image_names[product.ma_sp] = name
                break
            except Exception as exc:  # a missing picture should not lose the whole crawl
                error = exc
        else:
            log(f"  Không tải được ảnh {product.ma_sp}: {error}")
        if index % 20 == 0:
            log(f"Đã tải {index}/{len(products)} ảnh")
        sleep(image_delay)

    _write_csv(stage / "stores.csv", STORE_FIELDS, [
        (s.ma_cn, s.ten_cn, s.dia_chi) for s in stores
    ])
    _write_csv(stage / "products.csv", PRODUCT_FIELDS, [
        (p.ma_sp, p.ten, p.danh_muc, p.gia_goc, image_names.get(p.ma_sp, ""))
        for p in sorted(products.values(), key=lambda p: (p.danh_muc, p.ma_sp))
    ])
    _write_csv(stage / "offers.csv", OFFER_FIELDS, sorted(offers))
    manifest = {
        "source": "winmart.vn public web API",
        "crawled_on": date.today().isoformat(),
        "stores": len(stores),
        "products": len(products),
        "offers": len(offers),
        "images": len(image_names),
        "excluded": sorted(excluded),
        "note": "Third-party content for a private demo. Do not commit or publish.",
    }
    (stage / "manifest.json").write_text(
        json.dumps(manifest, ensure_ascii=False, indent=2) + "\n", encoding="utf-8"
    )
    if output.exists():
        shutil.rmtree(output)
    stage.rename(output)
    return manifest


def _write_csv(path: Path, header: tuple[str, ...], rows) -> None:
    with path.open("w", encoding="utf-8", newline="") as stream:
        writer = csv.writer(stream, lineterminator="\n")
        writer.writerow(header)
        writer.writerows(rows)


__all__ = ["crawl", "http_client", "load_crawl_config", "parse_products", "parse_store"]
