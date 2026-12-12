import contextlib
import io
import json
import sys
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch


PROJECT_ROOT = Path(__file__).resolve().parents[1]
FIXTURES = PROJECT_ROOT / "tests" / "fixtures" / "knowledge"
sys.path.insert(0, str(PROJECT_ROOT / "src"))

from retail_ai.cli import main
from retail_ai.generation_models import GeneratedAnswerDraft, GenerationUsage
from retail_ai.retrieval import load_knowledge_chunks


class FakeHttpResponse:
    def __init__(self, content: bytes) -> None:
        self.content = content

    def __enter__(self):
        return self

    def __exit__(self, exc_type, exc, traceback):
        return False

    def read(self, _maximum: int) -> bytes:
        return self.content


class MarketingCliIntegrationTests(unittest.TestCase):
    def setUp(self) -> None:
        temporary = tempfile.TemporaryDirectory()
        self.addCleanup(temporary.cleanup)
        self.root = Path(temporary.name)
        self.knowledge = self.root / "knowledge"
        self.registry = self.root / "sources.json"
        self.registry.write_text(json.dumps({
            "schema_version": 1,
            "allowed_hosts": ["example.org"],
            "sources": [{
                "source_id": "CASE_001",
                "title": "Reviewed convenience campaign",
                "publisher": "Example Retailer",
                "url": "https://example.org/case.html",
                "format": "html",
                "language": "vi",
                "source_type": "RETAILER_CASE",
                "published_at": "2025-01-02",
            }],
        }), encoding="utf-8")

    def _build_fixture_knowledge(self) -> str:
        html = (FIXTURES / "retailer_case.html").read_bytes()
        output = io.StringIO()
        with patch("retail_ai.knowledge_ingestion.urlopen", return_value=FakeHttpResponse(html)):
            with contextlib.redirect_stdout(output):
                result = main([
                    "knowledge-build",
                    "--sources", str(self.registry),
                    "--output", str(self.knowledge),
                    "--embedding", "hash",
                ])
        self.assertEqual(result, 0)
        return output.getvalue()

    def test_knowledge_build_crawls_allowlist_and_query_returns_citation(self) -> None:
        build_output = self._build_fixture_knowledge()

        self.assertIn("Crawled 1 reviewed sources", build_output)
        self.assertTrue((self.knowledge / "raw" / "CASE_001.html").is_file())
        self.assertTrue((self.knowledge / "chunks.jsonl").is_file())
        self.assertTrue((self.knowledge / "index.json").is_file())

        query_output = io.StringIO()
        with contextlib.redirect_stdout(query_output):
            result = main([
                "knowledge-query",
                "--knowledge", str(self.knowledge),
                "--query", "combo tiết kiệm cửa hàng tiện lợi",
                "--limit", "2",
                "--embedding", "hash",
            ])
        self.assertEqual(result, 0)
        rendered = query_output.getvalue()
        self.assertIn("https://example.org/case.html", rendered)
        self.assertIn("CHK_", rendered)

    def test_retrieval_eval_writes_exact_query_results_and_hit_summary(self) -> None:
        self._build_fixture_knowledge()
        queries = self.root / "queries.json"
        queries.write_text(json.dumps({
            "schema_version": 1,
            "cases": [{
                "case_id": "VI_COMBO",
                "language": "vi",
                "query": "combo tiết kiệm cửa hàng tiện lợi",
                "expected_source_ids": ["CASE_001"],
            }],
        }), encoding="utf-8")
        report = self.root / "evaluation.md"
        output = io.StringIO()

        with contextlib.redirect_stdout(output):
            result = main([
                "retrieval-eval",
                "--queries", str(queries),
                "--knowledge", str(self.knowledge),
                "--embedding", "hash",
                "--limit", "2",
                "--report", str(report),
            ])

        self.assertEqual(result, 0)
        self.assertIn("Hit@2: 1/1", output.getvalue())
        content = report.read_text(encoding="utf-8")
        self.assertIn("combo tiết kiệm cửa hàng tiện lợi", content)
        self.assertIn("https://example.org/case.html", content)
        self.assertIn("Result: HIT", content)

    def test_offline_marketing_demo_uses_same_services_and_stays_pending(self) -> None:
        self._build_fixture_knowledge()
        generated = self.root / "generated"
        with contextlib.redirect_stdout(io.StringIO()):
            main([
                "generate",
                "--config", str(PROJECT_ROOT / "config" / "settings.json"),
                "--product-pool", str(PROJECT_ROOT / "config" / "product_pool.json"),
                "--category-economics", str(PROJECT_ROOT / "config" / "category_economics.json"),
                "--output", str(generated),
            ])
        report = self.root / "demo-report.md"
        output = io.StringIO()
        with contextlib.redirect_stdout(output):
            result = main([
                "marketing-demo",
                "--input", str(generated),
                "--expiry-policy", str(PROJECT_ROOT / "config" / "expiry_policy.json"),
                "--marketing-policy", str(PROJECT_ROOT / "config" / "marketing_policy.json"),
                "--knowledge", str(self.knowledge),
                "--embedding", "hash",
                "--planner", "deterministic",
                "--report", str(report),
            ])

        self.assertEqual(result, 0)
        rendered = output.getvalue()
        self.assertIn("PENDING_APPROVAL", rendered)
        self.assertIn("Discount evidence:", rendered)
        self.assertIn("Citation: https://example.org/case.html", rendered)
        self.assertNotIn("EXECUTED", rendered)
        report_text = report.read_text(encoding="utf-8")
        self.assertIn("PENDING_APPROVAL", report_text)
        self.assertIn("SYNTHETIC", report_text)
        self.assertIn("https://example.org/case.html", report_text)

    def test_rag_answer_uses_shared_retrieval_and_writes_trusted_plain_text_report(self) -> None:
        self._build_fixture_knowledge()
        chunk = load_knowledge_chunks(self.knowledge / "chunks.jsonl")[0]

        class FixtureProvider:
            def __init__(self):
                self.requests = []

            def generate(self, request):
                self.requests.append(request)
                return GeneratedAnswerDraft(
                    answer=f"Có thể dùng combo tiết kiệm [{request.chunks[0].chunk_id}].",
                    cited_chunk_ids=(request.chunks[0].chunk_id,),
                    model="fixture-qwen",
                    usage=GenerationUsage(80, 12, 92),
                )

        report = self.root / "answer.txt"
        output = io.StringIO()
        provider = FixtureProvider()
        with patch("retail_ai.cli._generation_provider", return_value=provider):
            with contextlib.redirect_stdout(output):
                result = main([
                    "rag-answer",
                    "--knowledge", str(self.knowledge),
                    "--embedding", "hash",
                    "--query", "Có campaign combo nào phù hợp?",
                    "--language", "vi",
                    "--limit", "2",
                    "--base-url", "http://127.0.0.1:8080",
                    "--model-label", "fixture-qwen",
                    "--report", str(report),
                ])

        self.assertEqual(result, 0)
        rendered = output.getvalue()
        self.assertIn("Có thể dùng combo tiết kiệm", rendered)
        self.assertIn(chunk.source_url, rendered)
        self.assertIn(provider.requests[0].chunks[0].chunk_id, rendered)
        report_text = report.read_text(encoding="utf-8")
        self.assertIn("CÂU HỎI", report_text)
        self.assertIn("Có campaign combo nào phù hợp?", report_text)
        self.assertIn("CÂU TRẢ LỜI", report_text)
        self.assertIn("fixture-qwen", report_text)
        self.assertIn("92", report_text)

    def test_generation_eval_records_exact_model_answers_in_plain_text(self) -> None:
        self._build_fixture_knowledge()
        queries = self.root / "generation-queries.json"
        queries.write_text(json.dumps({
            "schema_version": 1,
            "cases": [{
                "case_id": "VI_COMBO",
                "language": "vi",
                "query": "Có campaign combo nào phù hợp?",
                "expected_source_ids": ["CASE_001"],
            }],
        }), encoding="utf-8")

        class FixtureProvider:
            def generate(self, request):
                chunk_id = request.chunks[0].chunk_id
                return GeneratedAnswerDraft(
                    answer=f"Model đề xuất combo dựa trên case [{chunk_id}].",
                    cited_chunk_ids=(chunk_id,),
                    model="fixture-qwen",
                    usage=GenerationUsage(90, 15, 105),
                )

        report = self.root / "generation-benchmark.txt"
        output = io.StringIO()
        with patch("retail_ai.cli._generation_provider", return_value=FixtureProvider()):
            with contextlib.redirect_stdout(output):
                result = main([
                    "generation-eval",
                    "--queries", str(queries),
                    "--knowledge", str(self.knowledge),
                    "--embedding", "hash",
                    "--limit", "2",
                    "--base-url", "http://127.0.0.1:8080",
                    "--model-label", "fixture-qwen",
                    "--hardware", "fixture-gpu",
                    "--runtime-label", "fixture-runtime",
                    "--report", str(report),
                ])

        self.assertEqual(result, 0)
        self.assertIn("Expected-source citation: 1/1", output.getvalue())
        content = report.read_text(encoding="utf-8")
        self.assertIn("Có campaign combo nào phù hợp?", content)
        self.assertIn("Model đề xuất combo dựa trên case", content)
        self.assertIn("fixture-qwen", content)
        self.assertIn("fixture-gpu", content)
        self.assertIn("fixture-runtime", content)

    def test_failed_embedding_does_not_replace_previous_complete_build(self) -> None:
        self._build_fixture_knowledge()
        before = {
            path.relative_to(self.knowledge): path.read_bytes()
            for path in self.knowledge.rglob("*") if path.is_file()
        }

        class FailingEmbedding:
            def embed(self, _texts):
                raise RuntimeError("fixture embedding failed")

        with patch("retail_ai.cli._embedding_provider", return_value=FailingEmbedding()):
            with patch(
                "retail_ai.knowledge_ingestion.urlopen",
                return_value=FakeHttpResponse((FIXTURES / "retailer_case.html").read_bytes()),
            ):
                with self.assertRaisesRegex(RuntimeError, "fixture embedding failed"):
                    main([
                        "knowledge-build",
                        "--sources", str(self.registry),
                        "--output", str(self.knowledge),
                        "--embedding", "bge-m3",
                    ])

        after = {
            path.relative_to(self.knowledge): path.read_bytes()
            for path in self.knowledge.rglob("*") if path.is_file()
        }
        self.assertEqual(after, before)


if __name__ == "__main__":
    unittest.main()
