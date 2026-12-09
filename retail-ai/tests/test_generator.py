import copy
import sys
import unittest
from collections import Counter
from datetime import date
from pathlib import Path


PROJECT_ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(PROJECT_ROOT / "src"))

from retail_ai.distributions import allocate_counts
from retail_ai.generator import generate_dataset
from retail_ai.models import PriceBand
from retail_ai.validation import classify_expiry, validate_dataset


def make_settings() -> dict:
    return {
        "schema_version": 1,
        "dataset_version": "test-v1",
        "seed": 12345,
        "as_of": "2026-12-10",
        "scale": {
            "store_count": 2,
            "staff_per_store": 2,
            "product_count": 3,
            "lots_per_store": 50,
        },
        "expiry_distribution": {
            "missing_expiry": 0.03,
            "expired": 0.05,
            "expires_today": 0.07,
            "near_expiry": 0.25,
            "safe": 0.60,
        },
        "near_expiry_days": {"1": 0.4, "2": 0.35, "3": 0.25},
        "expired_days_ago": {"minimum": 1, "maximum": 30},
        "quantity": {"minimum": 1, "maximum": 20, "zero_quantity_rate": 0.10},
    }


def make_product_pool() -> list[dict]:
    return [
        {
            "template_id": "REF_SHORT",
            "brand": "Fresh Test",
            "name": "Short-life snack",
            "package_size": "1 item",
            "category": "READY_TO_EAT",
            "storage_type": "CHILLED",
            "shelf_life_min_days": 1,
            "shelf_life_max_days": 2,
            "enabled": True,
        },
        {
            "template_id": "REF_MEDIUM",
            "brand": "Daily Test",
            "name": "Medium-life drink",
            "package_size": "350 ml",
            "category": "BEVERAGE",
            "storage_type": "CHILLED",
            "shelf_life_min_days": 5,
            "shelf_life_max_days": 14,
            "enabled": True,
        },
        {
            "template_id": "REF_LONG",
            "brand": "Pantry Test",
            "name": "Long-life seasoning",
            "package_size": "200 g",
            "category": "SEASONING",
            "storage_type": "AMBIENT",
            "shelf_life_min_days": 30,
            "shelf_life_max_days": 180,
            "enabled": True,
        },
    ]


def make_category_economics() -> dict[str, PriceBand]:
    return {
        category: PriceBand(
            band_id=f"TEST_{category}",
            currency="VND",
            price_step_vnd=500,
            unit_cost_min_vnd=5000,
            unit_cost_max_vnd=10000,
            selling_price_min_vnd=15000,
            selling_price_max_vnd=25000,
        )
        for category in ("READY_TO_EAT", "BEVERAGE", "SEASONING")
    }


