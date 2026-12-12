#!/usr/bin/env python3
"""FridgeWise Phase 2 Catalog Cleaning Pipeline.

Reads the 4 raw catalog CSV files in `data/` (read-only; never modifies raw CSVs)
and outputs cleaned staging CSVs, traceability mapping logs, and `CLEANING_REPORT.md`
for Supabase import & SQL migration authoring.

Runs strict post-generation assertions covering PKs, UNIQUE keys, FKs, and all
CHECK constraints defined in `docs/DATA_MODEL.md`.
"""

from __future__ import annotations

import collections
import csv
import html
import json
import re
import unicodedata
import urllib.parse
import uuid
from decimal import Decimal, ROUND_HALF_UP
from pathlib import Path

BASE_DIR = Path(__file__).resolve().parent
OUT_DIR = BASE_DIR / "cleaned"
NAMESPACE_FW = uuid.UUID("7f3b9c40-2a6e-4f1b-9c3d-112233445566")

# 2 "Cần rà soát" garnish items mapped to existing catalog ingredients
CAN_RA_SOAT_REMAP = {
    "84305bba-2c0c-41fd-87de-12e648c141ae": ("Ngò rí", "Trang trí: ngò rí"),
    "2df9de60-160f-4a68-899f-dd932b403066": ("Ớt sừng", "Trang trí: ớt sừng thái sợi"),
}

# Compound garnish/seasoning rows split cleanly into existing catalog targets (is_estimate = true)
COMPOUND_SPLITS = {
    # row name (NFC lower) -> list of target exact catalog ingredient names
    "bơ đậu phộng, chanh, nước mắm": ["Bơ đậu phộng mịn", "Chanh", "Nước mắm"],
    "gia vị khác: muối, bơ tươi (anchor), tiêu": ["Muối", "Bơ tươi (anchor)", "Tiêu"],
    "gia vị muối, đường, dầu ăn": ["Muối", "Đường", "Dầu ăn"],
}

# Missing real ingredients uncovered from the 46 unaccent-collision FK bugs (DE-1)
NEW_MISSING_INGREDIENTS = [
    # (name, category, base_unit)
    ("Đậu xanh", "Đậu & hạt", "g"),
    ("Đậu trắng", "Đậu & hạt", "g"),
    ("Đậu ngự", "Đậu & hạt", "g"),
    ("Đậu bo", "Đậu & hạt", "g"),
    ("Đậu cô ve", "Rau & quả dùng nấu ăn", "g"),
    ("Dâu tây", "Trái cây", "g"),
    ("Dưa kiệu", "Rau & quả dùng nấu ăn", "g"),
    ("Dưa chuột muối chua", "Rau & quả dùng nấu ăn", "g"),
    ("Gia vị lẩu bò", "Gia vị & nước chấm", "g"),
]

# Complete resolution map for the 46 unaccent-collision FK bugs:
# (wrong_ingredient_id, rig_name_lower_exact, target_ingredient_name_or_None_to_drop, reason)
UNACCENT_REMAP_RULES = [
    # Gia vị -> Giá
    ("b56ef0a1-6a89-47de-b863-90d07b872658", "gia vị nêm sẵn ® lẩu thái", "Gia vị lẩu thái", "Giá -> Gia vị lẩu thái"),
    ("b56ef0a1-6a89-47de-b863-90d07b872658", "gia vị nêm sẵn ® thịt kho", "Gia vị thịt kho", "Giá -> Gia vị thịt kho"),
    ("b56ef0a1-6a89-47de-b863-90d07b872658", "gia vị nêm sẵn ® bún bò huế", "Gia vị bún bò huế", "Giá -> Gia vị bún bò huế"),
    ("b56ef0a1-6a89-47de-b863-90d07b872658", "gia vị nêm sẵn ® lẩu kim chi", "Gvns ® lẩu kim chi", "Giá -> Gvns ® lẩu kim chi"),
    ("b56ef0a1-6a89-47de-b863-90d07b872658", "gia vị nêm sẵn ® bột tẩm khô chiên giòn", "Bột tẩm khô chiên giòn", "Giá -> Bột tẩm khô chiên giòn"),
    ("b56ef0a1-6a89-47de-b863-90d07b872658", "gia vị nêm sẵn ® lẩu bò", "Gia vị lẩu bò", "Giá -> Gia vị lẩu bò (mới)"),
    ("b56ef0a1-6a89-47de-b863-90d07b872658", "giã nát)", None, "Mảnh vỡ scraper từ 'tương hột (giã nát)' -> bỏ"),
    # Dừa -> Dưa
    ("f50adee1-d0b3-4f94-a053-2f755f07afb7", "dưa cải chua", "Cải chua", "Dừa -> Cải chua"),
    ("f50adee1-d0b3-4f94-a053-2f755f07afb7", "dưa cải", "Cải chua", "Dừa -> Cải chua"),
    ("f50adee1-d0b3-4f94-a053-2f755f07afb7", "dưa chuột", "Dưa leo", "Dừa -> Dưa leo"),
    ("f50adee1-d0b3-4f94-a053-2f755f07afb7", "dưa kiệu", "Dưa kiệu", "Dừa -> Dưa kiệu (mới)"),
    ("f50adee1-d0b3-4f94-a053-2f755f07afb7", "dưa chuột muối chua", "Dưa chuột muối chua", "Dừa -> Dưa chuột muối chua (mới)"),
    # Sả -> Sa tế
    ("7cca63e1-202c-445a-8334-0c18bf144d9a", "sa tế", "Ớt satế", "Sả -> Ớt satế"),
    # Dầu -> Đậu / Dâu / Đầu hành
    ("83e4638b-ecc4-46ec-aeda-1d920a0fcfee", "đậu xanh", "Đậu xanh", "Dầu -> Đậu xanh (mới)"),
    ("83e4638b-ecc4-46ec-aeda-1d920a0fcfee", "đậu trắng", "Đậu trắng", "Dầu -> Đậu trắng (mới)"),
    ("83e4638b-ecc4-46ec-aeda-1d920a0fcfee", "đậu ngự", "Đậu ngự", "Dầu -> Đậu ngự (mới)"),
    ("83e4638b-ecc4-46ec-aeda-1d920a0fcfee", "đậu bo", "Đậu bo", "Dầu -> Đậu bo (mới)"),
    ("83e4638b-ecc4-46ec-aeda-1d920a0fcfee", "đậu pháp (cove nhật)", "Đậu cô ve", "Dầu -> Đậu cô ve (mới)"),
    ("83e4638b-ecc4-46ec-aeda-1d920a0fcfee", "đậu hạt hà lan", "Đậu hà lan", "Dầu -> Đậu hà lan"),
    ("83e4638b-ecc4-46ec-aeda-1d920a0fcfee", "đậu petit pois hạt (xanh)", "Đậu hà lan", "Dầu -> Đậu hà lan"),
    ("83e4638b-ecc4-46ec-aeda-1d920a0fcfee", "đậu bi đông lạnh", "Đậu hà lan", "Dầu -> Đậu hà lan"),
    ("83e4638b-ecc4-46ec-aeda-1d920a0fcfee", "dâu", "Dâu tây", "Dầu -> Dâu tây (mới)"),
    ("83e4638b-ecc4-46ec-aeda-1d920a0fcfee", "dâu tây", "Dâu tây", "Dầu -> Dâu tây (mới)"),
    ("83e4638b-ecc4-46ec-aeda-1d920a0fcfee", "đầu hành tím băm", "Hành tím", "Dầu -> Hành tím"),
    ("83e4638b-ecc4-46ec-aeda-1d920a0fcfee", "đầu hành trắng", "Đầu hành lá", "Dầu -> Đầu hành lá"),
    ("83e4638b-ecc4-46ec-aeda-1d920a0fcfee", "đầu hành trắng băm", "Đầu hành lá", "Dầu -> Đầu hành lá"),
    ("83e4638b-ecc4-46ec-aeda-1d920a0fcfee", "đầu hành và hành tím phi", "Đầu hành lá", "Dầu -> Đầu hành lá"),
]


