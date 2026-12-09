import sys
import tempfile
import unittest
from pathlib import Path


PROJECT_ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(PROJECT_ROOT / "src"))

from retail_ai.generation_evaluation import evaluate_generation, write_generation_report
from retail_ai.generation_models import (
    GenerationUsage,
    GroundedAnswer,
    GroundedCitation,
    GroundedEvidence,
)
from retail_ai.knowledge_models import KnowledgeChunk
from retail_ai.retrieval_evaluation import RetrievalEvaluationCase


def make_chunk(chunk_id: str, source_id: str) -> KnowledgeChunk:
    return KnowledgeChunk(
        chunk_id=chunk_id,
        source_id=source_id,
        source_title=f"Title {source_id}",
        publisher=f"Publisher {source_id}",
        source_url=f"https://example.org/{source_id.lower()}",
        source_type="GUIDANCE",
        language="vi",
        published_at=None,
        retrieved_at="2026-12-10T09:00:00+07:00",
        content_sha256="c" * 64,
        heading="Reviewed heading",
        text=f"Evidence for {source_id}.",
    )


def make_answer(query: str, language: str) -> GroundedAnswer:
    chunk = make_chunk("CHK_EXPECTED", "EXPECTED_SOURCE")
    return GroundedAnswer(
        query=query,
        language=language,
        answer="Câu trả lời nguyên văn từ model [CHK_EXPECTED].",
        model="Qwen3-4B-Q5_K_M",
        usage=GenerationUsage(200, 30, 230),
        evidence=(GroundedEvidence(1, 0.9123, chunk),),
        citations=(GroundedCitation(
            chunk_id=chunk.chunk_id,
            source_id=chunk.source_id,
            source_title=chunk.source_title,
            publisher=chunk.publisher,
            source_url=chunk.source_url,
            heading=chunk.heading,
        ),),
    )


class FixtureService:
    def __init__(self, failing_query: str | None = None) -> None:
        self.failing_query = failing_query
        self.calls = []

    def answer(self, query: str, language: str, *, limit: int):
        self.calls.append((query, language, limit))
        if query == self.failing_query:
            raise RuntimeError("fixture model unavailable")
        return make_answer(query, language)


class GenerationEvaluationTests(unittest.TestCase):
    def test_preserves_exact_answer_and_computes_expected_source_citation_metric(self) -> None:
        case = RetrievalEvaluationCase(
            "VI_CASE", "vi", "Câu hỏi nguyên văn?", ("EXPECTED_SOURCE",)
        )
        ticks = iter((10.0, 11.25))

        result = evaluate_generation(
            (case,), FixtureService(), limit=3, clock=lambda: next(ticks)
        )

        self.assertEqual(result.case_count, 1)
        self.assertEqual(result.success_count, 1)
        self.assertEqual(result.expected_source_citation_count, 1)
        item = result.cases[0]
        self.assertEqual(item.answer.answer, "Câu trả lời nguyên văn từ model [CHK_EXPECTED].")
        self.assertEqual(item.elapsed_seconds, 1.25)
        self.assertTrue(item.expected_source_cited)

    def test_records_failure_without_dropping_later_success(self) -> None:
        cases = (
            RetrievalEvaluationCase("VI_FAIL", "vi", "fail", ("EXPECTED_SOURCE",)),
            RetrievalEvaluationCase("EN_OK", "en", "succeed", ("EXPECTED_SOURCE",)),
        )
        ticks = iter((1.0, 2.0, 3.0, 5.5))

        result = evaluate_generation(
            cases, FixtureService(failing_query="fail"), limit=2, clock=lambda: next(ticks)
        )

        self.assertEqual(result.case_count, 2)
        self.assertEqual(result.success_count, 1)
        self.assertIn("fixture model unavailable", result.cases[0].error)
        self.assertIsNone(result.cases[0].answer)
        self.assertEqual(result.cases[1].answer.query, "succeed")
        self.assertEqual(result.cases[1].elapsed_seconds, 2.5)

    def test_plain_text_report_contains_exact_questions_answers_evidence_usage_and_latency(self) -> None:
        case = RetrievalEvaluationCase(
            "VI_CASE", "vi", "Câu hỏi nguyên văn?", ("EXPECTED_SOURCE",)
        )
        ticks = iter((10.0, 11.25))
        result = evaluate_generation(
            (case,), FixtureService(), limit=3, clock=lambda: next(ticks)
        )
        temporary = tempfile.TemporaryDirectory()
        self.addCleanup(temporary.cleanup)
        report = Path(temporary.name) / "generation.txt"

        write_generation_report(result, report, metadata={
            "embedding": "bge-m3",
            "generation_model": "Qwen3-4B-Q5_K_M",
            "hardware": "RTX 4060 8 GB",
            "runtime": "llama.cpp fixture",
        })

        content = report.read_text(encoding="utf-8")
        self.assertTrue(all(line == line.rstrip() for line in content.splitlines()))
        self.assertIn("Câu hỏi nguyên văn?", content)
        self.assertIn("Câu trả lời nguyên văn từ model [CHK_EXPECTED].", content)
        self.assertIn("https://example.org/expected_source", content)
        self.assertIn("score=0.9123", content)
        self.assertIn("Prompt tokens: 200", content)
        self.assertIn("Completion tokens: 30", content)
        self.assertIn("Thời gian toàn pipeline RAG: 1.250 giây", content)
        self.assertIn("Expected-source citation: 1/1", content)
        self.assertNotIn("# ", content)


if __name__ == "__main__":
    unittest.main()
