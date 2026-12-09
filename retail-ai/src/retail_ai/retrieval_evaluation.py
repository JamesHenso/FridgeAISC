"""Reviewed bilingual retrieval cases and reproducible evaluation reports."""

from __future__ import annotations

import json
import re
from dataclasses import dataclass
from pathlib import Path
from typing import Mapping, Sequence

from .retrieval import RetrievalHit


@dataclass(frozen=True)
class RetrievalEvaluationCase:
    case_id: str
    language: str
    query: str
    expected_source_ids: tuple[str, ...]


@dataclass(frozen=True)
class RetrievalCaseResult:
    evaluation_case: RetrievalEvaluationCase
    hits: tuple[RetrievalHit, ...]
    first_relevant_rank: int | None


@dataclass(frozen=True)
class RetrievalEvaluationResult:
    limit: int
    cases: tuple[RetrievalCaseResult, ...]

    @property
    def case_count(self) -> int:
        return len(self.cases)

    @property
    def hit_count(self) -> int:
        return sum(item.first_relevant_rank is not None for item in self.cases)


def _text(value: object, field: str) -> str:
    if not isinstance(value, str) or not value.strip():
        raise ValueError(f"{field} must be non-empty text")
    return value.strip()


def load_evaluation_cases(path: str | Path) -> tuple[RetrievalEvaluationCase, ...]:
    source = Path(path)
    try:
        payload = json.loads(source.read_text(encoding="utf-8"))
    except (OSError, json.JSONDecodeError) as exc:
        raise ValueError(f"cannot load retrieval evaluation cases {source}: {exc}") from exc
    if not isinstance(payload, dict) or set(payload) != {"schema_version", "cases"}:
        raise ValueError("retrieval evaluation root has an invalid schema")
    if payload["schema_version"] != 1:
        raise ValueError("retrieval evaluation schema_version must be 1")
    raw_cases = payload["cases"]
    if not isinstance(raw_cases, list) or not raw_cases:
        raise ValueError("retrieval evaluation cases must be a non-empty array")

    cases: list[RetrievalEvaluationCase] = []
    seen: set[str] = set()
    expected_fields = {"case_id", "language", "query", "expected_source_ids"}
    for index, raw in enumerate(raw_cases):
        if not isinstance(raw, dict) or set(raw) != expected_fields:
            raise ValueError(f"case[{index}] has an invalid schema")
        case_id = _text(raw["case_id"], f"case[{index}].case_id")
        if re.fullmatch(r"[A-Z][A-Z0-9_]*", case_id) is None:
            raise ValueError(f"case[{index}].case_id must be filesystem-safe uppercase text")
        if case_id in seen:
            raise ValueError(f"duplicate case_id: {case_id}")
        seen.add(case_id)
        language = _text(raw["language"], f"case[{index}].language")
        if language not in {"vi", "en"}:
            raise ValueError(f"case {case_id} has unsupported language")
        expected = raw["expected_source_ids"]
        if (
            not isinstance(expected, list)
            or not expected
            or any(not isinstance(item, str) or not item.strip() for item in expected)
            or len(set(expected)) != len(expected)
        ):
            raise ValueError(
                f"case {case_id} expected_source_ids must contain unique source IDs"
            )
        cases.append(RetrievalEvaluationCase(
            case_id=case_id,
            language=language,
            query=_text(raw["query"], f"case[{index}].query"),
            expected_source_ids=tuple(expected),
        ))
    return tuple(cases)


def evaluate_retrieval(
    cases: Sequence[RetrievalEvaluationCase],
    retrieval_tool,
    *,
    limit: int,
) -> RetrievalEvaluationResult:
    if not cases:
        raise ValueError("at least one evaluation case is required")
    if limit <= 0:
        raise ValueError("evaluation limit must be positive")
    results: list[RetrievalCaseResult] = []
    for evaluation_case in cases:
        hits = tuple(retrieval_tool.search(evaluation_case.query, limit=limit))
        expected = set(evaluation_case.expected_source_ids)
        first_rank = next(
            (
                rank for rank, hit in enumerate(hits, start=1)
                if hit.chunk.source_id in expected
            ),
            None,
        )
        results.append(RetrievalCaseResult(evaluation_case, hits, first_rank))
    return RetrievalEvaluationResult(limit=limit, cases=tuple(results))


def write_evaluation_report(
    result: RetrievalEvaluationResult,
    path: str | Path,
    *,
    metadata: Mapping[str, str],
) -> Path:
    destination = Path(path)
    destination.parent.mkdir(parents=True, exist_ok=True)
    percentage = 100.0 * result.hit_count / result.case_count
    lines = [
        "# Marketing Retrieval Evaluation",
        "",
        f"- Embedding: `{metadata.get('embedding', 'unknown')}`",
        f"- Model: `{metadata.get('model', 'unknown')}`",
        f"- Hit@{result.limit}: **{result.hit_count}/{result.case_count} ({percentage:.1f}%)**",
        "",
    ]
    for item in result.cases:
        case = item.evaluation_case
        outcome = "HIT" if item.first_relevant_rank is not None else "MISS"
        lines.extend([
            f"## {case.case_id}",
            "",
            f"- Language: `{case.language}`",
            f"- Query: {case.query}",
            f"- Expected sources: `{', '.join(case.expected_source_ids)}`",
            f"- Result: {outcome}",
            f"- First relevant rank: {item.first_relevant_rank or 'none'}",
            "",
        ])
        if not item.hits:
            lines.extend(["No results returned.", ""])
            continue
        for rank, hit in enumerate(item.hits, start=1):
            excerpt = " ".join(hit.chunk.text.split())[:600]
            lines.extend([
                f"### rank {rank} · score {hit.score:.4f}",
                "",
                f"- Source: `{hit.chunk.source_id}`",
                f"- Chunk: `{hit.chunk.chunk_id}`",
                f"- Citation: [{hit.chunk.source_title}]({hit.chunk.source_url})",
                f"- Heading: {hit.chunk.heading}",
                "",
                f"> {excerpt}",
                "",
            ])
    destination.write_text("\n".join(lines).rstrip() + "\n", encoding="utf-8", newline="\n")
    return destination


__all__ = [
    "RetrievalCaseResult",
    "RetrievalEvaluationCase",
    "RetrievalEvaluationResult",
    "evaluate_retrieval",
    "load_evaluation_cases",
    "write_evaluation_report",
]