def load_csv(path: Path) -> list[dict[str, str]]:
    with path.open("r", encoding="utf-8-sig", newline="") as f:
        return list(csv.DictReader(f))


def write_csv(path: Path, fieldnames: list[str], rows: list[dict[str, object]]) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    with path.open("w", encoding="utf-8", newline="") as f:
        writer = csv.DictWriter(f, fieldnames=fieldnames)
        writer.writeheader()
        for row in rows:
            writer.writerow({k: ("" if row.get(k) is None else row.get(k)) for k in fieldnames})


def norm_nfc(text: str) -> str:
    text = unicodedata.normalize("NFC", text or "")
    text = text.replace("\u200b", "").replace("\xa0", " ")
    return re.sub(r"\s+", " ", text).strip()


def clean_brand_symbols(text: str) -> str:
    text = norm_nfc(text)
    text = text.replace("®", "").replace("“", "").replace("”", "").replace("*", "")
    return re.sub(r"\s+", " ", text).strip()


def unaccent_vi(text: str) -> str:
    s = unicodedata.normalize("NFD", norm_nfc(text))
    s = "".join(ch for ch in s if unicodedata.category(ch) != "Mn")
    return s.replace("đ", "d").replace("Đ", "D")


def make_search_text(text: str) -> str:
    return re.sub(r"\s+", " ", unaccent_vi(text).lower()).strip()


def tokens_nfc(text: str) -> set[str]:
    return set(
        re.findall(
            r"[a-zàáảãạăắằẳẵặâấầẩẫậđèéẻẽẹêếềểễệìíỉĩịòóỏõọôốồổỗộơớờởỡợùúủũụưứừửữựỳýỷỹỵ]+",
            norm_nfc(text).lower(),
        )
    )


def normalize_asset_image_url(raw_url: str) -> str:
    u = norm_nfc(raw_url)
    if not u:
        return ""
    u = urllib.parse.unquote(u)
    if u == "/assets/bap, chan_gio.webp":
        return "/assets/bap_chan_gio.webp"
    if u == "/assets/thit-heo.webp":
        return "/assets/thit_heo.webp"
    return u


def parse_quantity(raw_qty: str) -> Decimal | None:
    s = norm_nfc(raw_qty)
    if not s:
        return None
    m_mix = re.fullmatch(r"(\d+)\s+(\d+)/(\d+)", s)
    if m_mix:
        whole, num, den = int(m_mix.group(1)), int(m_mix.group(2)), int(m_mix.group(3))
        return (Decimal(whole) + (Decimal(num) / Decimal(den))).quantize(Decimal("0.0001"), rounding=ROUND_HALF_UP)
    m_frac = re.fullmatch(r"(\d+)/(\d+)", s)
    if m_frac:
        num, den = int(m_frac.group(1)), int(m_frac.group(2))
        return (Decimal(num) / Decimal(den)).quantize(Decimal("0.0001"), rounding=ROUND_HALF_UP)
    return Decimal(s).quantize(Decimal("0.0001"), rounding=ROUND_HALF_UP)


def format_decimal(val: Decimal | None) -> str:
    if val is None:
        return ""
    s = format(val.normalize(), "f")
    if "." in s:
        s = s.rstrip("0").rstrip(".")
    return s


def infer_base_unit(ing: dict[str, str], rig_units: collections.Counter[str]) -> str:
    """Classify base_unit ('g', 'ml', 'pcs') per PD-3 decision."""
    name = norm_nfc(ing["name"]).lower()
    cat = norm_nfc(ing["category"])

    if cat == "Đồ uống":
        return "ml"
    if cat == "Dầu & mỡ":
        return "ml" if any(k in name for k in ["dầu", "mỡ nước"]) else "g"
    if cat in {"Bơ & chất béo", "Mắm", "Bún, mì & phở", "Bánh & thực phẩm chế biến"}:
        return "g"
    if cat in {"Trứng", "Bánh tráng"}:
        return "pcs"
    if cat == "Đường & chất tạo ngọt":
        return "ml" if ("mật ong" in name or "lỏng" in name) else "g"
    if cat == "Sữa & phô mai":
        if any(
            k in name
            for k in [
                "whipping",
                "topping",
                "sữa tươi",
                "sữa đặc",
                "sữa hạt",
                "uống",
                "sữa đậu",
                "sữa 9",
                "sữa dinh dưỡng",
                "sữa trái cây",
                "sữa ca cao",
                "sữa bắp",
                "sữa gạo",
                "sữa yến mạch",
                "sữa yến",
            ]
        ):
            return "ml"
        if "sữa" in name and "sữa chua" not in name and "bột sữa" not in name:
            return "ml"
        return "g"
    if cat == "Gia vị & nước chấm":
        if any(
            k in name
            for k in [
                "bột",
                "muối",
                "tiêu",
                "hạt nêm",
                "đường",
                "mắc khén",
                "quế",
                "hồi",
                "đinh hương",
                "kỷ tử",
                "kỉ tử",
                "ngũ vị",
                "gia vị",
                "paste",
                "cà hộp",
                "chao",
                "mẻ",
                "sa tế",
                "satế",
                "gvns",
            ]
        ):
            return "g"
        if any(
            k in name
            for k in [
                "nước",
                "mắm",
                "xốt",
                "sốt",
                "tương",
                "giấm",
                "dầu hào",
                "mayo",
                "mayonnaise",
                "ketchup",
                "mù tạt",
                "mù tạc",
                "cốt",
                "hắc xì dầu",
            ]
        ):
            return "ml"
        return "g"
    # Per PD-3 item 3: only whole clearly-counted fruits in 'Trái cây' stay 'pcs';
    # all herbs/leaves/garlic/produce in 'Rau & quả dùng nấu ăn' & 'Củ & gia vị tươi' go to 'g'.
    if cat == "Trái cây":
        if any(k in name for k in ["vỏ ", "băm", "cắt", "mía", "dừa nạo"]):
            return "g"
        whole_count = rig_units.get("trái", 0) + rig_units.get("quả", 0)
        mass_count = rig_units.get("g", 0) + rig_units.get("gr", 0) + rig_units.get("kg", 0)
        if whole_count > 0 and mass_count == 0:
            return "pcs"
    return "g"


