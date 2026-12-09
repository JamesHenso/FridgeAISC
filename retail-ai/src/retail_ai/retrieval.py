"""Multilingual embedding and vector-index adapters for curated marketing knowledge."""

from __future__ import annotations

import json
import hashlib
import math
import re
from dataclasses import asdict
from pathlib import Path
from typing import Any, Protocol, Sequence

from .knowledge_models import KnowledgeChunk


class EmbeddingProvider(Protocol):
    """Converts text into dense vectors without exposing a model implementation."""

    def embed(self, texts: Sequence[str]) -> list[list[float]]: ...


class VectorIndex(Protocol):
    """Stores normalized chunk vectors and returns their nearest neighbours."""

    @property
    def is_built(self) -> bool: ...

    def build(
        self,
        chunks: Sequence[KnowledgeChunk],
        embeddings: Sequence[Sequence[float]],
    ) -> None: ...

    def search(self, query_embedding: Sequence[float], limit: int) -> list[RetrievalHit]: ...


class RetrievalHit:
    """A cited knowledge chunk and its cosine-similarity score."""

    __slots__ = ("chunk", "score")

    def __init__(self, chunk: KnowledgeChunk, score: float) -> None:
        self.chunk = chunk
        self.score = score

    def __repr__(self) -> str:
        return f"RetrievalHit(chunk={self.chunk.chunk_id!r}, score={self.score!r})"


def _normalized(vector: Sequence[float], *, expected_dimension: int | None = None) -> list[float]:
    values = [float(value) for value in vector]
    if not values:
        raise ValueError("embedding dimension must be positive")
    if expected_dimension is not None and len(values) != expected_dimension:
        raise ValueError(
            f"embedding dimension mismatch: expected {expected_dimension}, got {len(values)}"
        )
    if not all(math.isfinite(value) for value in values):
        raise ValueError("embedding values must be finite")
    magnitude = math.sqrt(sum(value * value for value in values))
    if magnitude == 0:
        raise ValueError("embedding must be non-zero")
    return [value / magnitude for value in values]


class InMemoryVectorIndex:
    """Dependency-free exact index used by tests and small offline corpora."""

    def __init__(self) -> None:
        self._records: list[tuple[KnowledgeChunk, list[float]]] = []
        self._dimension: int | None = None

    @property
    def is_built(self) -> bool:
        return bool(self._records)

    def build(
        self,
        chunks: Sequence[KnowledgeChunk],
        embeddings: Sequence[Sequence[float]],
    ) -> None:
        if not chunks:
            raise ValueError("at least one chunk is required")
        if len(chunks) != len(embeddings):
            raise ValueError("chunk and embedding counts must match")
        dimension = len(embeddings[0])
        records = [
            (chunk, _normalized(vector, expected_dimension=dimension))
            for chunk, vector in zip(chunks, embeddings, strict=True)
        ]
        self._dimension = dimension
        self._records = records

    def search(self, query_embedding: Sequence[float], limit: int) -> list[RetrievalHit]:
        if not self._records or self._dimension is None:
            raise ValueError("vector index is empty")
        if limit <= 0:
            raise ValueError("limit must be positive")
        query = _normalized(query_embedding, expected_dimension=self._dimension)
        ranked = [
            RetrievalHit(chunk, sum(left * right for left, right in zip(vector, query, strict=True)))
            for chunk, vector in self._records
        ]
        ranked.sort(key=lambda hit: (-hit.score, hit.chunk.chunk_id))
        return ranked[:limit]

    def save(self, path: str | Path) -> Path:
        if not self._records:
            raise ValueError("vector index is empty")
        destination = Path(path)
        destination.parent.mkdir(parents=True, exist_ok=True)
        payload = [
            {"chunk": asdict(chunk), "embedding": vector}
            for chunk, vector in self._records
        ]
        destination.write_text(
            json.dumps(payload, ensure_ascii=False, indent=2, sort_keys=True) + "\n",
            encoding="utf-8",
            newline="\n",
        )
        return destination

    @classmethod
    def load(cls, path: str | Path) -> InMemoryVectorIndex:
        source = Path(path)
        try:
            payload = json.loads(source.read_text(encoding="utf-8"))
        except (OSError, json.JSONDecodeError) as exc:
            raise ValueError(f"cannot load vector snapshot {source}: {exc}") from exc
        if not isinstance(payload, list) or not payload:
            raise ValueError("vector snapshot must contain at least one record")
        try:
            chunks = tuple(KnowledgeChunk(**record["chunk"]) for record in payload)
            embeddings = tuple(record["embedding"] for record in payload)
        except (KeyError, TypeError) as exc:
            raise ValueError(f"invalid vector snapshot record: {exc}") from exc
        index = cls()
        index.build(chunks, embeddings)
        return index


