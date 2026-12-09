"""Deterministic CSV and manifest serialization."""

from __future__ import annotations

import csv
import hashlib
import json
import os
import shutil
import tempfile
from collections import Counter
from dataclasses import asdict
from datetime import date
from pathlib import Path
from typing import Any, Iterable

from .models import RetailDataset
from .validation import classify_expiry


TABLES = {
    "products.csv": (
        "products",
        (
            "product_id", "template_id", "sku", "brand", "name", "package_size",
            "category", "storage_type", "shelf_life_min_days", "shelf_life_max_days",
            "unit_cost", "selling_price", "data_origin",
        ),
    ),
    "stores.csv": (
        "stores",
        ("store_id", "name", "timezone", "data_origin"),
    ),
    "store_staff.csv": (
        "store_staff",
        ("staff_id", "store_id", "display_name", "role", "active", "data_origin"),
    ),
    "inventory_lots.csv": (
        "inventory_lots",
        (
            "lot_id", "store_id", "product_id", "quantity_on_hand", "received_at",
            "expiry_date", "shelf_location", "status", "data_origin",
        ),
    ),
}


def sha256_file(path: str | Path) -> str:
    return hashlib.sha256(Path(path).read_bytes()).hexdigest()


def _csv_value(value: object) -> object:
    if value is None:
        return ""
    if isinstance(value, bool):
        return "true" if value else "false"
    return value


def _write_csv(path: Path, rows: Iterable[object], fieldnames: tuple[str, ...]) -> None:
    with path.open("w", encoding="utf-8", newline="") as stream:
        writer = csv.DictWriter(stream, fieldnames=fieldnames, lineterminator="\n")
        writer.writeheader()
        for row in rows:
            values = asdict(row)
            writer.writerow({field: _csv_value(values[field]) for field in fieldnames})


def _manifest(
    dataset: RetailDataset,
    settings: dict[str, Any],
    stage: Path,
    input_hashes: dict[str, str],
) -> dict[str, Any]:
    near_threshold = max(int(day) for day in settings["near_expiry_days"])
    observed_scenarios = Counter(
        classify_expiry(lot.expiry_date, settings["as_of"], near_expiry_days=near_threshold)
        for lot in dataset.inventory_lots
    )
    scenarios = {
        key: observed_scenarios[key]
        for key in settings["expiry_distribution"]
    }
    as_of = date.fromisoformat(settings["as_of"])
    observed_near_days = Counter(
        str((date.fromisoformat(lot.expiry_date or "") - as_of).days)
        for lot in dataset.inventory_lots
        if classify_expiry(lot.expiry_date, settings["as_of"], near_expiry_days=near_threshold)
        == "near_expiry"
    )
    near_days = {
        day: observed_near_days[day]
        for day in settings["near_expiry_days"]
    }
    return {
        "schema_version": settings.get("schema_version", 1),
        "dataset_version": settings.get("dataset_version", "retail-expiry-v1"),
        "seed": settings["seed"],
        "as_of": settings["as_of"],
        "data_origin": "SYNTHETIC",
        "row_counts": {
            "inventory_lots": len(dataset.inventory_lots),
            "products": len(dataset.products),
            "store_staff": len(dataset.store_staff),
            "stores": len(dataset.stores),
        },
        "expiry_scenario_counts": dict(sorted(scenarios.items())),
        "near_expiry_day_counts": dict(sorted(near_days.items(), key=lambda item: int(item[0]))),
        "input_sha256": dict(sorted(input_hashes.items())),
        "files": {
            filename: {"sha256": sha256_file(stage / filename)}
            for filename in sorted(TABLES)
        },
    }


def _publish_directory(stage: Path, output: Path) -> None:
    if output.exists() and not output.is_dir():
        raise ValueError(f"output exists and is not a directory: {output}")
    backup: Path | None = None
    try:
        if output.exists():
            backup = Path(tempfile.mkdtemp(prefix=f".{output.name}.backup-", dir=output.parent))
            backup.rmdir()
            os.replace(output, backup)
        os.replace(stage, output)
    except Exception:
        if backup is not None and backup.exists() and not output.exists():
            os.replace(backup, output)
        raise
    else:
        if backup is not None:
            shutil.rmtree(backup)


def write_dataset(
    dataset: RetailDataset,
    settings: dict[str, Any],
    output_dir: str | Path,
    *,
    input_hashes: dict[str, str] | None = None,
) -> Path:
    """Write a complete dataset, replacing an earlier output without stale files."""
    output = Path(output_dir).resolve()
    output.parent.mkdir(parents=True, exist_ok=True)
    stage = Path(tempfile.mkdtemp(prefix=f".{output.name}.stage-", dir=output.parent))
    try:
        for filename, (attribute, fieldnames) in TABLES.items():
            _write_csv(stage / filename, getattr(dataset, attribute), fieldnames)
        manifest = _manifest(dataset, settings, stage, input_hashes or {})
        (stage / "manifest.json").write_text(
            json.dumps(manifest, ensure_ascii=False, indent=2, sort_keys=True) + "\n",
            encoding="utf-8",
            newline="\n",
        )
        _publish_directory(stage, output)
    finally:
        if stage.exists():
            shutil.rmtree(stage)
    return output
