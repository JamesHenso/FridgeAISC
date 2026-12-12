package com.fridgewise.app.feature.recipe

/** Shared JSON fixtures for `get_recipe_availability` responses (F16_RECIPE_DETAIL.md §5.1). */
object RecipeAvailabilityFixtures {
    const val MATCHED_JSON =
        """
        {
          "recipe_id": "46208a76-3c4a-4ec3-b547-134815b53126",
          "fridge_status": "OK",
          "fridge_id": "b1f7c0de-0000-4000-8000-000000000001",
          "evaluated_on": "2026-11-30",
          "base_servings": 2,
          "servings": 4,
          "servings_scalable": true,
          "summary": { "total": 4, "available": 1, "possibly_available": 1, "insufficient": 1, "missing": 1 },
          "items": [
            { "recipe_ingredient_id": "11111111-1111-4111-8111-111111111111", "ingredient_id": "acbb1910-8d94-4a28-aab4-5a5af1b4cc20", "availability": "AVAILABLE",
              "required_qty_base": 400, "available_qty_base": 500, "missing_qty_base": 0, "base_unit": "g", "expired_in_fridge": false },
            { "recipe_ingredient_id": "22222222-2222-4222-8222-222222222222", "ingredient_id": "739bdb9a-08d9-40fb-ae5c-c13d6778c2bf", "availability": "POSSIBLY_AVAILABLE",
              "required_qty_base": null, "available_qty_base": null, "missing_qty_base": null, "base_unit": null, "expired_in_fridge": false },
            { "recipe_ingredient_id": "33333333-3333-4333-8333-333333333333", "ingredient_id": "5c1d0000-0000-4000-8000-000000000003", "availability": "INSUFFICIENT",
              "required_qty_base": 300, "available_qty_base": 100, "missing_qty_base": 200, "base_unit": "g", "expired_in_fridge": false },
            { "recipe_ingredient_id": "44444444-4444-4444-8444-444444444444", "ingredient_id": "9e0a0000-0000-4000-8000-000000000004", "availability": "MISSING",
              "required_qty_base": 2, "available_qty_base": 0, "missing_qty_base": 2, "base_unit": "pcs", "expired_in_fridge": true }
          ]
        }
        """

    const val NO_ACTIVE_FRIDGE_JSON =
        """
        {
          "recipe_id": "46208a76-3c4a-4ec3-b547-134815b53126",
          "fridge_status": "NO_ACTIVE_FRIDGE",
          "fridge_id": null,
          "evaluated_on": "2026-11-30",
          "base_servings": 2,
          "servings": 2,
          "servings_scalable": true,
          "summary": { "total": 0, "available": 0, "possibly_available": 0, "insufficient": 0, "missing": 0 },
          "items": []
        }
        """

    const val UNKNOWN_AVAILABILITY_JSON =
        """
        {
          "recipe_id": "46208a76-3c4a-4ec3-b547-134815b53126",
          "fridge_status": "OK",
          "fridge_id": "b1f7c0de-0000-4000-8000-000000000001",
          "evaluated_on": "2026-11-30",
          "base_servings": null,
          "servings": null,
          "servings_scalable": false,
          "summary": { "total": 1, "available": 0, "possibly_available": 1, "insufficient": 0, "missing": 0 },
          "items": [
            { "recipe_ingredient_id": "55555555-5555-4555-8555-555555555555", "ingredient_id": "acbb1910-8d94-4a28-aab4-5a5af1b4cc20", "availability": "SOMETHING_NEW",
              "required_qty_base": null, "available_qty_base": null, "missing_qty_base": null, "base_unit": null, "expired_in_fridge": false }
          ]
        }
        """
}
