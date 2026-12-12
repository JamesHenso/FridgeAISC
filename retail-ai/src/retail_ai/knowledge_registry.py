"""Validation for the reviewed marketing-source allowlist."""

from __future__ import annotations

import json
import re
from datetime import date
from pathlib import Path
from urllib.parse import urlparse

from .knowledge_models import KnowledgeSource


SOURCE_REQUIRED_FIELDS = {
    "source_id", "title", "publisher", "url", "format", "language",
    "source_type", "published_at",
}
SOURCE_OPTIONAL_FIELDS = {"include_headings"}
SOURCE_FORMATS = {"html", "pdf"}
SOURCE_LANGUAGES = {"en", "vi"}
SOURCE_TYPES = {"GUIDANCE", "RESEARCH", "RETAILER_CASE"}


def _non_blank(value: object, field: str) -> str:
    if not isinstance(value, str) or not value.strip():
        raise ValueError(f"{field} must be a non-blank string")
    return value.strip()


def load_source_registry(path: str | Path) -> tuple[KnowledgeSource, ...]:
    resolved = Path(path)
    try:
        payload = json.loads(resolved.read_text(encoding="utf-8"))
    except (FileNotFoundError, json.JSONDecodeError) as exc:
        raise ValueError(f"cannot load marketing source registry {resolved}: {exc}") from exc
    if not isinstance(payload, dict) or set(payload) != {
        "schema_version", "allowed_hosts", "sources"
    }:
        raise ValueError("marketing source registry has an invalid root schema")
    if payload["schema_version"] != 1:
        raise ValueError("marketing source registry schema_version must be 1")
    hosts = payload["allowed_hosts"]
    if not isinstance(hosts, list) or not hosts:
        raise ValueError("allowed_hosts must be a non-empty array")
    allowed_hosts = {_non_blank(host, "allowed_hosts entry").casefold() for host in hosts}
    raw_sources = payload["sources"]
    if not isinstance(raw_sources, list) or not raw_sources:
        raise ValueError("sources must be a non-empty array")

    sources: list[KnowledgeSource] = []
    ids: set[str] = set()
    urls: set[str] = set()
    for index, raw in enumerate(raw_sources):
        if (
            not isinstance(raw, dict)
            or not SOURCE_REQUIRED_FIELDS.issubset(raw)
            or not set(raw).issubset(SOURCE_REQUIRED_FIELDS | SOURCE_OPTIONAL_FIELDS)
        ):
            raise ValueError(f"source[{index}] has an invalid schema")
        source_id = _non_blank(raw["source_id"], f"source[{index}].source_id")
        if re.fullmatch(r"[A-Z][A-Z0-9_]*", source_id) is None:
            raise ValueError(
                f"source[{index}].source_id must match [A-Z][A-Z0-9_]*"
            )
        if source_id in ids:
            raise ValueError(f"duplicate source_id: {source_id}")
        ids.add(source_id)
        url = _non_blank(raw["url"], f"source[{index}].url")
        parsed = urlparse(url)
        if parsed.scheme != "https":
            raise ValueError(f"source {source_id} must use HTTPS")
        if (parsed.hostname or "").casefold() not in allowed_hosts:
            raise ValueError(f"source {source_id} host is not in the allowlist")
        if url in urls:
            raise ValueError(f"duplicate source URL: {url}")
        urls.add(url)
        source_format = _non_blank(raw["format"], f"source[{index}].format")
        language = _non_blank(raw["language"], f"source[{index}].language")
        source_type = _non_blank(raw["source_type"], f"source[{index}].source_type")
        if source_format not in SOURCE_FORMATS:
            raise ValueError(f"source {source_id} has unsupported format")
        if language not in SOURCE_LANGUAGES:
            raise ValueError(f"source {source_id} has unsupported language")
        if source_type not in SOURCE_TYPES:
            raise ValueError(f"source {source_id} has unsupported source_type")
        published_at = raw["published_at"]
        if published_at is not None:
            if not isinstance(published_at, str):
                raise ValueError(f"source {source_id} published_at must be an ISO date or null")
            try:
                date.fromisoformat(published_at)
            except ValueError as exc:
                raise ValueError(f"source {source_id} published_at must be an ISO date or null") from exc
        include_headings = raw.get("include_headings", [])
        if (
            not isinstance(include_headings, list)
            or any(not isinstance(item, str) or not item.strip() for item in include_headings)
            or len({item.casefold() for item in include_headings}) != len(include_headings)
        ):
            raise ValueError(f"source {source_id} include_headings must contain unique text")
        sources.append(KnowledgeSource(
            source_id=source_id,
            title=_non_blank(raw["title"], f"source[{index}].title"),
            publisher=_non_blank(raw["publisher"], f"source[{index}].publisher"),
            url=url,
            format=source_format,
            language=language,
            source_type=source_type,
            published_at=published_at,
            include_headings=tuple(item.strip() for item in include_headings),
        ))
    return tuple(sorted(sources, key=lambda source: source.source_id))
