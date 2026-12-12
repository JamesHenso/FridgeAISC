"""Benchmark grounded generation while preserving exact model answers."""

from __future__ import annotations

import math
import time
from dataclasses import dataclass
from pathlib import Path
from typing import Callable, Mapping, Sequence

from .generation_models import GroundedAnswer
from .retrieval_evaluation import RetrievalEvaluationCase


@dataclass(frozen=True)
class GenerationCaseResult:
    evaluation_case: RetrievalEvaluationCase
    answer: GroundedAnswer | None
    elapsed_seconds: float
    error: str | None

    @property
    def expected_source_cited(self) -> bool:
        if self.answer is None:
            return False
        expected = set(self.evaluation_case.expected_source_ids)
        return any(item.source_id in expected for item in self.answer.citations)


@dataclass(frozen=True)
class GenerationEvaluationResult:
    limit: int
    cases: tuple[GenerationCaseResult, ...]

    @property
    def case_count(self) -> int:
        return len(self.cases)

    @property
    def success_count(self) -> int:
        return sum(item.answer is not None for item in self.cases)

    @property
    def expected_source_citation_count(self) -> int:
        return sum(item.expected_source_cited for item in self.cases)

    @property
    def total_elapsed_seconds(self) -> float:
        return sum(item.elapsed_seconds for item in self.cases)


def evaluate_generation(
    cases: Sequence[RetrievalEvaluationCase],
    service,
    *,
    limit: int,
    clock: Callable[[], float] = time.perf_counter,
) -> GenerationEvaluationResult:
    if not cases:
        raise ValueError("at least one generation evaluation case is required")
    if limit <= 0:
        raise ValueError("generation evaluation limit must be positive")
    results: list[GenerationCaseResult] = []
    for evaluation_case in cases:
        started = clock()
        answer = None
        error = None
        try:
            answer = service.answer(
                evaluation_case.query,
                evaluation_case.language,
                limit=limit,
            )
        except Exception as exc:  # benchmark records independent case failures
            error = f"{type(exc).__name__}: {exc}"
        elapsed = clock() - started
        if not math.isfinite(elapsed) or elapsed < 0:
            raise ValueError("generation benchmark clock returned invalid elapsed time")
        results.append(GenerationCaseResult(
            evaluation_case=evaluation_case,
            answer=answer,
            elapsed_seconds=elapsed,
            error=error,
        ))
    return GenerationEvaluationResult(limit=limit, cases=tuple(results))


def write_generation_report(
    result: GenerationEvaluationResult,
    path: str | Path,
    *,
    metadata: Mapping[str, str],
) -> Path:
    destination = Path(path)
    destination.parent.mkdir(parents=True, exist_ok=True)
    lines = [
        "BENCHMARK GROUNDED GENERATION CHO MARKETING RAG",
        "",
        f"Embedding: {metadata.get('embedding', 'unknown')}",
        f"Generation model: {metadata.get('generation_model', 'unknown')}",
        f"Hardware: {metadata.get('hardware', 'unknown')}",
        f"Runtime: {metadata.get('runtime', 'unknown')}",
        f"Top-k evidence: {result.limit}",
        f"Số case thành công: {result.success_count}/{result.case_count}",
        (
            "Expected-source citation: "
            f"{result.expected_source_citation_count}/{result.case_count}"
        ),
        f"Tổng thời gian toàn pipeline RAG: {result.total_elapsed_seconds:.3f} giây",
        "",
        (
            "Lưu ý: expected-source citation chỉ đo việc model trích dẫn ít nhất "
            "một nguồn đã được review cho query. Đây không phải điểm chất lượng "
            "ngôn ngữ hoặc bằng chứng production."
        ),
        "",
    ]
    for position, item in enumerate(result.cases, start=1):
        case = item.evaluation_case
        lines.extend([
            "=" * 72,
            f"CASE {position}: {case.case_id}",
            "=" * 72,
            f"Ngôn ngữ: {case.language}",
            f"Câu hỏi: {case.query}",
            f"Expected sources: {', '.join(case.expected_source_ids)}",
            f"Thời gian toàn pipeline RAG: {item.elapsed_seconds:.3f} giây",
        ])
        if item.answer is None:
            lines.extend([
                "Trạng thái: FAILED",
                f"Lỗi: {item.error}",
                "",
            ])
            continue
        answer = item.answer
        lines.extend([
            "Trạng thái: SUCCESS",
            f"Model thực tế: {answer.model}",
            (
                "Cited expected source: "
                f"{'YES' if item.expected_source_cited else 'NO'}"
            ),
            "",
            "CÂU TRẢ LỜI NGUYÊN VĂN",
            answer.answer,
            "",
            "CITATION ĐÃ XÁC THỰC",
        ])
        for citation in answer.citations:
            lines.append(
                f"- [{citation.chunk_id}] source={citation.source_id}; "
                f"publisher={citation.publisher}; title={citation.source_title}; "
                f"url={citation.source_url}"
            )
        lines.extend(["", "EVIDENCE ĐÃ RETRIEVE"])
        for evidence in answer.evidence:
            excerpt = " ".join(evidence.chunk.text.split())[:800].rstrip()
            lines.extend([
                (
                    f"- Hạng {evidence.rank}; score={evidence.score:.4f}; "
                    f"chunk={evidence.chunk.chunk_id}; "
                    f"source={evidence.chunk.source_id}; "
                    f"url={evidence.chunk.source_url}"
                ),
                f"  Trích đoạn: {excerpt}",
            ])
        lines.extend([
            "",
            "TOKEN USAGE",
            f"Prompt tokens: {answer.usage.prompt_tokens}",
            f"Completion tokens: {answer.usage.completion_tokens}",
            f"Total tokens: {answer.usage.total_tokens}",
            "",
        ])
    destination.write_text("\n".join(lines).rstrip() + "\n", encoding="utf-8", newline="\n")
    return destination


__all__ = [
    "GenerationCaseResult",
    "GenerationEvaluationResult",
    "evaluate_generation",
    "write_generation_report",
]
