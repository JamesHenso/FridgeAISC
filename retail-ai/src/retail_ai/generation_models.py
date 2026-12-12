"""Contracts for citation-grounded marketing knowledge generation."""

from __future__ import annotations

from dataclasses import dataclass

from .knowledge_models import KnowledgeChunk


@dataclass(frozen=True)
class AnswerGenerationRequest:
    query: str
    language: str
    chunks: tuple[KnowledgeChunk, ...]


@dataclass(frozen=True)
class GenerationUsage:
    prompt_tokens: int
    completion_tokens: int
    total_tokens: int


@dataclass(frozen=True)
class GeneratedAnswerDraft:
    answer: str
    cited_chunk_ids: tuple[str, ...]
    model: str
    usage: GenerationUsage


@dataclass(frozen=True)
class GroundedEvidence:
    rank: int
    score: float
    chunk: KnowledgeChunk


@dataclass(frozen=True)
class GroundedCitation:
    chunk_id: str
    source_id: str
    source_title: str
    publisher: str
    source_url: str
    heading: str


@dataclass(frozen=True)
class GroundedAnswer:
    query: str
    language: str
    answer: str
    model: str
    usage: GenerationUsage
    evidence: tuple[GroundedEvidence, ...]
    citations: tuple[GroundedCitation, ...]


__all__ = [
    "AnswerGenerationRequest",
    "GeneratedAnswerDraft",
    "GenerationUsage",
    "GroundedAnswer",
    "GroundedCitation",
    "GroundedEvidence",
]
