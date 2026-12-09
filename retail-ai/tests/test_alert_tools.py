import copy
import json
import sys
import unittest
from pathlib import Path


PROJECT_ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(PROJECT_ROOT / "src"))

from retail_ai.alert_models import AlertSourceDataset, SourceLot, SourceProduct
from retail_ai.alert_policy import load_expiry_policy
from retail_ai.alert_tools import RuleBasedExpiryDetectionTool, RuleBasedLabelTaskTool


def lot(
    sequence: int,
    expiry_date: str | None,
    *,
    quantity: int = 8,
    status: str = "ACTIVE",
) -> SourceLot:
    return SourceLot(
        lot_id=f"LOT_{sequence:03d}",
        store_id="STORE_0001",
        product_id="PROD_0001",
        quantity_on_hand=quantity,
        received_at="2026-11-01",
        expiry_date=expiry_date,
        shelf_location="CHILLER_01",
        status=status,
        data_origin="SYNTHETIC",
    )


def boundary_source() -> AlertSourceDataset:
    product = SourceProduct(
        product_id="PROD_0001",
        brand="Demo Brand",
        name="Demo Sandwich",
        package_size="1 item",
        category="READY_TO_EAT",
        unit_cost=12000,
        selling_price=20000,
        data_origin="SYNTHETIC",
    )
    return AlertSourceDataset(
        products={product.product_id: product},
        lots=(
            lot(1, None),
            lot(2, "2026-12-09"),
            lot(3, "2026-12-10", quantity=5),
            lot(4, "2026-12-11", quantity=6),
            lot(5, "2026-12-13", quantity=7),
            lot(6, "2026-12-14"),
            lot(7, "2026-12-11", status="DEPLETED"),
            lot(8, "2026-12-11", quantity=0),
        ),
        as_of="2026-12-10",
        source_hashes={"products.csv": "product-hash", "inventory_lots.csv": "lot-hash"},
    )


class RuleBasedExpiryDetectionTests(unittest.TestCase):
    def setUp(self) -> None:
        self.policy = load_expiry_policy(PROJECT_ROOT / "config" / "expiry_policy.json")
        self.source = boundary_source()
        self.detector = RuleBasedExpiryDetectionTool()

    def test_classifies_boundaries_and_skips_safe_or_empty_stock(self) -> None:
        alerts = self.detector.detect(self.source, self.policy)

        self.assertEqual(
            [(alert.lot_id, alert.alert_type, alert.days_to_expiry) for alert in alerts],
            [
                ("LOT_001", "MISSING_EXPIRY", None),
                ("LOT_002", "EXPIRED", -1),
                ("LOT_003", "EXPIRES_TODAY", 0),
                ("LOT_004", "NEAR_EXPIRY", 1),
                ("LOT_005", "NEAR_EXPIRY", 3),
            ],
        )

    def test_populates_product_policy_status_and_deterministic_ids(self) -> None:
        first = self.detector.detect(self.source, self.policy)
        second = self.detector.detect(self.source, self.policy)
        by_lot = {alert.lot_id: alert for alert in first}

        self.assertEqual(first, second)
        self.assertEqual(by_lot["LOT_002"].alert_id, "ALERT_20261210_LOT_002")
        self.assertEqual(by_lot["LOT_002"].product_name, "Demo Sandwich")
        self.assertEqual(by_lot["LOT_002"].brand, "Demo Brand")
        self.assertEqual(by_lot["LOT_002"].package_size, "1 item")
        self.assertEqual(by_lot["LOT_002"].severity, "CRITICAL")
        self.assertEqual(by_lot["LOT_002"].recommended_action, "REMOVE_FROM_SHELF")
        self.assertEqual(by_lot["LOT_002"].status, "OPEN")
        self.assertEqual(by_lot["LOT_002"].data_origin, "SYNTHETIC")

    def test_evidence_contains_inputs_and_date_calculation(self) -> None:
        alerts = self.detector.detect(self.source, self.policy)
        by_lot = {alert.lot_id: alert for alert in alerts}

        self.assertEqual(json.loads(by_lot["LOT_004"].evidence), {
            "as_of": "2026-12-10",
            "calculation": "expiry_date - as_of",
            "days_to_expiry": 1,
            "expiry_date": "2026-12-11",
            "quantity_on_hand": 6,
        })
        self.assertEqual(json.loads(by_lot["LOT_001"].evidence), {
            "as_of": "2026-12-10",
            "calculation": "expiry_date is missing",
            "days_to_expiry": None,
            "expiry_date": None,
            "quantity_on_hand": 8,
        })

    def test_detection_does_not_mutate_source(self) -> None:
        before = copy.deepcopy(self.source)

        self.detector.detect(self.source, self.policy)

        self.assertEqual(self.source, before)


class RuleBasedLabelTaskTests(unittest.TestCase):
    def test_creates_tasks_only_for_today_and_near_expiry_alerts(self) -> None:
        policy = load_expiry_policy(PROJECT_ROOT / "config" / "expiry_policy.json")
        alerts = RuleBasedExpiryDetectionTool().detect(boundary_source(), policy)

        tasks = RuleBasedLabelTaskTool().create_tasks(alerts, policy)

        self.assertEqual(
            [(task.lot_id, task.quantity_to_label, task.label_type) for task in tasks],
            [
                ("LOT_003", 5, "EXPIRES_TODAY"),
                ("LOT_004", 6, "NEAR_EXPIRY"),
                ("LOT_005", 7, "NEAR_EXPIRY"),
            ],
        )
        self.assertEqual(tasks[0].task_id, "TASK_ALERT_20261210_LOT_003")
        self.assertEqual(tasks[0].label_text, "HẾT HẠN HÔM NAY - HSD 2026-12-10")
        self.assertEqual(
            tasks[1].label_text,
            "GẦN HẾT HẠN - Còn 1 ngày - HSD 2026-12-11",
        )
        self.assertTrue(all(task.assigned_role == "INVENTORY_STAFF" for task in tasks))
        self.assertTrue(all(task.status == "PENDING" for task in tasks))
        self.assertTrue(all(task.data_origin == "SYNTHETIC" for task in tasks))


if __name__ == "__main__":
    unittest.main()
