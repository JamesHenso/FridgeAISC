import json
import sys
import tempfile
import unittest
from pathlib import Path


PROJECT_ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(PROJECT_ROOT / "src"))

from retail_ai.knowledge_models import KnowledgeChunk
from retail_ai.retrieval import RetrievalHit
from retail_ai.retrieval_evaluation import (
    evaluate_retrieval,
    load_evaluation_cases,
    write_evaluation_report,
)


def make_chunk(chunk_id: str, source_id: str, text: str) -> KnowledgeChunk:
    return KnowledgeChunk(
        chunk_id=chunk_id,
        source_id=source_id,
        source_title=f"Title {source_id}",
        publisher="Reviewed publisher",
        source_url=f"https://example.org/{source_id.casefold()}",
        source_type="GUIDANCE",
        language="en",
        published_at=None,
        retrieved_at="2026-12-10T00:00:00+00:00",
        content_sha256="a" * 64,
        heading="Strategy",
        text=text,
    )


class FixtureRetrievalTool:
    def __init__(self, responses) -> None:
        self.responses = responses

    def search(self, query: str, limit: int = 5):
        return tuple(self.responses[query][:limit])


class RetrievalEvaluationTests(unittest.TestCase):
    def setUp(self) -> None:
        temporary = tempfile.TemporaryDirectory()
        self.addCleanup(temporary.cleanup)
        self.root = Path(temporary.name)
        self.query_path = self.root / "queries.json"
        self.payload = {
            "schema_version": 1,
            "cases": [
                {
                    "case_id": "VI_DYNAMIC_PRICING",
                    "language": "vi",
                    "query": "Giảm giá thực phẩm gần hết hạn như thế nào?",
                    "expected_source_ids": ["EDEKA_CASE", "PRICING_STUDY"],
                },
                {
                    "case_id": "EN_LOYALTY",
                    "language": "en",
                    "query": "loyalty points promotion",
                    "expected_source_ids": ["GS25_CASE"],
                },
            ],
        }

    def _write(self, payload=None) -> Path:
        self.query_path.write_text(
            json.dumps(self.payload if payload is None else payload), encoding="utf-8"
        )
        return self.query_path

    def test_loads_reviewed_bilingual_cases_and_preserves_order(self) -> None:
        cases = load_evaluation_cases(self._write())

        self.assertEqual([case.case_id for case in cases], ["VI_DYNAMIC_PRICING", "EN_LOYALTY"])
        self.assertEqual(cases[0].language, "vi")
        self.assertEqual(cases[0].expected_source_ids, ("EDEKA_CASE", "PRICING_STUDY"))

    def test_rejects_duplicate_ids_empty_expectations_and_unknown_fields(self) -> None:
        invalid_payloads = []
        duplicate = json.loads(json.dumps(self.payload))
        duplicate["cases"][1]["case_id"] = "VI_DYNAMIC_PRICING"
        invalid_payloads.append((duplicate, "duplicate"))
        empty_expected = json.loads(json.dumps(self.payload))
        empty_expected["cases"][0]["expected_source_ids"] = []
        invalid_payloads.append((empty_expected, "expected_source_ids"))
        unknown = json.loads(json.dumps(self.payload))
        unknown["cases"][0]["notes"] = "not in schema"
        invalid_payloads.append((unknown, "schema"))

        for payload, message in invalid_payloads:
            with self.subTest(message=message):
                with self.assertRaisesRegex(ValueError, message):
                    load_evaluation_cases(self._write(payload))

    def test_evaluates_hits_and_misses_without_dropping_ranked_evidence(self) -> None:
        cases = load_evaluation_cases(self._write())
        responses = {
            cases[0].query: [
                RetrievalHit(make_chunk("CHK_1", "OTHER", "Generic advice"), 0.91),
                RetrievalHit(make_chunk("CHK_2", "EDEKA_CASE", "Dynamic pricing"), 0.82),
            ],
            cases[1].query: [
                RetrievalHit(make_chunk("CHK_3", "OTHER", "Unrelated result"), 0.73),
            ],
        }

        result = evaluate_retrieval(cases, FixtureRetrievalTool(responses), limit=2)

        self.assertEqual(result.case_count, 2)
        self.assertEqual(result.hit_count, 1)
        self.assertEqual(result.cases[0].first_relevant_rank, 2)
        self.assertIsNone(result.cases[1].first_relevant_rank)
        self.assertEqual(
            [hit.chunk.chunk_id for hit in result.cases[0].hits], ["CHK_1", "CHK_2"]
        )

    def test_report_records_exact_queries_ranked_citations_and_summary(self) -> None:
        cases = load_evaluation_cases(self._write())
        responses = {
            cases[0].query: [
                RetrievalHit(make_chunk("CHK_2", "EDEKA_CASE", "Dynamic pricing"), 0.82),
            ],
            cases[1].query: [
                RetrievalHit(make_chunk("CHK_3", "OTHER", "Unrelated result"), 0.73),
            ],
        }
        result = evaluate_retrieval(cases, FixtureRetrievalTool(responses), limit=1)
        report = self.root / "report.md"

        write_evaluation_report(
            result,
            report,
            metadata={"embedding": "bge-m3", "model": "BAAI/bge-m3"},
        )

        content = report.read_text(encoding="utf-8")
        self.assertIn("Hit@1: **1/2 (50.0%)**", content)
        self.assertIn("Giảm giá thực phẩm gần hết hạn như thế nào?", content)
        self.assertIn("rank 1 · score 0.8200", content)
        self.assertIn("https://example.org/edeka_case", content)
        self.assertIn("Result: MISS", content)
        self.assertIn("Embedding: `bge-m3`", content)


if __name__ == "__main__":
    unittest.main()