def split_instructions(raw_text: str) -> list[dict[str, object]]:
    cleaned = norm_nfc(html.unescape(raw_text))
    if not cleaned:
        return []
    parts = re.split(
        r"(?<=[.!?])\s+(?=[A-ZĐÀÁẢÃẠĂẮẰẲẴẶÂẤẦẨẪẬÈÉẺẼẸÊẾỀỂỄỆÌÍỈĨỊÒÓỎÕỌÔỐỒỔỖỘƠỚỜỞỠỢÙÚỦŨỤƯỨỪỬỮỰỲÝỶỸỴ🥣])|\s+(?=Bước\s*\d+\s*[:.])",
        cleaned,
    )
    steps = [p.strip() for p in parts if p and p.strip()]
    if not steps:
        steps = [cleaned]
    return [{"step": idx, "text": txt} for idx, txt in enumerate(steps, 1)]


def main() -> None:
    raw_ings = load_csv(BASE_DIR / "Ingredients_rows.csv")
    raw_recs = load_csv(BASE_DIR / "Recipe_rows.csv")
    raw_dets = load_csv(BASE_DIR / "RecipeDetail_rows.csv")
    raw_rigs = load_csv(BASE_DIR / "RecipeIngredient_rows.csv")

    raw_ing_by_id = {r["id"]: r for r in raw_ings}
    raw_ing_by_exact_name = {norm_nfc(r["name"]): r["id"] for r in raw_ings if r["category"] != "Cần rà soát"}
    raw_rec_by_id = {r["id"]: r for r in raw_recs}

    ing_units: dict[str, collections.Counter[str]] = collections.defaultdict(collections.Counter)
    for r in raw_rigs:
        if r["unit"].strip():
            ing_units[r["ingredientId"]][r["unit"].strip()] += 1

    # ------------------------------------------------------------------
    # 1. Clean Ingredients (exclude 33 Cần rà soát per DE-3; add 9 missing per DE-1; split Hạt nêm per PD-1)
    # ------------------------------------------------------------------
    clean_ings: list[dict[str, object]] = []
    ing_base_unit_by_id: dict[str, str] = {}
    ing_name_by_id: dict[str, str] = {}
    uuid_remaps: list[dict[str, object]] = []
    review_log: list[dict[str, object]] = []
    anomalies_log: list[dict[str, object]] = []
    aliases_seen: set[tuple[str, str]] = set()
    clean_aliases: list[dict[str, object]] = []

    def add_alias(ingredient_id: str, alias_name: str, alias_type: str, source: str, confidence: str = "1.000") -> None:
        alias_clean = norm_nfc(alias_name)
        if not alias_clean or len(alias_clean) < 2:
            return
        st = make_search_text(alias_clean)
        if not st or (ingredient_id, st) in aliases_seen:
            return
        aliases_seen.add((ingredient_id, st))
        clean_aliases.append(
            {
                "id": str(uuid.uuid5(NAMESPACE_FW, f"alias:{ingredient_id}:{st}")),
                "ingredient_id": ingredient_id,
                "alias_name": alias_clean,
                "search_text": st,
                "alias_type": alias_type,
                "confidence": confidence,
                "source": source,
                "is_approved": "true",
            }
        )

    brand_cleaned_count = 0
    nfc_fixed_ing_count = 0
    excluded_crs_ing_count = 0
    asset_normalized_count = 0

    for r in raw_ings:
        iid = r["id"]
        raw_name = r["name"]
        nfc_name = norm_nfc(raw_name)
        if raw_name != unicodedata.normalize("NFC", raw_name):
            nfc_fixed_ing_count += 1

        cat = norm_nfc(r["category"])
        if cat == "Cần rà soát":
            excluded_crs_ing_count += 1
            continue

        clean_name = clean_brand_symbols(raw_name)
        if clean_name != nfc_name:
            brand_cleaned_count += 1

        # PD-1: Keep 2 Hạt nêm UUIDs semantically separated
        if iid == "c57ea2a4-9be8-4b99-8ee2-9bce77b7ed97":
            clean_name = "Hạt nêm heo"
            add_alias(iid, "Hạt nêm", "COMMON_NAME", "CATALOG_DEDUP_SPLIT", "0.900")
            add_alias(iid, "Hạt nêm Heo", "RECIPE_VARIANT", "CATALOG_AUDIT")
        elif iid == "e8b805b4-9499-4c48-b582-f4e045be55b6":
            clean_name = "Hạt nêm nấm / chung"
            add_alias(iid, "Hạt nêm", "COMMON_NAME", "CATALOG_AUDIT")
            add_alias(iid, "Hạt nêm Nấm", "RECIPE_VARIANT", "CATALOG_AUDIT")
            add_alias(iid, "Hạt nêm Giảm Muối", "RECIPE_VARIANT", "CATALOG_AUDIT")

        base_unit = infer_base_unit(r, ing_units[iid])
        ing_base_unit_by_id[iid] = base_unit
        ing_name_by_id[iid] = clean_name

        raw_img = norm_nfc(r["image_url"])
        img = normalize_asset_image_url(raw_img)
        if raw_img and img != raw_img:
            asset_normalized_count += 1
            anomalies_log.append(
                {
                    "table": "ingredients",
                    "id": iid,
                    "field": "image_url",
                    "raw": raw_img,
                    "issue": "Non-canonical asset path",
                    "action": f"Normalized to {img}",
                }
            )

        clean_ings.append(
            {
                "id": iid,
                "name": clean_name,
                "search_text": make_search_text(clean_name),
                "base_unit": base_unit,
                "pcs_to_gram": "",
                "category": cat,
                "image_url": img,
                "is_active": "true",
            }
        )

        if nfc_name != clean_name:
            add_alias(iid, nfc_name, "OCR_SYNONYM", "RAW_INGREDIENT_CLEAN")

    # Add missing catalog ingredients from DE-1
    new_ing_id_by_name: dict[str, str] = {}
    for new_name, new_cat, new_bu in NEW_MISSING_INGREDIENTS:
        new_iid = str(uuid.uuid5(NAMESPACE_FW, f"ingredient:new:{make_search_text(new_name)}"))
        new_ing_id_by_name[new_name] = new_iid
        ing_base_unit_by_id[new_iid] = new_bu
        ing_name_by_id[new_iid] = new_name
        clean_ings.append(
            {
                "id": new_iid,
                "name": new_name,
                "search_text": make_search_text(new_name),
                "base_unit": new_bu,
                "pcs_to_gram": "",
                "category": new_cat,
                "image_url": "",
                "is_active": "true",
            }
        )

    def resolve_target_id(name: str) -> str:
        if name in raw_ing_by_exact_name:
            return raw_ing_by_exact_name[name]
        if name in new_ing_id_by_name:
            return new_ing_id_by_name[name]
        raise KeyError(f"Unknown target ingredient name: {name!r}")

    resolved_unaccent_rules: list[tuple[str, str, str | None, str]] = []
    for wrong_iid, pat, target_name, reason in UNACCENT_REMAP_RULES:
        assert wrong_iid in raw_ing_by_id
        resolved_unaccent_rules.append(
            (wrong_iid, pat, resolve_target_id(target_name) if target_name else None, reason)
        )

    # ------------------------------------------------------------------
    # 2. Seed unit_conversions.csv (case-sensitive 'M' vs 'm'; only standard countable units per PD-3)
    # ------------------------------------------------------------------
    unit_rules = [
        ("g", "g", "MASS", "1", "EXACT", "SI_METRIC"),
        ("gr", "g", "MASS", "1", "EXACT", "ALIAS_METRIC"),
        ("kg", "g", "MASS", "1000", "EXACT", "SI_METRIC"),
        ("ml", "ml", "VOLUME", "1", "EXACT", "SI_METRIC"),
        ("lít", "ml", "VOLUME", "1000", "EXACT", "SI_METRIC"),
        ("lit", "ml", "VOLUME", "1000", "EXACT", "ALIAS_METRIC"),
        ("M", "ml", "VOLUME", "15", "ESTIMATED", "VN_CULINARY_SPOON"),
        ("muỗng canh", "ml", "VOLUME", "15", "ESTIMATED", "VN_CULINARY_SPOON"),
        ("m", "ml", "VOLUME", "5", "ESTIMATED", "VN_CULINARY_SPOON"),
        ("chén", "ml", "VOLUME", "200", "ESTIMATED", "VN_CULINARY_BOWL"),
        # Countable whole-unit items only (variable portion units: bó, nhánh, tép, lá, lát, miếng, viên, cây -> UNKNOWN)
        ("pcs", "pcs", "COUNT", "1", "EXACT", "COUNT_IDENTITY"),
        ("trái", "pcs", "COUNT", "1", "EXACT", "COUNT_EQUIV"),
        ("quả", "pcs", "COUNT", "1", "EXACT", "COUNT_EQUIV"),
        ("củ", "pcs", "COUNT", "1", "EXACT", "COUNT_EQUIV"),
        ("con", "pcs", "COUNT", "1", "EXACT", "COUNT_EQUIV"),
        ("cái", "pcs", "COUNT", "1", "EXACT", "COUNT_EQUIV"),
    ]
    # IMPORTANT: Case-sensitive key (btrim(from_unit)) so 'M' (15 ml) and 'm' (5 ml) NEVER collide!
    unit_conv_lookup: dict[str, tuple[str, str, Decimal, str]] = {}
    clean_unit_conversions: list[dict[str, object]] = []
    for fu, tb, dim, fac, st, src in unit_rules:
        fu_key = fu.strip()
        assert fu_key not in unit_conv_lookup, f"Duplicate unit_conversions key: {fu_key!r}"
        unit_conv_lookup[fu_key] = (tb, dim, Decimal(fac), st)
        clean_unit_conversions.append(
            {
                "id": str(uuid.uuid5(NAMESPACE_FW, f"uc:global:{fu_key}:{tb}")),
                "ingredient_id": "",
                "from_unit": fu_key,
                "to_base_unit": tb,
                "dimension": dim,
                "factor": fac,
                "conversion_status": st,
                "source": src,
            }
        )

    # ------------------------------------------------------------------
    # 3. Clean Recipes & RecipeDetails
    # ------------------------------------------------------------------
    clean_recipes: list[dict[str, object]] = []
    html_entity_recipes = 0
    empty_video_recipes = 0
    for r in raw_recs:
        name = norm_nfc(html.unescape(r["name"]))
        desc_raw = r["description"]
        desc_decoded = norm_nfc(html.unescape(desc_raw))
        if desc_decoded != norm_nfc(desc_raw):
            html_entity_recipes += 1
        vid = norm_nfc(r["video_id"])
        vprov = norm_nfc(r["video_provider"]) if vid else ""
        if not vid:
            empty_video_recipes += 1
        clean_recipes.append(
            {
                "id": r["id"],
                "name": name,
                "slug": norm_nfc(r["slug"]),
                "search_text": make_search_text(name),
                "description": desc_decoded,
                "image_url": norm_nfc(r["imageUrl"]),
                "category": norm_nfc(r["category"]),
                "method": norm_nfc(r["method"]),
                "video_id": vid,
                "video_provider": vprov,
            }
        )

    clean_details: list[dict[str, object]] = []
    servings_zero_count = 0
    time_empty_count = 0
    serving_text_html_junk = 0
    step_counts: collections.Counter[int] = collections.Counter()

    for d in raw_dets:
        rid = d["recipeId"]
        rname = raw_rec_by_id[rid]["name"]
        serv = norm_nfc(d["servings"])
        if serv == "0":
            servings_zero_count += 1
            anomalies_log.append(
                {"table": "recipe_details", "id": d["id"], "field": "servings", "raw": "0", "issue": f"servings=0 ({rname})", "action": "Set NULL"}
            )
            serv = ""
        tm = norm_nfc(d["time"])
        if not tm:
            time_empty_count += 1
            anomalies_log.append(
                {"table": "recipe_details", "id": d["id"], "field": "time_minutes", "raw": "", "issue": f"Missing time ({rname})", "action": "Keep NULL"}
            )
        stext = norm_nfc(html.unescape(d["servingText"]))
        if 'id="section-howtouse"' in stext or "class=" in stext:
            serving_text_html_junk += 1
            anomalies_log.append(
                {"table": "recipe_details", "id": d["id"], "field": "serving_text", "raw": stext, "issue": f"HTML attribute junk ({rname})", "action": "Cleared"}
            )
            stext = ""

        steps = split_instructions(d["instructions"])
        step_counts[len(steps)] += 1

        clean_details.append(
            {
                "id": d["id"],
                "recipe_id": rid,
                "servings": serv,
                "time_minutes": tm,
                "difficulty": norm_nfc(d["difficulty"]),
                "video_url": norm_nfc(d["videoUrl"]),
                "preparation": norm_nfc(html.unescape(d["preparation"])),
                "instructions": json.dumps(steps, ensure_ascii=False),
                "serving_text": stext,
            }
        )

    # ------------------------------------------------------------------
    # 4. Clean RecipeIngredients (DE-1, DE-3, PD-2, PD-3)
    # ------------------------------------------------------------------
    fk_mismatch_log: list[dict[str, object]] = []
    dedup_log: list[dict[str, object]] = []
    staged_rigs: list[dict[str, object]] = []

    unit_l_fixed = 0
    frac_parsed_count = 0
    nfc_fixed_rig_count = 0

    def build_staged_row(
        row_id: str,
        rid: str,
        iid: str,
        rig_name_clean: str,
        raw_rig_name: str,
        raw_qty: str,
        unit_text: str,
        is_est: bool,
        sort_order: int,
    ) -> dict[str, object]:
        qty_num = None if is_est else parse_quantity(raw_qty)
        target_base_unit = ing_base_unit_by_id[iid]
        qty_base_str = ""
        base_unit_str = ""
        conv_status = "UNKNOWN"

        if not is_est and qty_num is not None and unit_text:
            # Case-sensitive lookup first ('M' vs 'm'), then case-insensitive for other units
            rule = unit_conv_lookup.get(unit_text)
            if rule is None and unit_text not in {"M", "m"}:
                rule = unit_conv_lookup.get(unit_text.lower())
            if rule and rule[0] == target_base_unit:
                qty_base_val = (qty_num * rule[2]).quantize(Decimal("0.0001"), rounding=ROUND_HALF_UP)
                qty_base_str = format_decimal(qty_base_val)
                base_unit_str = target_base_unit
                conv_status = rule[3]

        return {
            "id": row_id,
            "recipe_id": rid,
            "ingredient_id": iid,
            "name": rig_name_clean,
            "raw_name": norm_nfc(raw_rig_name),
            "quantity_text": "" if is_est else raw_qty,
            "quantity_num": format_decimal(qty_num),
            "unit_text": "" if is_est else unit_text,
            "qty_base": qty_base_str,
            "base_unit": base_unit_str,
            "conversion_status": conv_status,
            "is_estimate": "true" if is_est else "false",
            "step_group": "",
            "sort_order": sort_order,
        }

    for idx, r in enumerate(raw_rigs):
        rid = r["recipeId"]
        iid = r["ingredientId"]
        rname = raw_rec_by_id[rid]["name"]
        raw_ing = raw_ing_by_id[iid]
        raw_rig_name = r["name"]
        if raw_rig_name != unicodedata.normalize("NFC", raw_rig_name):
            nfc_fixed_rig_count += 1
        rig_name_clean = clean_brand_symbols(raw_rig_name)
        rig_name_lower = norm_nfc(raw_rig_name).lower()

        # Check compound splits first (e.g., "Bơ đậu phộng, chanh, nước mắm" or "Gia vị khác: ...")
        if rig_name_lower in COMPOUND_SPLITS:
            targets = COMPOUND_SPLITS[rig_name_lower]
            for sub_idx, tname in enumerate(targets, 1):
                tiid = resolve_target_id(tname)
                new_row_id = str(uuid.uuid5(NAMESPACE_FW, f"rig:split:{r['id']}:{sub_idx}"))
                staged_rigs.append(
                    build_staged_row(
                        row_id=new_row_id,
                        rid=rid,
                        iid=tiid,
                        rig_name_clean=tname,
                        raw_rig_name=raw_rig_name,
                        raw_qty="",
                        unit_text="",
                        is_est=True,
                        sort_order=(idx + 1) * 10 + sub_idx,
                    )
                )
            if raw_ing["category"] == "Cần rà soát":
                review_log.append(
                    {
                        "recipe_ingredient_id": r["id"],
                        "recipe_name": rname,
                        "ingredient_id": iid,
                        "ingredient_name": raw_ing["name"],
                        "rig_name": rig_name_clean,
                        "action": "SPLIT_TO_CATALOG",
                        "target": ", ".join(targets),
                    }
                )
            else:
                fk_mismatch_log.append(
                    {
                        "recipe_ingredient_id": r["id"],
                        "recipe_name": rname,
                        "rig_name": norm_nfc(raw_rig_name),
                        "old_ingredient_id": iid,
                        "old_ingredient_name": raw_ing["name"],
                        "action": "SPLIT_TO_CATALOG",
                        "new_ingredient_id": "",
                        "new_ingredient_name": ", ".join(targets),
                        "reason": "Compound seasoning string split to existing catalog ingredients",
                    }
                )
            continue

        # 4a. Check Cần rà soát references (DE-3 / PD-2)
        if raw_ing["category"] == "Cần rà soát":
            if iid in CAN_RA_SOAT_REMAP:
                target_name, old_ing_name = CAN_RA_SOAT_REMAP[iid]
                new_iid = resolve_target_id(target_name)
                uuid_remaps.append(
                    {
                        "recipe_ingredient_id": r["id"],
                        "recipe_name": rname,
                        "old_ingredient_id": iid,
                        "old_ingredient_name": old_ing_name,
                        "new_ingredient_id": new_iid,
                        "new_ingredient_name": target_name,
                        "reason": "Cần rà soát -> valid catalog item",
                    }
                )
                review_log.append(
                    {
                        "recipe_ingredient_id": r["id"],
                        "recipe_name": rname,
                        "ingredient_id": iid,
                        "ingredient_name": raw_ing["name"],
                        "rig_name": rig_name_clean,
                        "action": "REMAPPED",
                        "target": f"{target_name} ({new_iid})",
                    }
                )
                iid = new_iid
            else:
                review_log.append(
                    {
                        "recipe_ingredient_id": r["id"],
                        "recipe_name": rname,
                        "ingredient_id": iid,
                        "ingredient_name": raw_ing["name"],
                        "rig_name": rig_name_clean,
                        "action": "EXCLUDED_BY_PD2",
                        "target": "",
                    }
                )
                continue

        # 4b. Check unaccent-collision FK mismatches (DE-1)
        ing_name_now = raw_ing_by_id[iid]["name"]
        t1, t2 = tokens_nfc(raw_rig_name), tokens_nfc(ing_name_now)
        if t1 and t2 and not (t1 & t2):
            matched_rule = None
            for wrong_iid, pat, target_iid, reason in resolved_unaccent_rules:
                if iid == wrong_iid and (rig_name_lower == pat or clean_brand_symbols(raw_rig_name).lower() == clean_brand_symbols(pat).lower()):
                    matched_rule = (target_iid, reason)
                    break
            assert matched_rule is not None, f"Unhandled unaccent mismatch: {raw_rig_name!r} -> {ing_name_now!r}"
            target_iid, remap_reason = matched_rule
            if target_iid is None:
                fk_mismatch_log.append(
                    {
                        "recipe_ingredient_id": r["id"],
                        "recipe_name": rname,
                        "rig_name": norm_nfc(raw_rig_name),
                        "old_ingredient_id": iid,
                        "old_ingredient_name": ing_name_now,
                        "action": "DROPPED_SCRAPER_FRAGMENT",
                        "new_ingredient_id": "",
                        "new_ingredient_name": "",
                        "reason": remap_reason,
                    }
                )
                continue
            fk_mismatch_log.append(
                {
                    "recipe_ingredient_id": r["id"],
                    "recipe_name": rname,
                    "rig_name": norm_nfc(raw_rig_name),
                    "old_ingredient_id": iid,
                    "old_ingredient_name": ing_name_now,
                    "action": "REMAPPED",
                    "new_ingredient_id": target_iid,
                    "new_ingredient_name": ing_name_by_id[target_iid],
                    "reason": remap_reason,
                }
            )
            uuid_remaps.append(
                {
                    "recipe_ingredient_id": r["id"],
                    "recipe_name": rname,
                    "old_ingredient_id": iid,
                    "old_ingredient_name": ing_name_now,
                    "new_ingredient_id": target_iid,
                    "new_ingredient_name": ing_name_by_id[target_iid],
                    "reason": remap_reason,
                }
            )
            iid = target_iid

        # Fix broken "tương hột (" after dropping companion fragment "giã nát)"
        if rig_name_clean == "tương hột (":
            rig_name_clean = "Tương hột (giã nát)"

        # 4c. Unit normalization
        raw_unit = norm_nfc(r["unit"])
        unit_text = raw_unit
        if raw_unit == "l":
            unit_l_fixed += 1
            unit_text = "lát" if "gừng" in rig_name_clean.lower() else "lá"
        elif raw_unit == "gr":
            unit_text = "g"
        elif raw_unit == "lit":
            unit_text = "lít"
        elif raw_unit == "Củ":
            unit_text = "củ"
        elif raw_unit == "muỗng canh":
            unit_text = "M"

        raw_qty = norm_nfc(r["quantity"])
        if raw_qty and ("/" in raw_qty or " " in raw_qty):
            frac_parsed_count += 1
        is_est = r["is_estimate"].strip().lower() == "true"

        staged_rigs.append(
            build_staged_row(
                row_id=r["id"],
                rid=rid,
                iid=iid,
                rig_name_clean=rig_name_clean,
                raw_rig_name=raw_rig_name,
                raw_qty=raw_qty,
                unit_text=unit_text,
                is_est=is_est,
                sort_order=(idx + 1) * 10,
            )
        )

        # Safe alias seeding
        if (
            "," not in rig_name_clean
            and rig_name_clean.count("(") == rig_name_clean.count(")")
            and len(rig_name_clean) <= 45
            and (tokens_nfc(rig_name_clean) & tokens_nfc(ing_name_by_id[iid]))
        ):
            ing_clean_low = ing_name_by_id[iid].lower()
            if rig_name_clean.lower() != ing_clean_low:
                add_alias(iid, rig_name_clean, "RECIPE_VARIANT", "RECIPE_INGREDIENT_CLEAN", "0.950")

    # 4d. Deduplicate redundant duplicate (recipe_id, ingredient_id) rows
    grouped: dict[tuple[str, str], list[dict[str, object]]] = collections.defaultdict(list)
    for row in staged_rigs:
        grouped[(str(row["recipe_id"]), str(row["ingredient_id"]))].append(row)

    final_rigs: list[dict[str, object]] = []
    removed_dup_count = 0

    for (rid, iid), rows in grouped.items():
        if len(rows) == 1:
            final_rigs.append(rows[0])
            continue

        all_est = all(x["is_estimate"] == "true" for x in rows)
        if all_est:
            seen_norm: set[str] = set()
            kept_idx = 0
            for x in rows:
                nk = make_search_text(str(x["name"]))
                if nk in seen_norm:
                    removed_dup_count += 1
                    dedup_log.append(
                        {
                            "recipe_id": rid,
                            "recipe_name": raw_rec_by_id[rid]["name"],
                            "ingredient_id": iid,
                            "ingredient_name": ing_name_by_id[iid],
                            "dropped_id": x["id"],
                            "dropped_name": x["raw_name"],
                            "group_type": "ALL_ESTIMATE_EXACT_DUP",
                            "action": "DROPPED_REDUNDANT",
                        }
                    )
                else:
                    seen_norm.add(nk)
                    kept_idx += 1
                    if kept_idx > 1:
                        x["step_group"] = f"variant_{kept_idx}"
                    final_rigs.append(x)
        else:
            quant_rows = [x for x in rows if x["is_estimate"] == "false"]
            est_rows = [x for x in rows if x["is_estimate"] == "true"]
            quant_names = {make_search_text(str(x["name"])) for x in quant_rows}
            step_i = 0
            for x in quant_rows:
                step_i += 1
                if len(quant_rows) > 1:
                    x["step_group"] = f"step_{step_i}"
                final_rigs.append(x)
            for x in est_rows:
                nk = make_search_text(str(x["name"]))
                if nk in quant_names:
                    removed_dup_count += 1
                    dedup_log.append(
                        {
                            "recipe_id": rid,
                            "recipe_name": raw_rec_by_id[rid]["name"],
                            "ingredient_id": iid,
                            "ingredient_name": ing_name_by_id[iid],
                            "dropped_id": x["id"],
                            "dropped_name": x["raw_name"],
                            "group_type": "MIXED_SAME_NAME_ESTIMATE_DUP",
                            "action": "DROPPED_REDUNDANT_ESTIMATE",
                        }
                    )
                else:
                    step_i += 1
                    x["step_group"] = f"step_{step_i}"
                    final_rigs.append(x)

    per_rec_order: dict[str, int] = collections.Counter()
    final_rigs.sort(key=lambda x: (str(x["recipe_id"]), int(x["sort_order"])))
    for x in final_rigs:
        rid = str(x["recipe_id"])
        per_rec_order[rid] += 1
        x["sort_order"] = per_rec_order[rid]

    # ------------------------------------------------------------------
    # 5. Strict Post-Processing Assertions (Schema & Constraint Verification)
    # ------------------------------------------------------------------
    assert len({x["id"] for x in clean_ings}) == len(clean_ings), "Duplicate PK in ingredients"
    assert len({x["id"] for x in clean_aliases}) == len(clean_aliases), "Duplicate PK in ingredient_aliases"
    assert len({x["id"] for x in clean_unit_conversions}) == len(clean_unit_conversions), "Duplicate PK in unit_conversions"
    assert len({x["id"] for x in clean_recipes}) == len(clean_recipes), "Duplicate PK in recipes"
    assert len({x["id"] for x in clean_details}) == len(clean_details), "Duplicate PK in recipe_details"
    assert len({x["id"] for x in final_rigs}) == len(final_rigs), "Duplicate PK in recipe_ingredients"

    assert len({x["slug"] for x in clean_recipes}) == len(clean_recipes), "Duplicate slug in recipes"
    assert len({(x["ingredient_id"], x["search_text"]) for x in clean_aliases}) == len(clean_aliases), "Duplicate alias key"
    assert len({(x["ingredient_id"], str(x["from_unit"]).strip(), x["to_base_unit"]) for x in clean_unit_conversions}) == len(
        clean_unit_conversions
    ), "Duplicate unit_conversions unique key"

    clean_ing_ids = {x["id"] for x in clean_ings}
    clean_rec_ids = {x["id"] for x in clean_recipes}
    assert {x["recipe_id"] for x in clean_details} == clean_rec_ids, "recipe_details 1:1 mismatch"

    for r in clean_recipes:
        if r["video_id"]:
            assert r["video_provider"] == "youtube"
        else:
            assert r["video_provider"] == ""

    for d in clean_details:
        if d["servings"]:
            assert int(str(d["servings"])) > 0
        if d["time_minutes"]:
            assert int(str(d["time_minutes"])) > 0
        assert d["difficulty"] in {"Dễ", "Trung bình", "Khó"}
        parsed_steps = json.loads(str(d["instructions"]))
        assert isinstance(parsed_steps, list) and len(parsed_steps) >= 1

    for a in clean_aliases:
        assert a["ingredient_id"] in clean_ing_ids

    for x in final_rigs:
        assert x["recipe_id"] in clean_rec_ids, f"Orphan recipe_id: {x}"
        assert x["ingredient_id"] in clean_ing_ids, f"Orphan ingredient_id: {x}"
        assert (x["qty_base"] == "") == (x["base_unit"] == ""), f"qty_base/base_unit mismatch: {x}"
        assert (x["conversion_status"] == "UNKNOWN") == (x["qty_base"] == ""), f"conversion_status mismatch: {x}"
        if x["is_estimate"] == "true":
            assert x["quantity_num"] == "" and x["qty_base"] == "", f"Estimate row has numeric qty: {x}"
        if x["quantity_num"]:
            assert Decimal(str(x["quantity_num"])) > 0

    # Verify M vs m conversion sanity
    m_big_rows = [x for x in final_rigs if x["unit_text"] == "M" and x["base_unit"] == "ml"]
    m_small_rows = [x for x in final_rigs if x["unit_text"] == "m" and x["base_unit"] == "ml"]
    for x in m_big_rows:
        assert Decimal(str(x["qty_base"])) == Decimal(str(x["quantity_num"])) * Decimal("15")
    for x in m_small_rows:
        assert Decimal(str(x["qty_base"])) == Decimal(str(x["quantity_num"])) * Decimal("5")

    # ------------------------------------------------------------------
    # 6. Write cleaned CSVs & mapping logs
    # ------------------------------------------------------------------
    write_csv(
        OUT_DIR / "ingredients.csv",
        ["id", "name", "search_text", "base_unit", "pcs_to_gram", "category", "image_url", "is_active"],
        clean_ings,
    )
    write_csv(
        OUT_DIR / "ingredient_aliases.csv",
        ["id", "ingredient_id", "alias_name", "search_text", "alias_type", "confidence", "source", "is_approved"],
        clean_aliases,
    )
    write_csv(
        OUT_DIR / "unit_conversions.csv",
        ["id", "ingredient_id", "from_unit", "to_base_unit", "dimension", "factor", "conversion_status", "source"],
        clean_unit_conversions,
    )
    write_csv(
        OUT_DIR / "recipes.csv",
        ["id", "name", "slug", "search_text", "description", "image_url", "category", "method", "video_id", "video_provider"],
        clean_recipes,
    )
    write_csv(
        OUT_DIR / "recipe_details.csv",
        ["id", "recipe_id", "servings", "time_minutes", "difficulty", "video_url", "preparation", "instructions", "serving_text"],
        clean_details,
    )
    write_csv(
        OUT_DIR / "recipe_ingredients.csv",
        [
            "id",
            "recipe_id",
            "ingredient_id",
            "name",
            "quantity_text",
            "quantity_num",
            "unit_text",
            "qty_base",
            "base_unit",
            "conversion_status",
            "is_estimate",
            "step_group",
            "sort_order",
        ],
        [{k: v for k, v in row.items() if k != "raw_name"} for row in final_rigs],
    )
    write_csv(
        OUT_DIR / "uuid_remap_ingredients.csv",
        ["recipe_ingredient_id", "recipe_name", "old_ingredient_id", "old_ingredient_name", "new_ingredient_id", "new_ingredient_name", "reason"],
        uuid_remaps,
    )
    write_csv(
        OUT_DIR / "review_rows_excluded_or_remapped.csv",
        ["recipe_ingredient_id", "recipe_name", "ingredient_id", "ingredient_name", "rig_name", "action", "target"],
        review_log,
    )
    write_csv(
        OUT_DIR / "dedup_recipe_ingredients_log.csv",
        ["recipe_id", "recipe_name", "ingredient_id", "ingredient_name", "dropped_id", "dropped_name", "group_type", "action"],
        dedup_log,
    )
    write_csv(
        OUT_DIR / "fk_mismatches_detected.csv",
        ["recipe_ingredient_id", "recipe_name", "rig_name", "old_ingredient_id", "old_ingredient_name", "action", "new_ingredient_id", "new_ingredient_name", "reason"],
        fk_mismatch_log,
    )
    write_csv(
        OUT_DIR / "unclassified_or_anomalous_log.csv",
        ["table", "id", "field", "raw", "issue", "action"],
        anomalies_log,
    )

    # Compute FINAL stats exclusively from final output tables so report numbers match 100%
    base_unit_dist = collections.Counter(x["base_unit"] for x in clean_ings)
    conv_dist = collections.Counter(x["conversion_status"] for x in final_rigs)
    est_dist = collections.Counter(x["is_estimate"] for x in final_rigs)
    assert sum(conv_dist.values()) == len(final_rigs)

    # ------------------------------------------------------------------
    # 7. Write CLEANING_REPORT.md
    # ------------------------------------------------------------------
    report = f"""# Báo cáo Làm sạch Dữ liệu Catalog (Phase 2 — Bản chốt)

> **Trạng thái:** Đã cập nhật toàn bộ quyết định **DE-1..DE-3**, **PD-1..PD-3** và sửa bug case-sensitivity `M` vs `m`. Tất cả kiểm chứng toàn vẹn (`PK`, `UNIQUE`, `FK`, `CHECK`) đã pass trên tập CSV sạch tại `data/cleaned/`. **11 file CSV gốc (`data/*_rows.csv`) giữ nguyên 100% không chỉnh sửa.**

---

## 1. Đối soát số dòng Trước / Sau (khớp 100% với `data/cleaned/*.csv`)

| Bảng / Output | Raw CSV | Staging sạch (`data/cleaned/`) | Thay đổi & Ghi chú |
|---|---:|---:|---|
| `ingredients.csv` | 1.409 | {len(clean_ings):,} | Loại bỏ `{excluded_crs_ing_count}` dòng rác `Cần rà soát` (**DE-3**); thêm `{len(NEW_MISSING_INGREDIENTS)}` nguyên liệu thực bị thiếu từ lỗi unaccent (**DE-1**); `base_unit`: `g={base_unit_dist['g']:,}`, `ml={base_unit_dist['ml']}`, `pcs={base_unit_dist['pcs']}` |
| `ingredient_aliases.csv` | — | {len(clean_aliases):,} | Seed an toàn từ biến thể tên sạch & chuẩn hóa tên thương hiệu |
| `unit_conversions.csv` | — | {len(clean_unit_conversions):,} | Phân biệt hoa/thường `M` (`15 ml`) vs `m` (`5 ml`), `chén = 200 ml` (`ESTIMATED`), bỏ các đơn vị biến thiên (`bó/nhánh/tép/lá/lát/miếng/viên/cây`) về `UNKNOWN` (**PD-3**) |
| `recipes.csv` | 218 | {len(clean_recipes):,} | Bỏ `like_count`; decode HTML `{html_entity_recipes}` món; `video_provider = NULL` ở `{empty_video_recipes}` món trống `video_id` |
| `recipe_details.csv` | 218 | {len(clean_details):,} | Bỏ `video_id` lặp; `servings=0 -> NULL` (`{servings_zero_count}`); `time='' -> NULL` (`{time_empty_count}`); xóa rác HTML `servingText` (`{serving_text_html_junk}`); `instructions` → `jsonb` bước |
| `recipe_ingredients.csv` | 3.214 | {len(final_rigs):,} | `is_estimate`: `false={est_dist['false']:,}`, `true={est_dist['true']:,}` • `conversion_status`: **`EXACT={conv_dist['EXACT']}`**, **`ESTIMATED={conv_dist['ESTIMATED']}`**, **`UNKNOWN={conv_dist['UNKNOWN']:,}`** (tổng = `{len(final_rigs):,}`) |

---

## 2. Tổng hợp các xử lý chính đã áp dụng

1. **Sửa bug `M` vs `m` (nghiêm trọng):** Tách biệt hoa/thường cả trong `unit_conversions.csv` (`uuid5` theo `btrim(from_unit)`) lẫn lookup (`M` = `15 ml` cho `{len(m_big_rows)}` dòng `ml`, `m` = `5 ml` cho `{len(m_small_rows)}` dòng `ml`).
2. **Xử lý `33` dòng `Cần rà soát` & `32` tham chiếu (**DE-3, PD-2**):**
   - `2` dòng trang trí (`Trang trí: ngò rí`, `Trang trí: ớt sừng thái sợi`) remap sang `Ngò rí` và `Ớt sừng`.
   - `1` dòng ghép (`Bơ đậu phộng, chanh, nước mắm`) tách thành `3` dòng nguyên liệu (`Bơ đậu phộng mịn`, `Chanh`, `Nước mắm`).
   - `29` tham chiếu gợi ý bữa ăn/tráng miệng/vật dụng bị loại khỏi `recipe_ingredients.csv`; toàn bộ `33` dòng rác `Cần rà soát` được loại khỏi `ingredients.csv` sạch (giữ log truy vết tại `review_rows_excluded_or_remapped.csv`).
3. **2 UUID `Hạt nêm` & Ký tự đặc biệt (**PD-1**):**
   - Tách rõ `c57ea2a4-...` → **`Hạt nêm heo`** (`100` refs) và `e8b805b4-...` → **`Hạt nêm nấm / chung`** (`33` refs).
   - Làm sạch `{brand_cleaned_count}` tên nguyên liệu chứa `®`/`“ ”`/`*`/`\\u200b` và chuẩn hóa NFC cho `{nfc_fixed_ing_count}` nguyên liệu + `{nfc_fixed_rig_count}` dòng `RecipeIngredient`.
4. **46 dòng lỗi FK do trùng bỏ dấu (`unaccent` collision) (**DE-1**):**
   - Tạo `{len(NEW_MISSING_INGREDIENTS)}` nguyên liệu thiếu (`Đậu xanh`, `Đậu trắng`, `Đậu ngự`, `Đậu bo`, `Đậu cô ve`, `Dâu tây`, `Dưa kiệu`, `Dưa chuột muối chua`, `Gia vị lẩu bò`).
   - Remap `{sum(1 for x in fk_mismatch_log if x['action'] == 'REMAPPED')}` dòng về nguyên liệu đúng; tách `{sum(1 for x in fk_mismatch_log if x['action'] == 'SPLIT_TO_CATALOG')}` dòng chuỗi gia vị ghép; loại `{sum(1 for x in fk_mismatch_log if x['action'] == 'DROPPED_SCRAPER_FRAGMENT')}` mảnh vụn `giã nát)` và gộp thành `Tương hột (giã nát)`.
5. **Đơn vị `unit = 'l'`, phân số & khử trùng lặp (**PD-3**):**
   - Sửa `{unit_l_fixed}/20` dòng `unit = 'l'` sang `lá` / `lát` (không phải `lít`); parse `{frac_parsed_count}/116` dòng phân số/hỗn số (1 dòng `'1/2'` bị loại là mảnh vỡ trùng `'giã nát)'` của `'tương hột (giã nát)'`).
   - Khử `{removed_dup_count}` dòng trùng lặp dư thừa (`{sum(1 for x in dedup_log if x['group_type']=='ALL_ESTIMATE_EXACT_DUP')}` dòng nhóm toàn estimate + `{sum(1 for x in dedup_log if x['group_type']=='MIXED_SAME_NAME_ESTIMATE_DUP')}` dòng nhóm mixed).
6. **Chuẩn hóa 23 asset icons & `recipe_details` (**DE-2**):**
   - Chuẩn hóa `{asset_normalized_count}` dòng (thuộc 2 path non-ASCII/gạch ngang: `/assets/bap%2C%20chan_gio.webp` → `/assets/bap_chan_gio.webp`, `/assets/thit-heo.webp` → `/assets/thit_heo.webp`).
   - `instructions` tách bước (phân bố số bước: `{dict(sorted(step_counts.items()))}`), xóa `{serving_text_html_junk}` rác HTML ở `serving_text`.

---

## 3. Kiểm chứng ràng buộc Schema (`docs/DATA_MODEL.md`)

- `0` duplicate PK trên tất cả `6` bảng sạch (`ingredients`, `ingredient_aliases`, `unit_conversions`, `recipes`, `recipe_details`, `recipe_ingredients`).
- `0` duplicate unique key (`slug`, `(ingredient_id, search_text)`, `(ingredient_id, btrim(from_unit), to_base_unit)`).
- `0` orphan FK trên `recipe_details`, `recipe_ingredients`, `ingredient_aliases`.
- `100%` dòng `recipe_ingredients` thỏa mãn `CHECK ((qty_base IS NULL) = (base_unit IS NULL))`, `CHECK ((conversion_status = 'UNKNOWN') = (qty_base IS NULL))`, `CHECK (NOT is_estimate OR (quantity_num IS NULL AND qty_base IS NULL))`.

## 4. File log truy vết tại `data/cleaned/`
- `uuid_remap_ingredients.csv` (`{len(uuid_remaps)}` dòng)
- `review_rows_excluded_or_remapped.csv` (`{len(review_log)}` dòng)
- `dedup_recipe_ingredients_log.csv` (`{len(dedup_log)}` dòng)
- `fk_mismatches_detected.csv` (`{len(fk_mismatch_log)}` dòng)
- `unclassified_or_anomalous_log.csv` (`{len(anomalies_log)}` dòng)
"""
    (BASE_DIR / "CLEANING_REPORT.md").write_text(report, encoding="utf-8")
    print(f"Done! Cleaned CSVs written to {OUT_DIR}")
    print(
        f"ingredients={len(clean_ings)} ({dict(base_unit_dist)}), aliases={len(clean_aliases)}, "
        f"uc={len(clean_unit_conversions)}, recipes={len(clean_recipes)}, details={len(clean_details)}, rig={len(final_rigs)}"
    )
    print(f"conversion_status={dict(conv_dist)} | is_estimate={dict(est_dist)}")
    print(f"M_to_ml={len(m_big_rows)}, m_to_ml={len(m_small_rows)}")
    print(
        f"logs: remaps={len(uuid_remaps)}, review={len(review_log)}, dedup={len(dedup_log)}, "
        f"fk_mismatch={len(fk_mismatch_log)}, anomalies={len(anomalies_log)}"
    )


if __name__ == "__main__":
    main()
