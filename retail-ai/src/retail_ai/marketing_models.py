"""Contracts for deterministic discount tools and the marketing planner."""

from __future__ import annotations

from dataclasses import dataclass, field

from .knowledge_models import KnowledgeChunk


CAMPAIGN_ANGLES = (
    "WASTE_REDUCTION",
    "VALUE",
    "URGENCY",
    "LOYALTY",
)


@dataclass(frozen=True)
class MarketingPolicy:
    schema_version: int
    policy_version: str
    currency: str
    allowed_alert_types: tuple[str, ...]
    candidate_discount_percentages: tuple[int, ...]
    minimum_margin_rate: float
    source_hash: str


@dataclass(frozen=True)
class DiscountCandidate:
    discount_percent: int
    original_unit_price: int
    discounted_unit_price: int
    unit_cost: int
    unit_margin: int
    margin_rate: float
    quantity_available: int
    maximum_revenue: int
    maximum_gross_margin: int
    currency: str


@dataclass(frozen=True)
class DiscountSimulation:
    alert_id: str
    product_id: str
    policy_version: str
    candidates: tuple[DiscountCandidate, ...] = field(default_factory=tuple)
    rejected_percentages: tuple[int, ...] = field(default_factory=tuple)


@dataclass(frozen=True)
class PlannerContext:
    alert_facts: dict[str, str | int | None]
    retrieved_chunks: tuple[KnowledgeChunk, ...]
    discount_candidates: tuple[DiscountCandidate, ...]


@dataclass(frozen=True)
class PlannerDecision:
    strategy_chunk_id: str
    discount_percent: int
    campaign_angle: str


@dataclass(frozen=True)
class MarketingCitation:
    chunk_id: str
    source_id: str
    source_title: str
    publisher: str
    source_url: str
    heading: str
    retrieved_at: str


@dataclass(frozen=True)
class MarketingProposal:
    proposal_id: str
    alert_id: str
    lot_id: str
    store_id: str
    product_id: str
    strategy_chunk_id: str
    selected_discount: DiscountCandidate
    headline: str
    body: str
    rationale: str
    citations: tuple[MarketingCitation, ...]
    policy_version: str
    alert_evidence: str
    created_at: str
    status: str = "PENDING_APPROVAL"
    data_origin: str = "SYNTHETIC"


__all__ = [
    "CAMPAIGN_ANGLES",
    "DiscountCandidate",
    "DiscountSimulation",
    "MarketingCitation",
    "MarketingPolicy",
    "MarketingProposal",
    "PlannerContext",
    "PlannerDecision",
]
