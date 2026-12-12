"""Post formats modelled on how well-known Vietnamese retail chains write.

Only the voice and layout are borrowed: a post must never name the chain, or
customers would think the store belongs to it.
"""

from __future__ import annotations

import json
from dataclasses import dataclass
from pathlib import Path


@dataclass(frozen=True)
class StoreFormat:
    format_id: str
    name: str
    summary: str  # shown to staff
    guide: str  # tone and layout, for the language model
    template: str  # used when no model is available
    chain_names: tuple[str, ...] = ()  # names and nicknames a post must not use


def load_store_formats(path: str | Path) -> dict[str, StoreFormat]:
    try:
        rows = json.loads(Path(path).read_text(encoding="utf-8"))
        formats = [
            StoreFormat(
                format_id=row["id"],
                name=row["name"],
                summary=row["summary"],
                guide=row["guide"],
                template="\n".join(row["template"]),
                chain_names=tuple(row["chain_names"]),
            )
            for row in rows
        ]
    except (OSError, json.JSONDecodeError, KeyError, TypeError) as exc:
        raise ValueError(f"cannot load store formats {path}: {exc}") from exc
    return {item.format_id: item for item in formats}
