"""Validated loader for local deterministic marketing policy."""

from __future__ import annotations

import hashlib
import json
from pathlib import Path

from .marketing_models import MarketingPolicy


def load_marketing_policy(path: str | Path) -> MarketingPolicy:
    source = Path(path)
    try:
        content = source.read_bytes()
        payload = json.loads(content)
    except (OSError, json.JSONDecodeError) as exc:
        raise ValueError(f"cannot load marketing policy {source}: {exc}") from exc
    if not isinstance(payload, dict):
        raise ValueError("marketing policy must be a JSON object")
    required = {
        "schema_version", "policy_version", "currency", "allowed_alert_types",
        "candidate_discount_percentages", "minimum_margin_rate",
    }
    missing = required - payload.keys()
    if missing:
        raise ValueError(f"marketing policy missing fields: {sorted(missing)}")
    if payload["schema_version"] != 1:
        raise ValueError("unsupported marketing policy schema_version")
    for field_name in ("policy_version", "currency"):
        if not isinstance(payload[field_name], str) or not payload[field_name].strip():
            raise ValueError(f"{field_name} must be a non-empty string")
    alert_types = payload["allowed_alert_types"]
    if (
        not isinstance(alert_types, list)
        or not alert_types
        or any(not isinstance(item, str) or not item.strip() for item in alert_types)
    ):
        raise ValueError("allowed_alert_types must contain non-empty strings")
    if len(set(alert_types)) != len(alert_types):
        raise ValueError("allowed_alert_types must be unique")
    discounts = payload["candidate_discount_percentages"]
    if (
        not isinstance(discounts, list)
        or not discounts
        or any(type(item) is not int or item <= 0 or item >= 100 for item in discounts)
    ):
        raise ValueError("candidate discounts must be integer percentages between 1 and 99")
    if len(set(discounts)) != len(discounts):
        raise ValueError("candidate discount percentages must be unique")
    if discounts != sorted(discounts):
        raise ValueError("candidate discount percentages must be sorted")
    margin = payload["minimum_margin_rate"]
    if type(margin) not in {int, float} or not 0 <= float(margin) < 1:
        raise ValueError("minimum_margin_rate must be between 0 and 1")
    return MarketingPolicy(
        schema_version=1,
        policy_version=payload["policy_version"],
        currency=payload["currency"],
        allowed_alert_types=tuple(alert_types),
        candidate_discount_percentages=tuple(discounts),
        minimum_margin_rate=float(margin),
        source_hash=hashlib.sha256(content).hexdigest(),
    )


__all__ = ["load_marketing_policy"]