class GeneratorTests(unittest.TestCase):
    def test_same_seed_produces_equal_dataset(self) -> None:
        first = generate_dataset(make_settings(), make_product_pool(), make_category_economics())
        second = generate_dataset(make_settings(), make_product_pool(), make_category_economics())

        self.assertEqual(first, second)

    def test_generates_configured_row_counts_and_valid_foreign_keys(self) -> None:
        settings = make_settings()
        dataset = generate_dataset(settings, make_product_pool(), make_category_economics())

        self.assertEqual(len(dataset.products), 3)
        self.assertEqual(len(dataset.stores), 2)
        self.assertEqual(len(dataset.store_staff), 4)
        self.assertEqual(len(dataset.inventory_lots), 100)
        validate_dataset(dataset, settings)

        store_ids = {store.store_id for store in dataset.stores}
        product_ids = {product.product_id for product in dataset.products}
        self.assertTrue(all(lot.store_id in store_ids for lot in dataset.inventory_lots))
        self.assertTrue(all(lot.product_id in product_ids for lot in dataset.inventory_lots))

    def test_expiry_scenarios_match_configured_percentages_exactly(self) -> None:
        settings = make_settings()
        dataset = generate_dataset(settings, make_product_pool(), make_category_economics())
        observed = Counter(
            classify_expiry(lot.expiry_date, settings["as_of"], near_expiry_days=3)
            for lot in dataset.inventory_lots
        )

        self.assertEqual(
            dict(observed),
            allocate_counts(len(dataset.inventory_lots), settings["expiry_distribution"]),
        )
        near_days = Counter(
            (date.fromisoformat(lot.expiry_date) - date.fromisoformat(settings["as_of"])).days
            for lot in dataset.inventory_lots
            if classify_expiry(lot.expiry_date, settings["as_of"], near_expiry_days=3) == "near_expiry"
        )
        expected_near = allocate_counts(observed["near_expiry"], settings["near_expiry_days"])
        self.assertEqual(near_days, Counter({int(day): count for day, count in expected_near.items()}))

    def test_dates_respect_as_of_and_product_shelf_life(self) -> None:
        settings = make_settings()
        dataset = generate_dataset(settings, make_product_pool(), make_category_economics())
        as_of = date.fromisoformat(settings["as_of"])
        products = {product.product_id: product for product in dataset.products}

        for lot in dataset.inventory_lots:
            received = date.fromisoformat(lot.received_at)
            self.assertLessEqual(received, as_of)
            if lot.expiry_date is None:
                continue
            expiry = date.fromisoformat(lot.expiry_date)
            product = products[lot.product_id]
            shelf_life = (expiry - received).days
            self.assertLessEqual(received, expiry)
            self.assertGreaterEqual(shelf_life, product.shelf_life_min_days)
            self.assertLessEqual(shelf_life, product.shelf_life_max_days)

    def test_short_shelf_life_product_is_never_assigned_safe_expiry(self) -> None:
        settings = make_settings()
        dataset = generate_dataset(settings, make_product_pool(), make_category_economics())
        short_product = next(product for product in dataset.products if product.template_id == "REF_SHORT")

        short_scenarios = {
            classify_expiry(lot.expiry_date, settings["as_of"], near_expiry_days=3)
            for lot in dataset.inventory_lots
            if lot.product_id == short_product.product_id
        }
        self.assertNotIn("safe", short_scenarios)

    def test_zero_quantity_lots_are_depleted_and_positive_lots_are_active(self) -> None:
        settings = make_settings()
        dataset = generate_dataset(settings, make_product_pool(), make_category_economics())
        zero_count = sum(lot.quantity_on_hand == 0 for lot in dataset.inventory_lots)

        self.assertEqual(zero_count, 10)
        for lot in dataset.inventory_lots:
            expected = "DEPLETED" if lot.quantity_on_hand == 0 else "ACTIVE"
            self.assertEqual(lot.status, expected)

    def test_validation_rejects_broken_foreign_key(self) -> None:
        settings = make_settings()
        dataset = generate_dataset(settings, make_product_pool(), make_category_economics())
        broken = copy.deepcopy(dataset)
        broken.inventory_lots[0].store_id = "STORE_MISSING"

        with self.assertRaisesRegex(ValueError, "unknown store"):
            validate_dataset(broken, settings)

    def test_zero_weight_scenarios_do_not_require_phantom_rows(self) -> None:
        settings = make_settings()
        settings["scale"] = {
            "store_count": 1,
            "staff_per_store": 1,
            "product_count": 1,
            "lots_per_store": 10,
        }
        settings["expiry_distribution"] = {
            "missing_expiry": 0.1,
            "expired": 0.1,
            "expires_today": 0.2,
            "near_expiry": 0.6,
            "safe": 0.0,
        }
        settings["near_expiry_days"] = {"1": 1.0, "2": 0.0}

        dataset = generate_dataset(
            settings,
            [make_product_pool()[0]],
            {"READY_TO_EAT": make_category_economics()["READY_TO_EAT"]},
        )

        self.assertEqual(len(dataset.inventory_lots), 10)
        validate_dataset(dataset, settings)


if __name__ == "__main__":
    unittest.main()
