"""Contracts for curated marketing knowledge and reproducible chunks."""

from __future__ import annotations

from dataclasses import dataclass, field


@dataclass(frozen=True)
class KnowledgeSource:
    source_id: str
    title: str
    publisher: str
    url: str
    format: str
    language: str
    source_type: str
    published_at: str | None
    include_headings: tuple[str, ...] = field(default_factory=tuple)


@dataclass(frozen=True)
class FetchedResource:
    content: bytes
    retrieved_at: str


@dataclass(frozen=True)
class ParsedSection:
    heading: str
    text: str


@dataclass(frozen=True)
class KnowledgeChunk:
    chunk_id: str
    source_id: str
    source_title: str
    publisher: str
    source_url: str
    source_type: str
    language: str
    published_at: str | None
    retrieved_at: str
    content_sha256: str
    heading: str
    text: str


@dataclass(frozen=True)
class KnowledgeManifest:
    schema_version: int
    source_count: int
    chunk_count: int
    source_ids: tuple[str, ...] = field(default_factory=tuple)
    files: dict[str, str] = field(default_factory=dict)