class MarketingRetrievalTool:
    """Shared retrieval tool used by deterministic and local-LLM planners."""

    def __init__(
        self,
        embedding_provider: EmbeddingProvider,
        vector_index: VectorIndex,
        *,
        maximum_limit: int = 20,
    ) -> None:
        if maximum_limit <= 0:
            raise ValueError("maximum_limit must be positive")
        self.embedding_provider = embedding_provider
        self.vector_index = vector_index
        self.maximum_limit = maximum_limit

    def index(self, chunks: Sequence[KnowledgeChunk]) -> None:
        if not chunks:
            raise ValueError("chunks must be non-empty")
        vectors = self.embedding_provider.embed([chunk.text for chunk in chunks])
        self.vector_index.build(chunks, vectors)

    def search(self, query: str, limit: int = 5) -> tuple[RetrievalHit, ...]:
        if not query.strip():
            raise ValueError("query must be non-empty")
        if limit <= 0:
            raise ValueError("limit must be positive")
        if limit > self.maximum_limit:
            raise ValueError(f"limit exceeds maximum of {self.maximum_limit}")
        if not self.vector_index.is_built:
            raise ValueError("vector index is empty")
        vectors = self.embedding_provider.embed([query])
        if len(vectors) != 1:
            raise ValueError("embedding provider must return one query vector")
        return tuple(self.vector_index.search(vectors[0], limit))


class BgeM3EmbeddingProvider:
    """Lazy FlagEmbedding adapter for bilingual Vietnamese/English retrieval."""

    def __init__(
        self,
        model_name: str = "BAAI/bge-m3",
        *,
        use_fp16: bool = True,
        batch_size: int = 8,
        max_length: int = 2048,
    ) -> None:
        if not model_name.strip():
            raise ValueError("model_name must be non-empty")
        if batch_size <= 0 or max_length <= 0:
            raise ValueError("batch_size and max_length must be positive")
        self.model_name = model_name
        self.use_fp16 = use_fp16
        self.batch_size = batch_size
        self.max_length = max_length
        self._model: Any | None = None

    def _load_model(self) -> Any:
        if self._model is None:
            try:
                from FlagEmbedding import BGEM3FlagModel
            except ImportError as exc:
                raise RuntimeError(
                    "BGE-M3 support is not installed; install the 'rag' optional dependencies"
                ) from exc
            self._model = BGEM3FlagModel(self.model_name, use_fp16=self.use_fp16)
        return self._model

    def embed(self, texts: Sequence[str]) -> list[list[float]]:
        if not texts or any(not text.strip() for text in texts):
            raise ValueError("embedding input must contain non-empty text")
        result = self._load_model().encode(
            list(texts),
            batch_size=self.batch_size,
            max_length=self.max_length,
            return_dense=True,
            return_sparse=False,
            return_colbert_vecs=False,
        )
        dense = result.get("dense_vecs") if isinstance(result, dict) else None
        if dense is None or len(dense) != len(texts):
            raise ValueError("BGE-M3 returned an invalid dense embedding response")
        return [[float(value) for value in vector] for vector in dense]


class HashEmbeddingProvider:
    """Deterministic lexical embeddings for tests and dependency-free demos.

    This adapter is useful for pipeline verification only. It is not presented
    as a replacement for BGE-M3 semantic retrieval.
    """

    def __init__(self, dimensions: int = 256) -> None:
        if dimensions < 32:
            raise ValueError("hash embedding dimensions must be at least 32")
        self.dimensions = dimensions

    def embed(self, texts: Sequence[str]) -> list[list[float]]:
        if not texts or any(not text.strip() for text in texts):
            raise ValueError("embedding input must contain non-empty text")
        return [self._embed_one(text) for text in texts]

    def _embed_one(self, text: str) -> list[float]:
        tokens = re.findall(r"[^\W_]+", text.casefold(), flags=re.UNICODE)
        vector = [0.0] * self.dimensions
        for token in tokens:
            digest = hashlib.sha256(token.encode("utf-8")).digest()
            bucket = int.from_bytes(digest[:4], "big") % self.dimensions
            vector[bucket] += 1.0
        if not any(vector):
            raise ValueError("embedding input produced no tokens")
        return vector


