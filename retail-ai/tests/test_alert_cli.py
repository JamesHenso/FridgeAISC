import csv
import hashlib
import json
import shutil
import sys
import tempfile
import unittest
from collections import Counter
from pathlib import Path


PROJECT_ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(PROJECT_ROOT / "src"))

from retail_ai.cli import main


EXPECTED_FILES = {"expiry_alerts.csv", "label_tasks.csv", "manifest.json"}


def file_hashes(directory: Path) -> dict[str, str]:
    return {
        path.name: hashlib.sha256(path.read_bytes()).hexdigest()
        for path in sorted(directory.iterdir())
        if path.is_file()
    }


def csv_rows(path: Path) -> list[dict[str, str]]:
    with path.open(encoding="utf-8", newline="") as stream:
        return list(csv.DictReader(stream))


class AlertCliIntegrationTests(unittest.TestCase):
    def setUp(self) -> None:
        temporary = tempfile.TemporaryDirectory()
        self.addCleanup(temporary.cleanup)
        self.root = Path(temporary.name)
        self.source = PROJECT_ROOT / "data" / "generated"
        self.policy = PROJECT_ROOT / "config" / "expiry_policy.json"
        self.output = self.root / "alerts"
        self.arguments = [
            "alerts",
            "--input", str(self.source),
            "--policy", str(self.policy),
            "--output", str(self.output),
        ]

    def test_cli_writes_alerts_tasks_and_manifest_without_changing_sources(self) -> None:
        source_before = file_hashes(self.source)

        exit_code = main(self.arguments)

        self.assertEqual(exit_code, 0)
        self.assertEqual({path.name for path in self.output.iterdir()}, EXPECTED_FILES)
        self.assertEqual(file_hashes(self.source), source_before)
        alerts = csv_rows(self.output / "expiry_alerts.csv")
        tasks = csv_rows(self.output / "label_tasks.csv")
        manifest = json.loads((self.output / "manifest.json").read_text(encoding="utf-8"))
        self.assertEqual(len(alerts), 237)
        self.assertEqual(len(tasks), 190)
        self.assertEqual(Counter(row["alert_type"] for row in alerts), {
            "EXPIRED": 30,
            "EXPIRES_TODAY": 42,
            "MISSING_EXPIRY": 17,
            "NEAR_EXPIRY": 148,
        })
        alert_ids = {row["alert_id"] for row in alerts}
        self.assertTrue(all(row["alert_id"] in alert_ids for row in tasks))
        self.assertEqual({row["label_type"] for row in tasks}, {"EXPIRES_TODAY", "NEAR_EXPIRY"})
        self.assertTrue(all(row["data_origin"] == "SYNTHETIC" for row in alerts + tasks))
        self.assertEqual(manifest["row_counts"], {"expiry_alerts": 237, "label_tasks": 190})
        self.assertEqual(manifest["alert_type_counts"], {
            "EXPIRED": 30,
            "EXPIRES_TODAY": 42,
            "MISSING_EXPIRY": 17,
            "NEAR_EXPIRY": 148,
        })
        self.assertEqual(manifest["policy_sha256"], hashlib.sha256(self.policy.read_bytes()).hexdigest())
        self.assertEqual(set(manifest["files"]), {"expiry_alerts.csv", "label_tasks.csv"})

    def test_rerun_is_byte_identical_and_removes_stale_files(self) -> None:
        self.assertEqual(main(self.arguments), 0)
        first_hashes = file_hashes(self.output)
        (self.output / "stale.csv").write_text("stale\n", encoding="utf-8")

        self.assertEqual(main(self.arguments), 0)

        self.assertEqual(file_hashes(self.output), first_hashes)
        self.assertFalse((self.output / "stale.csv").exists())

    def test_invalid_source_does_not_replace_existing_output(self) -> None:
        copied_source = self.root / "corrupt-source"
        shutil.copytree(self.source, copied_source)
        inventory_path = copied_source / "inventory_lots.csv"
        rows = csv_rows(inventory_path)
        rows[0]["product_id"] = "PROD_UNKNOWN"
        with inventory_path.open("w", encoding="utf-8", newline="") as stream:
            writer = csv.DictWriter(stream, fieldnames=list(rows[0]), lineterminator="\n")
            writer.writeheader()
            writer.writerows(rows)
        self.output.mkdir()
        sentinel = self.output / "keep.txt"
        sentinel.write_text("existing output\n", encoding="utf-8")

        with self.assertRaisesRegex(ValueError, "unknown product"):
            main([
                "alerts",
                "--input", str(copied_source),
                "--policy", str(self.policy),
                "--output", str(self.output),
            ])

        self.assertEqual(sentinel.read_text(encoding="utf-8"), "existing output\n")
        self.assertEqual({path.name for path in self.output.iterdir()}, {"keep.txt"})

    def test_rejects_output_inside_source_directory(self) -> None:
        source_before = file_hashes(self.source)

        with self.assertRaisesRegex(ValueError, "output.*source"):
            main([
                "alerts",
                "--input", str(self.source),
                "--policy", str(self.policy),
                "--output", str(self.source / "alerts"),
            ])

        self.assertEqual(file_hashes(self.source), source_before)
        self.assertFalse((self.source / "alerts").exists())


if __name__ == "__main__":
    unittest.main()
