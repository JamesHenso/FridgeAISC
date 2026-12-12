"""Deterministic, explainable numeric tools used by the marketing agent."""

from __future__ import annotations

from .alert_models import ExpiryAlert, SourceProduct
from .marketing_models import DiscountCandidate, DiscountSimulation, MarketingPolicy


class DiscountSimulationTool:
    """Evaluate configured markdowns without forecasting or LLM arithmetic."""

    def simulate(
        self,
        alert: ExpiryAlert,
        product: SourceProduct,
        policy: MarketingPolicy,
    ) -> DiscountSimulation:
        if alert.product_id != product.product_id:
            raise ValueError("alert and product identifiers do not match")
        if alert.quantity_on_hand <= 0:
            raise ValueError("alert quantity must be positive")
        if product.unit_cost <= 0 or product.selling_price <= product.unit_cost:
            raise ValueError("product economics must have positive base margin")
        candidates: list[DiscountCandidate] = []
        rejected: list[int] = []
        for percentage in policy.candidate_discount_percentages:
            discounted_price = product.selling_price * (100 - percentage) // 100
            unit_margin = discounted_price - product.unit_cost
            margin_rate = unit_margin / discounted_price if discounted_price > 0 else -1.0
            if unit_margin < 0 or margin_rate < policy.minimum_margin_rate:
                rejected.append(percentage)
                continue
            candidates.append(DiscountCandidate(
                discount_percent=percentage,
                original_unit_price=product.selling_price,
                discounted_unit_price=discounted_price,
                unit_cost=product.unit_cost,
                unit_margin=unit_margin,
                margin_rate=margin_rate,
                quantity_available=alert.quantity_on_hand,
                maximum_revenue=discounted_price * alert.quantity_on_hand,
                maximum_gross_margin=unit_margin * alert.quantity_on_hand,
                currency=policy.currency,
            ))
        return DiscountSimulation(
            alert_id=alert.alert_id,
            product_id=product.product_id,
            policy_version=policy.policy_version,
            candidates=tuple(candidates),
            rejected_percentages=tuple(rejected),
        )


__all__ = ["DiscountSimulationTool"]