class FaissVectorIndex:
    """Lazy FAISS exact inner-product index with explicit metadata persistence."""

    def __init__(self) -> None:
        self._index: Any | None = None
        self._chunks: list[KnowledgeChunk] = []
        self._dimension: int | None = None

    @property
    def is_built(self) -> bool:
        return self._index is not None and bool(self._chunks)

    @staticmethod
    def _dependencies() -> tuple[Any, Any]:
        try:
            import faiss
            import numpy
        except ImportError as exc:
            raise RuntimeError(
                "FAISS support is not installed; install the 'rag' optional dependencies"
            ) from exc
        return faiss, numpy

    def build(
        self,
        chunks: Sequence[KnowledgeChunk],
        embeddings: Sequence[Sequence[float]],
    ) -> None:
        if not chunks:
            raise ValueError("at least one chunk is required")
        if len(chunks) != len(embeddings):
            raise ValueError("chunk and embedding counts must match")
        dimension = len(embeddings[0])
        if dimension <= 0:
            raise ValueError("embedding dimension must be positive")
        normalized = [
            _normalized(vector, expected_dimension=dimension) for vector in embeddings
        ]
        faiss, numpy = self._dependencies()
        index = faiss.IndexFlatIP(dimension)
        index.add(numpy.asarray(normalized, dtype="float32"))
        self._index = index
        self._chunks = list(chunks)
        self._dimension = dimension

    def search(self, query_embedding: Sequence[float], limit: int) -> list[RetrievalHit]:
        if not self.is_built or self._dimension is None:
            raise ValueError("vector index is empty")
        if limit <= 0:
            raise ValueError("limit must be positive")
        _faiss, numpy = self._dependencies()
        query = _normalized(query_embedding, expected_dimension=self._dimension)
        scores, positions = self._index.search(
            numpy.asarray([query], dtype="float32"), min(limit, len(self._chunks))
        )
        hits = [
            RetrievalHit(self._chunks[int(position)], float(score))
            for score, position in zip(scores[0], positions[0], strict=True)
            if int(position) >= 0
        ]
        hits.sort(key=lambda hit: (-hit.score, hit.chunk.chunk_id))
        return hits

    def save(self, directory: str | Path) -> Path:
        if not self.is_built:
            raise ValueError("vector index is empty")
        destination = Path(directory)
        destination.mkdir(parents=True, exist_ok=True)
        faiss, _numpy = self._dependencies()
        faiss.write_index(self._index, str(destination / "index.faiss"))
        metadata = destination / "metadata.jsonl"
        with metadata.open("w", encoding="utf-8", newline="\n") as stream:
            for chunk in self._chunks:
                stream.write(json.dumps(asdict(chunk), ensure_ascii=False, sort_keys=True) + "\n")
        return destination

    @classmethod
    def load(cls, directory: str | Path) -> FaissVectorIndex:
        source = Path(directory)
        faiss, _numpy = cls._dependencies()
        try:
            index = faiss.read_index(str(source / "index.faiss"))
            chunks = load_knowledge_chunks(source / "metadata.jsonl")
        except (OSError, RuntimeError, ValueError) as exc:
            raise ValueError(f"cannot load FAISS index from {source}: {exc}") from exc
        if index.ntotal != len(chunks):
            raise ValueError("FAISS vector count does not match metadata count")
        instance = cls()
        instance._index = index
        instance._chunks = list(chunks)
        instance._dimension = int(index.d)
        return instance


def load_knowledge_chunks(path: str | Path) -> tuple[KnowledgeChunk, ...]:
    source = Path(path)
    chunks: list[KnowledgeChunk] = []
    seen: set[str] = set()
    try:
        lines = source.read_text(encoding="utf-8").splitlines()
    except OSError as exc:
        raise ValueError(f"cannot read knowledge chunks {source}: {exc}") from exc
    for number, line in enumerate(lines, start=1):
        if not line.strip():
            continue
        try:
            chunk = KnowledgeChunk(**json.loads(line))
        except (json.JSONDecodeError, TypeError) as exc:
            raise ValueError(f"invalid knowledge chunk at line {number}: {exc}") from exc
        if chunk.chunk_id in seen:
            raise ValueError(f"duplicate chunk_id: {chunk.chunk_id}")
        seen.add(chunk.chunk_id)
        chunks.append(chunk)
    if not chunks:
        raise ValueError("knowledge chunk file is empty")
    return tuple(chunks)


__all__ = [
    "BgeM3EmbeddingProvider",
    "EmbeddingProvider",
    "FaissVectorIndex",
    "HashEmbeddingProvider",
    "InMemoryVectorIndex",
    "MarketingRetrievalTool",
    "RetrievalHit",
    "VectorIndex",
    "load_knowledge_chunks",
]
