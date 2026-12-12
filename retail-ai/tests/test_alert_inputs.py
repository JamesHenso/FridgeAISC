import csv
import hashlib
import json
import shutil
import sys
import tempfile
import unittest
from pathlib import Path


PROJECT_ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(PROJECT_ROOT / "src"))

from retail_ai.alert_policy import load_expiry_policy
from retail_ai.alert_reader import read_alert_source


def file_hashes(directory: Path) -> dict[str, str]:
    return {
        path.name: hashlib.sha256(path.read_bytes()).hexdigest()
        for path in sorted(directory.iterdir())
        if path.is_file()
    }


def valid_policy_payload() -> dict:
    return {
        "schema_version": 1,
        "policy_version": "expiry-alert-v1",
        "near_expiry_days": 3,
        "assigned_role": "INVENTORY_STAFF",
        "alerts": {
            "MISSING_EXPIRY": {"severity": "HIGH", "recommended_action": "VERIFY_EXPIRY"},
            "EXPIRED": {"severity": "CRITICAL", "recommended_action": "REMOVE_FROM_SHELF"},
            "EXPIRES_TODAY": {
                "severity": "CRITICAL",
                "recommended_action": "LABEL_AND_INSPECT",
            },
            "NEAR_EXPIRY": {"severity": "HIGH", "recommended_action": "APPLY_EXPIRY_LABEL"},
        },
        "labels": {
            "EXPIRES_TODAY": {
                "label_type": "EXPIRES_TODAY",
                "text_template": "HẾT HẠN HÔM NAY - HSD {expiry_date}",
            },
            "NEAR_EXPIRY": {
                "label_type": "NEAR_EXPIRY",
                "text_template": "GẦN HẾT HẠN - Còn {days_to_expiry} ngày - HSD {expiry_date}",
            },
        },
    }


class AlertSourceReaderTests(unittest.TestCase):
    def _copied_source(self) -> Path:
        temporary = tempfile.TemporaryDirectory()
        self.addCleanup(temporary.cleanup)
        target = Path(temporary.name) / "generated"
        shutil.copytree(PROJECT_ROOT / "data" / "generated", target)
        return target

    def _inventory_rows(self, source: Path) -> tuple[list[str], list[dict[str, str]]]:
        with (source / "inventory_lots.csv").open(encoding="utf-8", newline="") as stream:
            reader = csv.DictReader(stream)
            return list(reader.fieldnames or []), list(reader)

    def _write_inventory(
        self, source: Path, fieldnames: list[str], rows: list[dict[str, str]]
    ) -> None:
        with (source / "inventory_lots.csv").open("w", encoding="utf-8", newline="") as stream:
            writer = csv.DictWriter(stream, fieldnames=fieldnames, lineterminator="\n")
            writer.writeheader()
            writer.writerows(rows)

    def test_reads_real_dataset_without_modifying_source_files(self) -> None:
        source = PROJECT_ROOT / "data" / "generated"
        before = file_hashes(source)

        dataset = read_alert_source(source)

        self.assertEqual(len(dataset.products), 230)
        self.assertEqual(len(dataset.lots), 600)
        self.assertEqual(dataset.as_of, "2026-12-10")
        self.assertEqual(set(dataset.source_hashes), {
            "inventory_lots.csv", "manifest.json", "products.csv"
        })
        self.assertEqual(file_hashes(source), before)

    def test_blank_expiry_is_valid_source_data(self) -> None:
        dataset = read_alert_source(PROJECT_ROOT / "data" / "generated")

        self.assertTrue(any(lot.expiry_date is None for lot in dataset.lots))

    def test_rejects_unknown_product_reference(self) -> None:
        source = self._copied_source()
        fields, rows = self._inventory_rows(source)
        rows[0]["product_id"] = "PROD_UNKNOWN"
        self._write_inventory(source, fields, rows)

        with self.assertRaisesRegex(ValueError, "unknown product"):
            read_alert_source(source)

    def test_rejects_duplicate_lot_id(self) -> None:
        source = self._copied_source()
        fields, rows = self._inventory_rows(source)
        rows[1]["lot_id"] = rows[0]["lot_id"]
        self._write_inventory(source, fields, rows)

        with self.assertRaisesRegex(ValueError, "duplicate lot_id"):
            read_alert_source(source)

    def test_rejects_invalid_quantities(self) -> None:
        for value in ("-1", "not-a-number"):
            with self.subTest(value=value):
                source = self._copied_source()
                fields, rows = self._inventory_rows(source)
                rows[0]["quantity_on_hand"] = value
                self._write_inventory(source, fields, rows)

                with self.assertRaisesRegex(ValueError, "quantity_on_hand"):
                    read_alert_source(source)

    def test_rejects_malformed_date(self) -> None:
        source = self._copied_source()
        fields, rows = self._inventory_rows(source)
        rows[0]["expiry_date"] = "10/12/2026"
        self._write_inventory(source, fields, rows)

        with self.assertRaisesRegex(ValueError, "expiry_date"):
            read_alert_source(source)

    def test_rejects_unsupported_status(self) -> None:
        source = self._copied_source()
        fields, rows = self._inventory_rows(source)
        rows[0]["status"] = "SOLD"
        self._write_inventory(source, fields, rows)

        with self.assertRaisesRegex(ValueError, "unsupported status"):
            read_alert_source(source)

    def test_rejects_non_synthetic_source_rows(self) -> None:
        source = self._copied_source()
        fields, rows = self._inventory_rows(source)
        rows[0]["data_origin"] = "LIVE_POS"
        self._write_inventory(source, fields, rows)

        with self.assertRaisesRegex(ValueError, "data_origin.*SYNTHETIC"):
            read_alert_source(source)

    def test_rejects_missing_required_column(self) -> None:
        source = self._copied_source()
        fields, rows = self._inventory_rows(source)
        fields.remove("expiry_date")
        for row in rows:
            row.pop("expiry_date")
        self._write_inventory(source, fields, rows)

        with self.assertRaisesRegex(ValueError, "missing columns.*expiry_date"):
            read_alert_source(source)


