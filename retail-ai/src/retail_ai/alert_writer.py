"""Deterministic serialization for expiry agent results."""

from __future__ import annotations

import csv
import json
import os
import shutil
import tempfile
from collections import Counter
from dataclasses import asdict
from pathlib import Path
from typing import Iterable

from .alert_models import AlertSourceDataset, ExpiryAgentResult, ExpiryPolicy
from .writers import sha256_file


ALERT_FIELDS = (
    "alert_id", "lot_id", "store_id", "product_id", "product_name", "brand",
    "package_size", "quantity_on_hand", "shelf_location", "expiry_date", "as_of",
    "days_to_expiry", "alert_type", "severity", "recommended_action", "evidence",
    "status", "data_origin",
)
TASK_FIELDS = (
    "task_id", "alert_id", "lot_id", "store_id", "product_id", "quantity_to_label",
    "shelf_location", "label_type", "label_text", "expiry_date", "assigned_role",
    "status", "data_origin",
)
OUTPUT_FILES = ("expiry_alerts.csv", "label_tasks.csv")


def _csv_value(value: object) -> object:
    return "" if value is None else value


def _write_csv(path: Path, rows: Iterable[object], fields: tuple[str, ...]) -> None:
    with path.open("w", encoding="utf-8", newline="") as stream:
        writer = csv.DictWriter(stream, fieldnames=fields, lineterminator="\n")
        writer.writeheader()
        for row in rows:
            values = asdict(row)
            writer.writerow({field: _csv_value(values[field]) for field in fields})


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


def _manifest(
    result: ExpiryAgentResult,
    source: AlertSourceDataset,
    policy: ExpiryPolicy,
    stage: Path,
) -> dict[str, object]:
    observed = Counter(alert.alert_type for alert in result.alerts)
    return {
        "schema_version": 1,
        "policy_version": policy.policy_version,
        "as_of": source.as_of,
        "data_origin": "SYNTHETIC",
        "near_expiry_days": policy.near_expiry_days,
        "row_counts": {
            "expiry_alerts": len(result.alerts),
            "label_tasks": len(result.label_tasks),
        },
        "alert_type_counts": {
            alert_type: observed[alert_type] for alert_type in sorted(policy.alerts)
        },
        "source_sha256": dict(sorted(source.source_hashes.items())),
        "policy_sha256": policy.source_hash,
        "files": {
            filename: {"sha256": sha256_file(stage / filename)}
            for filename in OUTPUT_FILES
        },
    }


def write_alert_result(
    result: ExpiryAgentResult,
    source: AlertSourceDataset,
    policy: ExpiryPolicy,
    output_dir: str | Path,
) -> Path:
    output = Path(output_dir).resolve()
    output.parent.mkdir(parents=True, exist_ok=True)
    stage = Path(tempfile.mkdtemp(prefix=f".{output.name}.stage-", dir=output.parent))
    try:
        _write_csv(stage / "expiry_alerts.csv", result.alerts, ALERT_FIELDS)
        _write_csv(stage / "label_tasks.csv", result.label_tasks, TASK_FIELDS)
        manifest = _manifest(result, source, policy, stage)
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

