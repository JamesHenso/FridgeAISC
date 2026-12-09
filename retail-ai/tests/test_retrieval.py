import json
import sys
import tempfile
import unittest
from pathlib import Path


PROJECT_ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(PROJECT_ROOT / "src"))

from retail_ai.knowledge_models import KnowledgeChunk
from retail_ai.retrieval import (
    BgeM3EmbeddingProvider,
    FaissVectorIndex,
    InMemoryVectorIndex,
    MarketingRetrievalTool,
    load_knowledge_chunks,
)


def chunk(chunk_id: str, text: str, *, source_id: str = "SOURCE_1") -> KnowledgeChunk:
    return KnowledgeChunk(
        chunk_id=chunk_id,
        source_id=source_id,
        source_title=f"Title {source_id}",
        publisher="Reviewed publisher",
        source_url=f"https://example.org/{source_id.lower()}",
        source_type="GUIDANCE",
        language="en",
        published_at="2025-01-01",
        retrieved_at="2026-12-10T09:00:00+07:00",
        content_sha256="a" * 64,
        heading="Near-expiry strategy",
        text=text,
    )


class FixtureEmbeddingProvider:
    def __init__(self, vectors: dict[str, list[float]]) -> None:
        self.vectors = vectors
        self.calls: list[tuple[str, ...]] = []

    def embed(self, texts) -> list[list[float]]:
        values = tuple(texts)
        self.calls.append(values)
        return [self.vectors[value] for value in values]


class RetrievalTests(unittest.TestCase):
    def setUp(self) -> None:
        self.chunks = (
            chunk("CHK_A", "Bundle a ready meal with a drink."),
            chunk("CHK_B", "Apply a small markdown near expiry.", source_id="SOURCE_2"),
            chunk("CHK_C", "Reward loyalty members with bonus points.", source_id="SOURCE_3"),
        )
        self.provider = FixtureEmbeddingProvider({
            self.chunks[0].text: [3.0, 4.0, 0.0],
            self.chunks[1].text: [0.0, 5.0, 0.0],
            self.chunks[2].text: [0.0, 0.0, 2.0],
            "food waste discount": [0.0, 10.0, 0.0],
            "tie": [1.0, 0.0, 0.0],
        })

    def test_indexes_normalized_vectors_and_returns_ranked_provenance(self) -> None:
        tool = MarketingRetrievalTool(self.provider, InMemoryVectorIndex())
        tool.index(self.chunks)

        hits = tool.search("food waste discount", limit=2)

        self.assertEqual([hit.chunk.chunk_id for hit in hits], ["CHK_B", "CHK_A"])
        self.assertAlmostEqual(hits[0].score, 1.0)
        self.assertAlmostEqual(hits[1].score, 0.8)
        self.assertEqual(hits[0].chunk.source_url, "https://example.org/source_2")
        self.assertEqual(self.provider.calls[0], tuple(item.text for item in self.chunks))

    def test_ties_are_deterministic_by_chunk_id(self) -> None:
        tied = (
            chunk("CHK_Z", "z text"),
            chunk("CHK_A", "a text"),
        )
        provider = FixtureEmbeddingProvider({
            "z text": [1.0, 0.0],
            "a text": [2.0, 0.0],
            "tie": [4.0, 0.0],
        })
        tool = MarketingRetrievalTool(provider, InMemoryVectorIndex())
        tool.index(tied)

        self.assertEqual(
            [hit.chunk.chunk_id for hit in tool.search("tie", limit=2)],
            ["CHK_A", "CHK_Z"],
        )

    def test_in_memory_snapshot_round_trips_all_chunk_metadata(self) -> None:
        temporary = tempfile.TemporaryDirectory()
        self.addCleanup(temporary.cleanup)
        snapshot = Path(temporary.name) / "index.json"
        index = InMemoryVectorIndex()
        index.build(self.chunks, [[1.0, 0.0], [0.0, 1.0], [0.5, 0.5]])

        index.save(snapshot)
        restored = InMemoryVectorIndex.load(snapshot)
        hits = restored.search([0.0, 1.0], limit=1)

        self.assertEqual(hits[0].chunk, self.chunks[1])
        payload = json.loads(snapshot.read_text(encoding="utf-8"))
        self.assertEqual(payload[1]["chunk"]["publisher"], "Reviewed publisher")

    def test_rejects_empty_index_zero_vectors_and_invalid_query_limits(self) -> None:
        tool = MarketingRetrievalTool(self.provider, InMemoryVectorIndex(), maximum_limit=5)
        with self.assertRaisesRegex(ValueError, "index is empty"):
            tool.search("discount", limit=1)
        with self.assertRaisesRegex(ValueError, "non-empty"):
            tool.index(())
        with self.assertRaisesRegex(ValueError, "non-zero"):
            InMemoryVectorIndex().build((self.chunks[0],), [[0.0, 0.0]])

        tool.index(self.chunks)
        for query, limit, message in [
            ("  ", 1, "query"),
            ("discount", 0, "limit"),
            ("discount", 6, "maximum"),
        ]:
            with self.subTest(query=query, limit=limit):
                with self.assertRaisesRegex(ValueError, message):
                    tool.search(query, limit=limit)

    def test_loads_chunks_jsonl_and_rejects_duplicate_ids(self) -> None:
        temporary = tempfile.TemporaryDirectory()
        self.addCleanup(temporary.cleanup)
        path = Path(temporary.name) / "chunks.jsonl"
        row = self.chunks[0].__dict__
        path.write_text(json.dumps(row) + "\n", encoding="utf-8")
        self.assertEqual(load_knowledge_chunks(path), (self.chunks[0],))

        path.write_text(json.dumps(row) + "\n" + json.dumps(row) + "\n", encoding="utf-8")
        with self.assertRaisesRegex(ValueError, "duplicate chunk_id"):
            load_knowledge_chunks(path)

    def test_production_adapters_are_lazy_and_validate_configuration(self) -> None:
        embedding = BgeM3EmbeddingProvider("BAAI/bge-m3", use_fp16=False)
        index = FaissVectorIndex()

        self.assertEqual(embedding.model_name, "BAAI/bge-m3")
        self.assertFalse(index.is_built)
        with self.assertRaisesRegex(ValueError, "dimension"):
            index.build((self.chunks[0],), [[]])


if __name__ == "__main__":
    unittest.main()
