"""Load and validate the versioned expiry-alert policy."""

from __future__ import annotations

import json
import hashlib
from pathlib import Path
from typing import Any

from .alert_models import AlertRule, ExpiryPolicy, LabelRule


ALERT_TYPES = {"MISSING_EXPIRY", "EXPIRED", "EXPIRES_TODAY", "NEAR_EXPIRY"}
LABEL_TYPES = {"EXPIRES_TODAY", "NEAR_EXPIRY"}


def _non_blank(value: object, field: str) -> str:
    if not isinstance(value, str) or not value.strip():
        raise ValueError(f"{field} must be a non-blank string")
    return value


def _read_json(path: str | Path) -> dict[str, Any]:
    resolved = Path(path)
    try:
        payload = json.loads(resolved.read_text(encoding="utf-8"))
    except (FileNotFoundError, json.JSONDecodeError) as exc:
        raise ValueError(f"cannot load expiry policy {resolved}: {exc}") from exc
    if not isinstance(payload, dict):
        raise ValueError("expiry policy root must be an object")
    return payload


def load_expiry_policy(path: str | Path) -> ExpiryPolicy:
    resolved = Path(path)
    payload = _read_json(resolved)
    schema_version = payload.get("schema_version")
    if not isinstance(schema_version, int) or isinstance(schema_version, bool) or schema_version <= 0:
        raise ValueError("schema_version must be a positive integer")
    policy_version = _non_blank(payload.get("policy_version"), "policy_version")
    near_days = payload.get("near_expiry_days")
    if not isinstance(near_days, int) or isinstance(near_days, bool) or near_days <= 0:
        raise ValueError("near_expiry_days must be a positive integer")
    assigned_role = _non_blank(payload.get("assigned_role"), "assigned_role")

    raw_alerts = payload.get("alerts")
    if not isinstance(raw_alerts, dict) or set(raw_alerts) != ALERT_TYPES:
        raise ValueError(f"alerts must contain exactly {sorted(ALERT_TYPES)}")
    alerts: dict[str, AlertRule] = {}
    for alert_type, raw_rule in raw_alerts.items():
        if not isinstance(raw_rule, dict) or set(raw_rule) != {"severity", "recommended_action"}:
            raise ValueError(f"invalid alert mapping for {alert_type}")
        alerts[alert_type] = AlertRule(
            severity=_non_blank(raw_rule["severity"], f"alerts.{alert_type}.severity"),
            recommended_action=_non_blank(
                raw_rule["recommended_action"], f"alerts.{alert_type}.recommended_action"
            ),
        )

    raw_labels = payload.get("labels")
    if not isinstance(raw_labels, dict) or set(raw_labels) != LABEL_TYPES:
        raise ValueError(f"labels must contain exactly {sorted(LABEL_TYPES)}")
    labels: dict[str, LabelRule] = {}
    for alert_type, raw_rule in raw_labels.items():
        if not isinstance(raw_rule, dict) or set(raw_rule) != {"label_type", "text_template"}:
            raise ValueError(f"invalid label mapping for {alert_type}")
        labels[alert_type] = LabelRule(
            label_type=_non_blank(raw_rule["label_type"], f"labels.{alert_type}.label_type"),
            text_template=_non_blank(
                raw_rule["text_template"], f"labels.{alert_type}.text_template"
            ),
        )

    return ExpiryPolicy(
        schema_version=schema_version,
        policy_version=policy_version,
        near_expiry_days=near_days,
        assigned_role=assigned_role,
        alerts=alerts,
        labels=labels,
        source_hash=hashlib.sha256(resolved.read_bytes()).hexdigest(),
    )
