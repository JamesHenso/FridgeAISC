import hashlib
import json
import sys
import tempfile
import unittest
from pathlib import Path
from urllib.error import HTTPError


PROJECT_ROOT = Path(__file__).resolve().parents[1]
FIXTURES = PROJECT_ROOT / "tests" / "fixtures" / "knowledge"
sys.path.insert(0, str(PROJECT_ROOT / "src"))

from retail_ai.knowledge_ingestion import (
    CuratedKnowledgeIngestor,
    FetchedResource,
    HtmlKnowledgeParser,
    PdfKnowledgeParser,
    HttpsKnowledgeFetcher,
)
from retail_ai.knowledge_registry import load_source_registry


def source_payload() -> dict:
    return {
        "schema_version": 1,
        "allowed_hosts": ["example.org"],
        "sources": [
            {
                "source_id": "GUIDE_001",
                "title": "Retail markdown guide",
                "publisher": "Example Institute",
                "url": "https://example.org/guide.pdf",
                "format": "pdf",
                "language": "en",
                "source_type": "GUIDANCE",
                "published_at": "2024-01-02",
            },
            {
                "source_id": "CASE_001",
                "title": "Convenience-store combo case",
                "publisher": "Example Retailer",
                "url": "https://example.org/case.html",
                "format": "html",
                "language": "vi",
                "source_type": "RETAILER_CASE",
                "published_at": None,
            },
        ],
    }


class FixtureFetcher:
    def __init__(self, resources: dict[str, bytes], *, fail_on: str | None = None) -> None:
        self.resources = resources
        self.fail_on = fail_on

    def fetch(self, source) -> FetchedResource:
        if source.source_id == self.fail_on:
            raise ValueError("fixture fetch failed")
        return FetchedResource(
            content=self.resources[source.source_id],
            retrieved_at="2026-12-10T09:00:00+07:00",
        )


class KnowledgeRegistryTests(unittest.TestCase):
    def _write_registry(self, payload: dict) -> Path:
        temporary = tempfile.TemporaryDirectory()
        self.addCleanup(temporary.cleanup)
        path = Path(temporary.name) / "sources.json"
        path.write_text(json.dumps(payload), encoding="utf-8")
        return path

    def test_loads_reviewed_https_sources_with_provenance(self) -> None:
        payload = source_payload()
        payload["sources"][1]["include_headings"] = ["Combo tiết kiệm"]
        sources = load_source_registry(self._write_registry(payload))

        self.assertEqual([source.source_id for source in sources], ["CASE_001", "GUIDE_001"])
        self.assertEqual(sources[0].publisher, "Example Retailer")
        self.assertEqual(sources[0].include_headings, ("Combo tiết kiệm",))
        self.assertEqual(sources[1].published_at, "2024-01-02")

    def test_rejects_duplicate_ids_non_https_and_unreviewed_hosts(self) -> None:
        duplicate = source_payload()
        duplicate["sources"][1]["source_id"] = "GUIDE_001"
        with self.assertRaisesRegex(ValueError, "duplicate source_id"):
            load_source_registry(self._write_registry(duplicate))

        insecure = source_payload()
        insecure["sources"][0]["url"] = "http://example.org/guide.pdf"
        with self.assertRaisesRegex(ValueError, "HTTPS"):
            load_source_registry(self._write_registry(insecure))

        unreviewed = source_payload()
        unreviewed["sources"][0]["url"] = "https://other.example/guide.pdf"
        with self.assertRaisesRegex(ValueError, "allowlist"):
            load_source_registry(self._write_registry(unreviewed))

    def test_rejects_source_id_that_is_not_filesystem_safe(self) -> None:
        for unsafe in ("../escape", "/tmp/escape", "CASE 001", "case-001"):
            payload = source_payload()
            payload["sources"][0]["source_id"] = unsafe
            with self.subTest(source_id=unsafe):
                with self.assertRaisesRegex(ValueError, "source_id"):
                    load_source_registry(self._write_registry(payload))

    def test_rejects_invalid_reviewed_heading_filter(self) -> None:
        for headings in ("not-an-array", [""], ["Case", "case"]):
            payload = source_payload()
            payload["sources"][1]["include_headings"] = headings
            with self.subTest(headings=headings):
                with self.assertRaisesRegex(ValueError, "include_headings"):
                    load_source_registry(self._write_registry(payload))

    def test_committed_circlek_source_has_reviewed_content_boundaries(self) -> None:
        sources = load_source_registry(PROJECT_ROOT / "config" / "marketing_sources.json")
        circlek = next(source for source in sources if source.source_id == "CIRCLEK_CK_CLUB")

        self.assertEqual(
            circlek.include_headings,
            ("GIỚI THIỆU", "ƯU ĐÃI CHO THÀNH VIÊN"),
        )