class ExpiryPolicyTests(unittest.TestCase):
    def _write_policy(self, payload: dict) -> Path:
        temporary = tempfile.TemporaryDirectory()
        self.addCleanup(temporary.cleanup)
        path = Path(temporary.name) / "expiry_policy.json"
        path.write_text(json.dumps(payload), encoding="utf-8")
        return path

    def test_loads_versioned_three_day_policy(self) -> None:
        policy = load_expiry_policy(PROJECT_ROOT / "config" / "expiry_policy.json")

        self.assertEqual(policy.policy_version, "expiry-alert-v1")
        self.assertEqual(policy.near_expiry_days, 3)
        self.assertEqual(policy.assigned_role, "INVENTORY_STAFF")
        self.assertEqual(set(policy.alerts), {
            "MISSING_EXPIRY", "EXPIRED", "EXPIRES_TODAY", "NEAR_EXPIRY"
        })
        self.assertEqual(set(policy.labels), {"EXPIRES_TODAY", "NEAR_EXPIRY"})

    def test_rejects_non_positive_threshold(self) -> None:
        payload = valid_policy_payload()
        payload["near_expiry_days"] = 0

        with self.assertRaisesRegex(ValueError, "near_expiry_days"):
            load_expiry_policy(self._write_policy(payload))

    def test_rejects_missing_alert_mapping(self) -> None:
        payload = valid_policy_payload()
        del payload["alerts"]["EXPIRED"]

        with self.assertRaisesRegex(ValueError, "alerts must contain"):
            load_expiry_policy(self._write_policy(payload))

    def test_rejects_unsupported_label_mapping(self) -> None:
        payload = valid_policy_payload()
        payload["labels"]["EXPIRED"] = {
            "label_type": "EXPIRED",
            "text_template": "REMOVE",
        }

        with self.assertRaisesRegex(ValueError, "labels must contain"):
            load_expiry_policy(self._write_policy(payload))


if __name__ == "__main__":
    unittest.main()
