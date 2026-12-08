import type { MarketingDraft, PromotionProposal, RiskCase } from "./types.js";

export interface MarketingProviderInput {
  risk_case: RiskCase;
  promotion: PromotionProposal;
  audience_customer_ids: string[];
}

export interface MarketingProvider {
  draft(input: MarketingProviderInput): MarketingDraft;
}

export class DeterministicMarketingProvider implements MarketingProvider {
  draft(input: MarketingProviderInput): MarketingDraft {
    const { risk_case: riskCase, promotion, audience_customer_ids: audience } = input;
    return {
      id: `MARKETING_${riskCase.id}`,
      risk_case_id: riskCase.id,
      channel: "PUSH",
      subject: `Synthetic near-expiry offer: ${riskCase.product_name}`,
      body: `[SYNTHETIC] Save ${promotion.discount_percentage}% on ${riskCase.product_name} at ${riskCase.store_id}. Offer covers ${promotion.quantity_to_promote} near-expiry units while supplies last.`,
      audience_customer_ids: [...audience],
      provider: "deterministic-v1",
      status: "DRAFT",
      data_origin: "SYNTHETIC",
    };
  }
}

