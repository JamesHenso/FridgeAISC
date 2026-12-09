import json
import sys
import tempfile
import unittest
from pathlib import Path


PROJECT_ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(PROJECT_ROOT / "src"))

from retail_ai.alert_models import ExpiryAlert, SourceProduct
from retail_ai.knowledge_models import KnowledgeChunk
from retail_ai.marketing_agent import NearExpiryMarketingAgent
from retail_ai.marketing_models import PlannerDecision
from retail_ai.marketing_policy import load_marketing_policy
from retail_ai.marketing_provider import QwenLlamaCppPlannerProvider
from retail_ai.marketing_tools import DiscountSimulationTool
from retail_ai.retrieval import RetrievalHit


def policy_payload() -> dict:
    return {
        "schema_version": 1,
        "policy_version": "marketing-v1",
        "currency": "VND",
        "allowed_alert_types": ["EXPIRES_TODAY", "NEAR_EXPIRY"],
        "candidate_discount_percentages": [10, 20, 30, 40],
        "minimum_margin_rate": 0.10,
    }


def make_alert(*, alert_type: str = "NEAR_EXPIRY") -> ExpiryAlert:
    return ExpiryAlert(
        alert_id="ALT_001",
        lot_id="LOT_001",
        store_id="STORE_001",
        product_id="PRD_001",
        product_name="Cơm nắm cá ngừ",
        brand="Synthetic Mart",
        package_size="100 g",
        quantity_on_hand=5,
        shelf_location="CHILLED-01",
        expiry_date="2026-12-12",
        as_of="2026-12-10",
        days_to_expiry=2,
        alert_type=alert_type,
        severity="HIGH",
        recommended_action="Apply a near-expiry label",
        evidence='{"days_to_expiry":2}',
    )


def make_product(*, cost: int = 12_000, price: int = 20_000) -> SourceProduct:
    return SourceProduct(
        product_id="PRD_001",
        brand="Synthetic Mart",
        name="Cơm nắm cá ngừ",
        package_size="100 g",
        category="READY_TO_EAT",
        unit_cost=cost,
        selling_price=price,
        data_origin="SYNTHETIC",
    )


def make_chunk() -> KnowledgeChunk:
    return KnowledgeChunk(
        chunk_id="CHK_CASE",
        source_id="CASE_001",
        source_title="Convenience-store campaign case",
        publisher="Reviewed retailer",
        source_url="https://example.org/campaign",
        source_type="RETAILER_CASE",
        language="vi",
        published_at="2025-01-02",
        retrieved_at="2026-12-10T09:00:00+07:00",
        content_sha256="a" * 64,
        heading="Combo offer",
        text="Bundle a near-expiry ready meal with a drink.",
    )


class FixtureRetrievalTool:
    def __init__(self, hits) -> None:
        self.hits = tuple(hits)
        self.queries: list[tuple[str, int]] = []

    def search(self, query: str, limit: int = 5):
        self.queries.append((query, limit))
        return self.hits[:limit]


class FixturePlanner:
    def __init__(self, decision: PlannerDecision) -> None:
        self.decision = decision
        self.contexts = []

    def plan(self, context):
        self.contexts.append(context)
        return self.decision