class KnowledgeIngestionTests(unittest.TestCase):
    def setUp(self) -> None:
        temporary = tempfile.TemporaryDirectory()
        self.addCleanup(temporary.cleanup)
        self.root = Path(temporary.name)
        registry = self.root / "sources.json"
        registry.write_text(json.dumps(source_payload()), encoding="utf-8")
        self.sources = load_source_registry(registry)
        self.resources = {
            "CASE_001": (FIXTURES / "retailer_case.html").read_bytes(),
            "GUIDE_001": b"fake-pdf-fixture",
        }
        pdf_text = (FIXTURES / "guidance.pdf.txt").read_text(encoding="utf-8")
        self.parsers = {
            "html": HtmlKnowledgeParser(),
            "pdf": PdfKnowledgeParser(extractor=lambda _content: pdf_text),
        }

    def _ingestor(self, *, fail_on: str | None = None) -> CuratedKnowledgeIngestor:
        return CuratedKnowledgeIngestor(
            FixtureFetcher(self.resources, fail_on=fail_on),
            self.parsers,
            max_chunk_characters=240,
        )

    def test_builds_stable_chunks_with_source_provenance_and_no_page_chrome(self) -> None:
        output = self.root / "knowledge"

        manifest = self._ingestor().build(self.sources, output)

        rows = [json.loads(line) for line in (output / "chunks.jsonl").read_text().splitlines()]
        self.assertEqual(manifest.source_count, 2)
        self.assertEqual(manifest.chunk_count, len(rows))
        self.assertGreaterEqual(len(rows), 4)
        self.assertEqual({row["source_id"] for row in rows}, {"CASE_001", "GUIDE_001"})
        self.assertTrue(all(row["source_url"].startswith("https://") for row in rows))
        self.assertTrue(all(row["content_sha256"] for row in rows))
        self.assertTrue(all(row["retrieved_at"] == "2026-12-10T09:00:00+07:00" for row in rows))
        combined = " ".join(row["text"] for row in rows)
        self.assertIn("Combo tiết kiệm", combined)
        self.assertIn("Dynamic Pricing and Markdowns", combined)
        self.assertNotIn("Menu không phải nội dung", combined)
        self.assertNotIn("Thông tin bản quyền", combined)

    def test_reviewed_heading_filter_excludes_unrelated_article_sections(self) -> None:
        payload = source_payload()
        payload["sources"] = [payload["sources"][1]]
        payload["sources"][0]["include_headings"] = ["Combo tiết kiệm"]
        registry = self.root / "filtered-sources.json"
        registry.write_text(json.dumps(payload), encoding="utf-8")
        sources = load_source_registry(registry)
        output = self.root / "filtered-knowledge"

        self._ingestor().build(sources, output)

        rows = [json.loads(line) for line in (output / "chunks.jsonl").read_text().splitlines()]
        self.assertTrue(rows)
        self.assertEqual({row["heading"] for row in rows}, {"Combo tiết kiệm"})
        self.assertNotIn("Chiến dịch không liên quan", " ".join(row["text"] for row in rows))

    def test_circlek_live_derived_fixture_excludes_page_chrome(self) -> None:
        sources = load_source_registry(PROJECT_ROOT / "config" / "marketing_sources.json")
        circlek = next(source for source in sources if source.source_id == "CIRCLEK_CK_CLUB")
        fetcher = FixtureFetcher({
            "CIRCLEK_CK_CLUB": (FIXTURES / "circlek_ck_club.html").read_bytes(),
        })
        ingestor = CuratedKnowledgeIngestor(
            fetcher,
            {"html": HtmlKnowledgeParser()},
            max_chunk_characters=240,
        )
        output = self.root / "circlek-knowledge"

        ingestor.build((circlek,), output)

        rows = [json.loads(line) for line in (output / "chunks.jsonl").read_text().splitlines()]
        combined = " ".join(row["text"] for row in rows)
        self.assertEqual(
            {row["heading"] for row in rows},
            {"GIỚI THIỆU", "ƯU ĐÃI CHO THÀNH VIÊN"},
        )
        for chrome in ("Homepage", "Liên Hệ", "Hóa Đơn Đỏ", "tuyển dụng", "điều khoản"):
            self.assertNotIn(chrome, combined)

    def test_repeat_build_is_byte_identical_and_chunk_ids_do_not_collide(self) -> None:
        output = self.root / "knowledge"
        self._ingestor().build(self.sources, output)
        first = {
            path.name: hashlib.sha256(path.read_bytes()).hexdigest()
            for path in output.iterdir() if path.is_file()
        }

        self._ingestor().build(self.sources, output)

        second = {
            path.name: hashlib.sha256(path.read_bytes()).hexdigest()
            for path in output.iterdir() if path.is_file()
        }
        rows = [json.loads(line) for line in (output / "chunks.jsonl").read_text().splitlines()]
        self.assertEqual(first, second)
        self.assertEqual(len({row["chunk_id"] for row in rows}), len(rows))

    def test_failed_fetch_does_not_replace_existing_build(self) -> None:
        output = self.root / "knowledge"
        output.mkdir()
        sentinel = output / "keep.txt"
        sentinel.write_text("valid previous build\n", encoding="utf-8")

        with self.assertRaisesRegex(ValueError, "fixture fetch failed"):
            self._ingestor(fail_on="GUIDE_001").build(self.sources, output)

        self.assertEqual(sentinel.read_text(encoding="utf-8"), "valid previous build\n")
        self.assertEqual({path.name for path in output.iterdir()}, {"keep.txt"})


