import json
import sys
import tempfile
import unittest
from pathlib import Path


PROJECT_ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(PROJECT_ROOT / "src"))

from retail_ai.config import load_product_pool, load_settings
from retail_ai.distributions import allocate_counts


class DistributionTests(unittest.TestCase):
    def test_largest_remainder_preserves_total(self) -> None:
        self.assertEqual(
            allocate_counts(7, {"a": 0.5, "b": 0.3, "c": 0.2}),
            {"a": 4, "b": 2, "c": 1},
        )

    def test_rejects_weights_that_do_not_sum_to_one(self) -> None:
        with self.assertRaisesRegex(ValueError, "sum to 1"):
            allocate_counts(10, {"a": 0.7, "b": 0.2})


class ConfigTests(unittest.TestCase):
    def _write_json(self, payload: object) -> Path:
        directory = tempfile.TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        path = Path(directory.name) / "input.json"
        path.write_text(json.dumps(payload), encoding="utf-8")
        return path

    def test_loads_valid_settings(self) -> None:
        path = self._write_json({
            "seed": 42,
            "as_of": "2026-12-10",
            "scale": {
                "store_count": 3,
                "staff_per_store": 2,
                "product_count": 10,
                "lots_per_store": 20,
            },
            "expiry_distribution": {
                "missing_expiry": 0.03,
                "expired": 0.05,
                "expires_today": 0.07,
                "near_expiry": 0.25,
                "safe": 0.60,
            },
            "near_expiry_days": {"1": 0.4, "2": 0.35, "3": 0.25},
            "quantity": {"minimum": 1, "maximum": 30, "zero_quantity_rate": 0.03},
        })

        settings = load_settings(path)

        self.assertEqual(settings["seed"], 42)
        self.assertEqual(settings["scale"]["lots_per_store"], 20)

    def test_rejects_invalid_settings_distribution(self) -> None:
        path = self._write_json({
            "seed": 42,
            "as_of": "2026-12-10",
            "scale": {
                "store_count": 1,
                "staff_per_store": 1,
                "product_count": 1,
                "lots_per_store": 1,
            },
            "expiry_distribution": {
                "missing_expiry": 0.03,
                "expired": 0.05,
                "expires_today": 0.07,
                "near_expiry": 0.25,
                "safe": 0.50,
            },
            "near_expiry_days": {"1": 1.0},
            "quantity": {"minimum": 1, "maximum": 1, "zero_quantity_rate": 0.0},
        })

        with self.assertRaisesRegex(ValueError, "expiry_distribution.*sum to 1"):
            load_settings(path)

    def test_loads_reviewed_product_pool(self) -> None:
        products = load_product_pool(PROJECT_ROOT / "config" / "product_pool.json")

        self.assertGreaterEqual(len(products), 200)
        self.assertEqual(products[0]["template_id"], "REF_0001")

    def test_rejects_invalid_product_shelf_life(self) -> None:
        path = self._write_json({
            "schema_version": 1,
            "products": [{
                "template_id": "REF_BAD",
                "brand": "Example",
                "name": "Example product",
                "package_size": "1 item",
                "category": "EXAMPLE",
                "storage_type": "AMBIENT",
                "shelf_life_min_days": 10,
                "shelf_life_max_days": 5,
                "enabled": True,
            }],
        })

        with self.assertRaisesRegex(ValueError, "shelf-life"):
            load_product_pool(path)


if __name__ == "__main__":
    unittest.main()