class MarketingAgentTests(unittest.TestCase):
    def setUp(self) -> None:
        temporary = tempfile.TemporaryDirectory()
        self.addCleanup(temporary.cleanup)
        self.policy_path = Path(temporary.name) / "marketing_policy.json"
        self.policy_path.write_text(json.dumps(policy_payload()), encoding="utf-8")
        self.policy = load_marketing_policy(self.policy_path)

    def test_discount_tool_enforces_margin_gate_and_returns_tool_owned_numbers(self) -> None:
        result = DiscountSimulationTool().simulate(
            make_alert(), make_product(), self.policy
        )

        self.assertEqual([item.discount_percent for item in result.candidates], [10, 20, 30])
        self.assertEqual(result.candidates[-1].discounted_unit_price, 14_000)
        self.assertEqual(result.candidates[-1].unit_margin, 2_000)
        self.assertAlmostEqual(result.candidates[-1].margin_rate, 2_000 / 14_000)
        self.assertEqual(result.candidates[-1].maximum_revenue, 70_000)
        self.assertEqual(result.rejected_percentages, (40,))

    def test_discount_tool_returns_no_candidate_when_margin_policy_cannot_be_met(self) -> None:
        result = DiscountSimulationTool().simulate(
            make_alert(), make_product(cost=19_500, price=20_000), self.policy
        )

        self.assertEqual(result.candidates, ())
        self.assertEqual(result.rejected_percentages, (10, 20, 30, 40))

    def test_agent_uses_only_tool_results_and_creates_cited_pending_proposal(self) -> None:
        retrieval = FixtureRetrievalTool([RetrievalHit(make_chunk(), 0.93)])
        planner = FixturePlanner(PlannerDecision(
            strategy_chunk_id="CHK_CASE",
            discount_percent=20,
            headline="Bữa ngon hôm nay",
            body="Thưởng thức cơm nắm cá ngừ và cùng hạn chế lãng phí thực phẩm.",
            rationale="Chọn case campaign phù hợp với nhóm đồ ăn chế biến sẵn.",
        ))
        agent = NearExpiryMarketingAgent(
            retrieval_tool=retrieval,
            discount_tool=DiscountSimulationTool(),
            planner=planner,
        )

        proposal = agent.recommend(make_alert(), make_product(), self.policy)

        self.assertEqual(proposal.status, "PENDING_APPROVAL")
        self.assertEqual(proposal.selected_discount.discount_percent, 20)
        self.assertIn("Giảm 20%", proposal.headline)
        self.assertIn("5 sản phẩm", proposal.body)
        self.assertEqual(proposal.citations[0].source_url, "https://example.org/campaign")
        self.assertEqual(proposal.data_origin, "SYNTHETIC")
        self.assertIn("READY_TO_EAT", retrieval.queries[0][0])
        self.assertIn("days_to_expiry=2", retrieval.queries[0][0])
        self.assertEqual(
            planner.contexts[0].discount_candidates,
            DiscountSimulationTool().simulate(make_alert(), make_product(), self.policy).candidates,
        )

    def test_agent_rejects_unreturned_strategy_and_discount(self) -> None:
        retrieval = FixtureRetrievalTool([RetrievalHit(make_chunk(), 0.93)])
        for strategy, discount, message in [
            ("CHK_INVENTED", 20, "retrieved strategy"),
            ("CHK_CASE", 99, "discount candidate"),
        ]:
            with self.subTest(strategy=strategy, discount=discount):
                planner = FixturePlanner(PlannerDecision(
                    strategy_chunk_id=strategy,
                    discount_percent=discount,
                    headline="Thông điệp hợp lệ",
                    body="Nội dung không chứa số liệu do planner tự tạo.",
                    rationale="Kiểm tra coordinator.",
                ))
                agent = NearExpiryMarketingAgent(
                    retrieval, DiscountSimulationTool(), planner
                )
                with self.assertRaisesRegex(ValueError, message):
                    agent.recommend(make_alert(), make_product(), self.policy)

    def test_agent_refuses_unsupported_alert_or_no_safe_discount(self) -> None:
        retrieval = FixtureRetrievalTool([RetrievalHit(make_chunk(), 0.93)])
        planner = FixturePlanner(PlannerDecision(
            "CHK_CASE", 10, "Món ngon hôm nay", "Cùng hạn chế lãng phí.", "Case phù hợp."
        ))
        agent = NearExpiryMarketingAgent(retrieval, DiscountSimulationTool(), planner)

        with self.assertRaisesRegex(ValueError, "alert type"):
            agent.recommend(make_alert(alert_type="EXPIRED"), make_product(), self.policy)
        with self.assertRaisesRegex(ValueError, "safe discount"):
            agent.recommend(make_alert(), make_product(cost=19_500), self.policy)
        self.assertEqual(planner.contexts, [])

    def test_qwen_provider_validates_json_schema_without_loading_model(self) -> None:
        provider = QwenLlamaCppPlannerProvider("/models/qwen.gguf")
        valid = provider.parse_response(json.dumps({
            "strategy_chunk_id": "CHK_CASE",
            "discount_percent": 20,
            "headline": "Ưu đãi hôm nay",
            "body": "Nội dung tiếng Việt đủ rõ ràng.",
            "rationale": "Dựa trên case đã truy xuất.",
        }))
        self.assertEqual(valid.discount_percent, 20)

        for response in [
            "not-json",
            '{"strategy_chunk_id":"CHK_CASE","discount_percent":"20"}',
            '{"strategy_chunk_id":"CHK_CASE","discount_percent":20,"headline":"","body":"x","rationale":"y"}',
        ]:
            with self.subTest(response=response):
                with self.assertRaisesRegex(ValueError, "planner response"):
                    provider.parse_response(response)

    def test_agent_rejects_planner_copy_that_invents_numbers_or_action_state(self) -> None:
        retrieval = FixtureRetrievalTool([RetrievalHit(make_chunk(), 0.93)])
        unsafe_copy = [
            ("Giảm 90% hôm nay", "Nội dung an toàn", "Case phù hợp"),
            ("Món ngon hôm nay", "Chỉ còn 100 sản phẩm", "Case phù hợp"),
            ("Món ngon hôm nay", "Nội dung an toàn", "Đã được APPROVED và publish"),
        ]
        for headline, body, rationale in unsafe_copy:
            with self.subTest(headline=headline, body=body, rationale=rationale):
                planner = FixturePlanner(PlannerDecision(
                    "CHK_CASE", 20, headline, body, rationale
                ))
                agent = NearExpiryMarketingAgent(retrieval, DiscountSimulationTool(), planner)
                with self.assertRaisesRegex(ValueError, "planner copy"):
                    agent.recommend(make_alert(), make_product(), self.policy)

    def test_policy_validation_rejects_duplicate_discounts_and_invalid_margin(self) -> None:
        payload = policy_payload()
        payload["candidate_discount_percentages"] = [10, 10]
        self.policy_path.write_text(json.dumps(payload), encoding="utf-8")
        with self.assertRaisesRegex(ValueError, "unique"):
            load_marketing_policy(self.policy_path)

        payload = policy_payload()
        payload["minimum_margin_rate"] = 1.1
        self.policy_path.write_text(json.dumps(payload), encoding="utf-8")
        with self.assertRaisesRegex(ValueError, "minimum_margin_rate"):
            load_marketing_policy(self.policy_path)


if __name__ == "__main__":
    unittest.main()
