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


__all__ = [
    "AnswerGenerationRequest",
    "GeneratedAnswerDraft",
    "GenerationUsage",
]