class HttpsKnowledgeFetcherTests(unittest.TestCase):
    def test_rejects_redirect_to_unreviewed_host(self) -> None:
        source = load_source_registry(self._registry())[0]

        class RedirectedResponse:
            def __enter__(self):
                return self

            def __exit__(self, exc_type, exc, traceback):
                return False

            def geturl(self):
                return "https://unreviewed.example/capture"

            def read(self, _maximum):
                return b"<main><p>unexpected content</p></main>"

        fetcher = HttpsKnowledgeFetcher(open_url=lambda *_args, **_kwargs: RedirectedResponse())
        with self.assertRaisesRegex(ValueError, "redirected to unreviewed host"):
            fetcher.fetch(source)

    def test_rejects_same_host_redirect_to_homepage(self) -> None:
        source = load_source_registry(self._registry())[0]

        class HomepageResponse:
            def __enter__(self):
                return self

            def __exit__(self, exc_type, exc, traceback):
                return False

            def geturl(self):
                return "https://example.org/"

            def read(self, _maximum):
                return b"<main><p>homepage</p></main>"

        fetcher = HttpsKnowledgeFetcher(open_url=lambda *_args, **_kwargs: HomepageResponse())
        with self.assertRaisesRegex(ValueError, "redirected away from reviewed path"):
            fetcher.fetch(source)

    def test_html_parser_prefers_main_content_over_div_based_page_chrome(self) -> None:
        content = b"""
        <html><body>
          <div><p>Homepage</p><p>My Favourites</p><p>Contact</p></div>
          <main><h1>Markdown case</h1><p>Near-expiry items received a visible discount.</p></main>
          <div><p>Terms and conditions</p></div>
        </body></html>
        """

        sections = HtmlKnowledgeParser().parse(content)
        combined = " ".join(section.text for section in sections)

        self.assertIn("Near-expiry items", combined)
        self.assertNotIn("Homepage", combined)
        self.assertNotIn("My Favourites", combined)
        self.assertNotIn("Terms and conditions", combined)

    def test_retries_throttled_source_and_reports_source_id_after_exhaustion(self) -> None:
        source = load_source_registry(self._registry())[0]
        attempts = []
        sleeps = []

        def always_throttled(request, timeout):
            attempts.append((request.full_url, timeout))
            raise HTTPError(request.full_url, 429, "Too Many Requests", {}, None)

        fetcher = HttpsKnowledgeFetcher(
            retry_attempts=3,
            retry_backoff_seconds=0.25,
            open_url=always_throttled,
            sleep=sleeps.append,
        )

        with self.assertRaisesRegex(ValueError, "CASE_001.*HTTP 429"):
            fetcher.fetch(source)
        self.assertEqual(len(attempts), 3)
        self.assertEqual(sleeps, [0.25, 0.5])

    def test_does_not_retry_permanent_client_error(self) -> None:
        source = load_source_registry(self._registry())[0]
        attempts = []

        def missing(request, timeout):
            attempts.append(request.full_url)
            raise HTTPError(request.full_url, 404, "Not Found", {}, None)

        fetcher = HttpsKnowledgeFetcher(
            retry_attempts=3,
            open_url=missing,
            sleep=lambda _seconds: None,
        )
        with self.assertRaisesRegex(ValueError, "CASE_001.*HTTP 404"):
            fetcher.fetch(source)
        self.assertEqual(len(attempts), 1)

    def _registry(self) -> Path:
        temporary = tempfile.TemporaryDirectory()
        self.addCleanup(temporary.cleanup)
        path = Path(temporary.name) / "sources.json"
        payload = source_payload()
        payload["sources"] = [payload["sources"][1]]
        path.write_text(json.dumps(payload), encoding="utf-8")
        return path


if __name__ == "__main__":
    unittest.main()
