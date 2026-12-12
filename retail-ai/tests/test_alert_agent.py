import sys
import unittest
from pathlib import Path


PROJECT_ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(PROJECT_ROOT / "src"))

from retail_ai.alert_agent import ExpiryAlertAgent
from retail_ai.alert_models import (
    AlertSourceDataset,
    ExpiryAlert,
    ExpiryPolicy,
    LabelTask,
)
from retail_ai.alert_policy import load_expiry_policy
from retail_ai.alert_reader import read_alert_source


def sample_alert() -> ExpiryAlert:
    return ExpiryAlert(
        alert_id="ALERT_20261210_LOT_003",
        lot_id="LOT_003",
        store_id="STORE_0001",
        product_id="PROD_0001",
        product_name="Demo Sandwich",
        brand="Demo Brand",
        package_size="1 item",
        quantity_on_hand=5,
        shelf_location="CHILLER_01",
        expiry_date="2026-12-10",
        as_of="2026-12-10",
        days_to_expiry=0,
        alert_type="EXPIRES_TODAY",
        severity="CRITICAL",
        recommended_action="LABEL_AND_INSPECT",
        evidence="{}",
    )


def sample_task() -> LabelTask:
    return LabelTask(
        task_id="TASK_ALERT_20261210_LOT_003",
        alert_id="ALERT_20261210_LOT_003",
        lot_id="LOT_003",
        store_id="STORE_0001",
        product_id="PROD_0001",
        quantity_to_label=5,
        shelf_location="CHILLER_01",
        label_type="EXPIRES_TODAY",
        label_text="HẾT HẠN HÔM NAY - HSD 2026-12-10",
        expiry_date="2026-12-10",
        assigned_role="INVENTORY_STAFF",
    )


class RecordingDetector:
    def __init__(self, alerts: list[ExpiryAlert]) -> None:
        self.alerts = alerts
        self.received: tuple[AlertSourceDataset, ExpiryPolicy] | None = None

    def detect(self, source: AlertSourceDataset, policy: ExpiryPolicy) -> list[ExpiryAlert]:
        self.received = (source, policy)
        return self.alerts


class RecordingLabeler:
    def __init__(self, tasks: list[LabelTask]) -> None:
        self.tasks = tasks
        self.received_alerts: object = None
        self.received_policy: ExpiryPolicy | None = None

    def create_tasks(
        self, alerts: list[ExpiryAlert], policy: ExpiryPolicy
    ) -> list[LabelTask]:
        self.received_alerts = alerts
        self.received_policy = policy
        return self.tasks


class ExpiryAlertAgentTests(unittest.TestCase):
    def test_coordinator_passes_tool_outputs_without_recalculating(self) -> None:
        source = read_alert_source(PROJECT_ROOT / "data" / "generated")
        policy = load_expiry_policy(PROJECT_ROOT / "config" / "expiry_policy.json")
        alerts = [sample_alert()]
        tasks = [sample_task()]
        detector = RecordingDetector(alerts)
        labeler = RecordingLabeler(tasks)

        result = ExpiryAlertAgent(detector, labeler).run(source, policy)

        self.assertEqual(result.alerts, tuple(alerts))
        self.assertEqual(result.label_tasks, tuple(tasks))
        self.assertEqual(detector.received, (source, policy))
        self.assertIs(labeler.received_alerts, alerts)
        self.assertIs(labeler.received_policy, policy)


if __name__ == "__main__":
    unittest.main()
