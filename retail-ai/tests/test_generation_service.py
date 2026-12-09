import sys
import unittest
from pathlib import Path


PROJECT_ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(PROJECT_ROOT / "src"))

from retail_ai.generation_models import GeneratedAnswerDraft, GenerationUsage
from retail_ai.generation_service import GroundedAnswerService
from retail_ai.knowledge_models import KnowledgeChunk
from retail_ai.retrieval import RetrievalHit


def make_chunk(chunk_id: str, source_id: str, url: str) -> KnowledgeChunk:
    return KnowledgeChunk(
        chunk_id=chunk_id,
        source_id=source_id,
        source_title=f"Title {source_id}",
        publisher=f"Publisher {source_id}",
        source_url=url,
        source_type="GUIDANCE",
        language="en",
        published_at=None,
        retrieved_at="2026-12-10T09:00:00+07:00",
        content_sha256="b" * 64,
        heading="Reviewed heading",
        text=f"Reviewed evidence from {source_id}.",
    )


class FixtureRetrieval:
    def __init__(self, hits) -> None:
        self.hits = tuple(hits)
        self.calls = []

    def search(self, query: str, limit: int):
        self.calls.append((query, limit))
        return self.hits[:limit]


class FixtureProvider:
    def __init__(self, draft: GeneratedAnswerDraft) -> None:
        self.draft = draft
        self.requests = []

    def generate(self, request):
        self.requests.append(request)
        return self.draft


def draft(*chunk_ids: str) -> GeneratedAnswerDraft:
    markers = " ".join(f"[{item}]" for item in chunk_ids)
    return GeneratedAnswerDraft(
        answer=f"Câu trả lời có căn cứ {markers}",
        cited_chunk_ids=tuple(chunk_ids),
        model="Qwen3-4B-Q5_K_M",
        usage=GenerationUsage(100, 20, 120),
    )


class GroundedAnswerServiceTests(unittest.TestCase):
    def test_preserves_rank_and_score_and_reconstructs_trusted_citations(self) -> None:
        first = make_chunk("CHK_FIRST", "SOURCE_FIRST", "https://example.org/first")
        second = make_chunk("CHK_SECOND", "SOURCE_SECOND", "https://example.org/second")
        retrieval = FixtureRetrieval([
            RetrievalHit(first, 0.91),
            RetrievalHit(second, 0.82),
        ])
        provider = FixtureProvider(draft("CHK_SECOND"))
        service = GroundedAnswerService(retrieval, provider)

        result = service.answer("Câu hỏi marketing", "vi", limit=2)

        self.assertEqual(retrieval.calls, [("Câu hỏi marketing", 2)])
        self.assertEqual(provider.requests[0].query, "Câu hỏi marketing")
        self.assertEqual(provider.requests[0].language, "vi")
        self.assertEqual(
            [item.chunk_id for item in provider.requests[0].chunks],
            ["CHK_FIRST", "CHK_SECOND"],
        )
        self.assertEqual([item.rank for item in result.evidence], [1, 2])
        self.assertEqual([item.score for item in result.evidence], [0.91, 0.82])
        self.assertEqual(result.citations[0].chunk_id, "CHK_SECOND")
        self.assertEqual(result.citations[0].source_url, "https://example.org/second")
        self.assertEqual(result.citations[0].publisher, "Publisher SOURCE_SECOND")
        self.assertEqual(result.usage.total_tokens, 120)

    def test_rejects_no_hits_before_generation(self) -> None:
        provider = FixtureProvider(draft("CHK_UNUSED"))
        service = GroundedAnswerService(FixtureRetrieval([]), provider)

        with self.assertRaisesRegex(ValueError, "no evidence"):
            service.answer("question", "en", limit=3)

        self.assertEqual(provider.requests, [])

    def test_does_not_trust_provider_citation_outside_retrieval(self) -> None:
        evidence = make_chunk("CHK_ALLOWED", "SOURCE", "https://example.org/source")
        service = GroundedAnswerService(
            FixtureRetrieval([RetrievalHit(evidence, 0.9)]),
            FixtureProvider(draft("CHK_INVENTED")),
        )

        with self.assertRaisesRegex(ValueError, "outside retrieved evidence"):
            service.answer("question", "en", limit=1)

    def test_rejects_invalid_query_language_and_limit_before_retrieval(self) -> None:
        retrieval = FixtureRetrieval([])
        service = GroundedAnswerService(retrieval, FixtureProvider(draft("CHK_UNUSED")))
        for query, language, limit in [("", "vi", 3), ("question", "", 3), ("question", "vi", 0)]:
            with self.subTest(query=query, language=language, limit=limit):
                with self.assertRaises(ValueError):
                    service.answer(query, language, limit=limit)
        self.assertEqual(retrieval.calls, [])


if __name__ == "__main__":
    unittest.main()
