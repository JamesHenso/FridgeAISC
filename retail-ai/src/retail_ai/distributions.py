"""Deterministic allocation helpers for configured distributions."""

from __future__ import annotations

import math
from collections.abc import Mapping


def validate_weights(weights: Mapping[str, float], *, name: str = "weights") -> None:
    if not weights:
        raise ValueError(f"{name} must not be empty")
    values = list(weights.values())
    if any(not isinstance(value, (int, float)) or not math.isfinite(value) or value < 0 for value in values):
        raise ValueError(f"{name} must contain finite non-negative numbers")
    if not math.isclose(sum(values), 1.0, rel_tol=0, abs_tol=1e-9):
        raise ValueError(f"{name} must sum to 1")


def allocate_counts(total: int, weights: Mapping[str, float]) -> dict[str, int]:
    """Allocate an exact integer total using the largest-remainder method."""
    if not isinstance(total, int) or total < 0:
        raise ValueError("total must be a non-negative integer")
    validate_weights(weights)

    items = list(weights.items())
    raw = [total * float(weight) for _, weight in items]
    floors = [math.floor(value) for value in raw]
    remaining = total - sum(floors)
    ranked = sorted(
        range(len(items)),
        key=lambda index: (-(raw[index] - floors[index]), index),
    )
    for index in ranked[:remaining]:
        floors[index] += 1
    return {key: floors[index] for index, (key, _) in enumerate(items)}
