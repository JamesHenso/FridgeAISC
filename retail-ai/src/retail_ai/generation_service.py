"""Service that joins retrieval with a citation-constrained answer provider."""

from __future__ import annotations

from .generation_models import (
    AnswerGenerationRequest,
    GroundedAnswer,
    GroundedCitation,
    GroundedEvidence,
)
from .generation_provider import RagAnswerProvider


class GroundedAnswerService:
    def __init__(self, retrieval_tool, provider: RagAnswerProvider) -> None:
        self.retrieval_tool = retrieval_tool
        self.provider = provider

    def answer(self, query: str, language: str, *, limit: int = 3) -> GroundedAnswer:
        if not query.strip() or not language.strip() or limit <= 0:
            raise ValueError("answer query, language, and limit must be valid")
        hits = tuple(self.retrieval_tool.search(query, limit=limit))
        if not hits:
            raise ValueError("retrieval returned no evidence for generation")
        chunks = tuple(hit.chunk for hit in hits)
        draft = self.provider.generate(AnswerGenerationRequest(
            query=query.strip(),
            language=language.strip(),
            chunks=chunks,
        ))
        chunks_by_id = {chunk.chunk_id: chunk for chunk in chunks}
        outside = set(draft.cited_chunk_ids) - set(chunks_by_id)
        if outside:
            raise ValueError(
                "provider selected a citation outside retrieved evidence: "
                f"{sorted(outside)}"
            )
        citations = tuple(
            GroundedCitation(
                chunk_id=chunk.chunk_id,
                source_id=chunk.source_id,
                source_title=chunk.source_title,
                publisher=chunk.publisher,
                source_url=chunk.source_url,
                heading=chunk.heading,
            )
            for chunk in (chunks_by_id[item] for item in draft.cited_chunk_ids)
        )
        evidence = tuple(
            GroundedEvidence(rank=rank, score=hit.score, chunk=hit.chunk)
            for rank, hit in enumerate(hits, start=1)
        )
        return GroundedAnswer(
            query=query.strip(),
            language=language.strip(),
            answer=draft.answer,
            model=draft.model,
            usage=draft.usage,
            evidence=evidence,
            citations=citations,
        )


__all__ = ["GroundedAnswerService"]
