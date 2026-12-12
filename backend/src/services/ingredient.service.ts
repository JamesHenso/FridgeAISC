import type { CatalogRepository, IngredientSearchItem } from '../models/scan.model.js';

export const DEFAULT_INGREDIENT_SEARCH_LIMIT = 15;
export const MIN_INGREDIENT_SEARCH_LIMIT = 1;
export const MAX_INGREDIENT_SEARCH_LIMIT = 50;

export class IngredientService {
  constructor(private readonly catalogRepository: CatalogRepository) {}

  async search(
    accessToken: string,
    rawQuery: string,
    limit: number = DEFAULT_INGREDIENT_SEARCH_LIMIT,
  ): Promise<IngredientSearchItem[]> {
    const normalizedLimit = Number.isFinite(limit)
      ? Math.trunc(limit)
      : DEFAULT_INGREDIENT_SEARCH_LIMIT;
    const clampedLimit = Math.min(
      MAX_INGREDIENT_SEARCH_LIMIT,
      Math.max(MIN_INGREDIENT_SEARCH_LIMIT, normalizedLimit),
    );
    const trimmedQuery = rawQuery.trim();
    return this.catalogRepository.searchIngredients(accessToken, trimmedQuery, clampedLimit);
  }
}
