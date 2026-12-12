import hashlib
import json
import sys
import tempfile
import unittest
from pathlib import Path


PROJECT_ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(PROJECT_ROOT / "src"))

from retail_ai.cli import main


EXPECTED_FILES = {
    "products.csv",
    "stores.csv",
    "store_staff.csv",
    "inventory_lots.csv",
    "manifest.json",
}


def directory_hashes(directory: Path) -> dict[str, str]:
    return {
        path.name: hashlib.sha256(path.read_bytes()).hexdigest()
        for path in sorted(directory.iterdir())
        if path.is_file()
    }


class CliIntegrationTests(unittest.TestCase):
    def setUp(self) -> None:
        temporary = tempfile.TemporaryDirectory()
        self.addCleanup(temporary.cleanup)
        self.output = Path(temporary.name) / "generated"
        self.arguments = [
            "generate",
            "--config", str(PROJECT_ROOT / "config" / "settings.json"),
            "--product-pool", str(PROJECT_ROOT / "config" / "product_pool.json"),
            "--output", str(self.output),
        ]

    def test_cli_creates_expected_files_and_manifest_totals(self) -> None:
        exit_code = main(self.arguments)

        self.assertEqual(exit_code, 0)
        self.assertEqual({path.name for path in self.output.iterdir()}, EXPECTED_FILES)
        manifest = json.loads((self.output / "manifest.json").read_text(encoding="utf-8"))
        self.assertEqual(manifest["data_origin"], "SYNTHETIC")
        self.assertEqual(manifest["row_counts"], {
            "inventory_lots": 600,
            "products": 230,
            "store_staff": 9,
            "stores": 3,
        })
        self.assertEqual(sum(manifest["expiry_scenario_counts"].values()), 600)
        self.assertEqual(set(manifest["files"]), EXPECTED_FILES - {"manifest.json"})

    def test_rerun_is_byte_identical_and_removes_stale_files(self) -> None:
        self.assertEqual(main(self.arguments), 0)
        first_hashes = directory_hashes(self.output)
        (self.output / "stale.csv").write_text("old data\n", encoding="utf-8")

        self.assertEqual(main(self.arguments), 0)

        self.assertFalse((self.output / "stale.csv").exists())
        self.assertEqual(directory_hashes(self.output), first_hashes)


if __name__ == "__main__":
    unittest.main()
