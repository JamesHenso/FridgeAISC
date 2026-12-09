import csv
import json
import sys
import tempfile
import unittest
from pathlib import Path


PROJECT_ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(PROJECT_ROOT / "src"))

from retail_ai.config import load_category_economics
from retail_ai.generator import generate_dataset
from retail_ai.writers import write_dataset

from test_generator import make_product_pool, make_settings


class ProductEconomicsTests(unittest.TestCase):
    def _economics_path(self, payload: dict) -> Path:
        temporary = tempfile.TemporaryDirectory()
        self.addCleanup(temporary.cleanup)
        path = Path(temporary.name) / "category_economics.json"
        path.write_text(json.dumps(payload), encoding="utf-8")
        return path

    def _economics_payload(self) -> dict:
        return {
            "schema_version": 1,
            "currency": "VND",
            "price_step_vnd": 500,
            "bands": [
                {
                    "band_id": "SHORT_LIFE",
                    "categories": ["READY_TO_EAT"],
                    "unit_cost_min_vnd": 10000,
                    "unit_cost_max_vnd": 15000,
                    "selling_price_min_vnd": 20000,
                    "selling_price_max_vnd": 30000,
                },
                {
                    "band_id": "DRINK",
                    "categories": ["BEVERAGE"],
                    "unit_cost_min_vnd": 5000,
                    "unit_cost_max_vnd": 10000,
                    "selling_price_min_vnd": 15000,
                    "selling_price_max_vnd": 25000,
                },
                {
                    "band_id": "PANTRY",
                    "categories": ["SEASONING"],
                    "unit_cost_min_vnd": 10000,
                    "unit_cost_max_vnd": 20000,
                    "selling_price_min_vnd": 25000,
                    "selling_price_max_vnd": 40000,
                },
            ],
        }

    def test_loads_complete_category_price_bands(self) -> None:
        economics = load_category_economics(self._economics_path(self._economics_payload()))

        self.assertEqual(set(economics), {"READY_TO_EAT", "BEVERAGE", "SEASONING"})
        self.assertEqual(economics["READY_TO_EAT"].currency, "VND")
        self.assertEqual(economics["READY_TO_EAT"].price_step_vnd, 500)
        self.assertEqual(economics["READY_TO_EAT"].unit_cost_min_vnd, 10000)
        self.assertEqual(economics["READY_TO_EAT"].selling_price_max_vnd, 30000)

    def test_rejects_overlapping_categories_and_unsafe_price_ranges(self) -> None:
        duplicate = self._economics_payload()
        duplicate["bands"][1]["categories"].append("READY_TO_EAT")
        with self.assertRaisesRegex(ValueError, "duplicate category"):
            load_category_economics(self._economics_path(duplicate))

        unsafe = self._economics_payload()
        unsafe["bands"][0]["selling_price_min_vnd"] = 15000
        with self.assertRaisesRegex(ValueError, "selling price.*unit cost"):
            load_category_economics(self._economics_path(unsafe))

    def test_generation_is_deterministic_and_prices_have_positive_margin(self) -> None:
        economics = load_category_economics(self._economics_path(self._economics_payload()))

        first = generate_dataset(make_settings(), make_product_pool(), economics)
        second = generate_dataset(make_settings(), make_product_pool(), economics)

        self.assertEqual(first, second)
        self.assertTrue(all(product.unit_cost > 0 for product in first.products))
        self.assertTrue(all(product.selling_price > product.unit_cost for product in first.products))
        self.assertEqual(
            [(p.template_id, p.unit_cost, p.selling_price) for p in first.products],
            [(p.template_id, p.unit_cost, p.selling_price) for p in second.products],
        )

    def test_generation_rejects_a_product_category_without_economics(self) -> None:
        economics = load_category_economics(self._economics_path(self._economics_payload()))
        del economics["SEASONING"]

        with self.assertRaisesRegex(ValueError, "missing category economics.*SEASONING"):
            generate_dataset(make_settings(), make_product_pool(), economics)

    def test_products_csv_contains_integer_vnd_economics(self) -> None:
        economics = load_category_economics(self._economics_path(self._economics_payload()))
        dataset = generate_dataset(make_settings(), make_product_pool(), economics)
        temporary = tempfile.TemporaryDirectory()
        self.addCleanup(temporary.cleanup)
        output = Path(temporary.name) / "generated"

        write_dataset(dataset, make_settings(), output)

        with (output / "products.csv").open(encoding="utf-8", newline="") as stream:
            rows = list(csv.DictReader(stream))
        self.assertEqual(len(rows), 3)
        self.assertIn("unit_cost", rows[0])
        self.assertIn("selling_price", rows[0])
        self.assertTrue(all(int(row["selling_price"]) > int(row["unit_cost"]) > 0 for row in rows))


if __name__ == "__main__":
    unittest.main()
