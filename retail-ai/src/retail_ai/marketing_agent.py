"""Coordinator that constrains an LLM planner to deterministic tool outputs."""

from __future__ import annotations

import hashlib
import re

from .alert_models import ExpiryAlert, SourceProduct
from .marketing_models import (
    MarketingCitation,
    MarketingPolicy,
    MarketingProposal,
    PlannerContext,
)
from .marketing_provider import MarketingPlannerProvider
from .marketing_tools import DiscountSimulationTool


class NearExpiryMarketingAgent:
    def __init__(
        self,
        retrieval_tool,
        discount_tool: DiscountSimulationTool,
        planner: MarketingPlannerProvider,
        *,
        retrieval_limit: int = 5,
    ) -> None:
        if retrieval_limit <= 0:
            raise ValueError("retrieval_limit must be positive")
        self.retrieval_tool = retrieval_tool
        self.discount_tool = discount_tool
        self.planner = planner
        self.retrieval_limit = retrieval_limit

    def recommend(
        self,
        alert: ExpiryAlert,
        product: SourceProduct,
        policy: MarketingPolicy,
    ) -> MarketingProposal:
        if alert.alert_type not in policy.allowed_alert_types:
            raise ValueError(f"alert type {alert.alert_type} is not eligible for marketing")
        simulation = self.discount_tool.simulate(alert, product, policy)
        if not simulation.candidates:
            raise ValueError("no safe discount satisfies the marketing margin policy")
        query = self._query(alert, product)
        hits = tuple(self.retrieval_tool.search(query, limit=self.retrieval_limit))
        if not hits:
            raise ValueError("marketing retrieval returned no strategies")
        chunks = tuple(hit.chunk for hit in hits)
        context = PlannerContext(
            alert_facts={
                "alert_id": alert.alert_id,
                "alert_type": alert.alert_type,
                "product_name": alert.product_name,
                "category": product.category,
                "quantity_on_hand": alert.quantity_on_hand,
                "days_to_expiry": alert.days_to_expiry,
                "data_origin": alert.data_origin,
            },
            retrieved_chunks=chunks,
            discount_candidates=simulation.candidates,
        )
        decision = self.planner.plan(context)
        selected_chunks = {
            chunk.chunk_id: chunk for chunk in chunks
        }
        if decision.strategy_chunk_id not in selected_chunks:
            raise ValueError("planner selected a strategy outside the retrieved strategy tool output")
        candidate_by_percentage = {
            candidate.discount_percent: candidate for candidate in simulation.candidates
        }
        if decision.discount_percent not in candidate_by_percentage:
            raise ValueError("planner selected a value outside the discount candidate tool output")
        self._validate_planner_copy(decision.headline, decision.body, decision.rationale)
        selected_chunk = selected_chunks[decision.strategy_chunk_id]
        selected_discount = candidate_by_percentage[decision.discount_percent]
        identity = "\0".join((
            alert.alert_id,
            selected_chunk.chunk_id,
            str(selected_discount.discount_percent),
            decision.headline,
            decision.body,
        ))
        proposal_id = f"MKT_{hashlib.sha256(identity.encode('utf-8')).hexdigest()[:20]}"
        citation = MarketingCitation(
            chunk_id=selected_chunk.chunk_id,
            source_id=selected_chunk.source_id,
            source_title=selected_chunk.source_title,
            publisher=selected_chunk.publisher,
            source_url=selected_chunk.source_url,
            heading=selected_chunk.heading,
            retrieved_at=selected_chunk.retrieved_at,
        )
        return MarketingProposal(
            proposal_id=proposal_id,
            alert_id=alert.alert_id,
            lot_id=alert.lot_id,
            store_id=alert.store_id,
            product_id=alert.product_id,
            strategy_chunk_id=selected_chunk.chunk_id,
            selected_discount=selected_discount,
            headline=(
                f"Giảm {selected_discount.discount_percent}%: "
                f"{decision.headline.strip()}"
            ),
            body=(
                f"{decision.body.strip()} Phạm vi đề xuất: "
                f"{alert.quantity_on_hand} sản phẩm {alert.product_name}. "
                "Nội dung chỉ được sử dụng sau khi quản lý phê duyệt."
            ),
            rationale=(
                f"Chiến lược được truy xuất từ {selected_chunk.chunk_id}. "
                f"{decision.rationale.strip()}"
            ),
            citations=(citation,),
            policy_version=policy.policy_version,
            alert_evidence=alert.evidence,
            created_at=f"{alert.as_of}T00:00:00Z",
        )

    @staticmethod
    def _query(alert: ExpiryAlert, product: SourceProduct) -> str:
        return (
            "near-expiry convenience-store marketing strategy "
            f"product={alert.product_name}; category={product.category}; "
            f"days_to_expiry={alert.days_to_expiry}; "
            f"quantity_on_hand={alert.quantity_on_hand}; "
            f"alert_type={alert.alert_type}"
        )

    @staticmethod
    def _validate_planner_copy(*values: str) -> None:
        combined = " ".join(values)
        lowered = combined.casefold()
        forbidden = (
            "%", "discount", "giảm", "price", "giá", "cost", "chi phí",
            "margin", "biên lợi nhuận", "quantity", "số lượng", "tồn kho",
            "approved", "rejected", "executed", "pending_approval", "publish",
            "phê duyệt", "đăng bài", "thực thi",
        )
        if re.search(r"\d", combined) or any(term in lowered for term in forbidden):
            raise ValueError(
                "planner copy must not contain numeric, pricing, inventory, "
                "approval, publishing, or execution claims"
            )


__all__ = ["NearExpiryMarketingAgent"]
