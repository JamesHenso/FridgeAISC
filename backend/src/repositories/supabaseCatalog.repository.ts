import type {
  BaseUnit,
  CatalogAlias,
  CatalogIngredient,
  UnitConversionRule,
} from '../models/ocr.model.js';
import type {
  CatalogRepository,
  CatalogSnapshot,
  IngredientSearchItem,
} from '../models/scan.model.js';
import {
  OcrCatalogMatcherService,
  hasVietnameseDiacritics,
  normalizeTextAccentless,
  normalizeTextPreserveAccents,
} from '../services/ocrCatalogMatcher.service.js';
import { AppError } from '../utils/appError.js';
import { type SupabaseHttpConfig, mapSupabaseError } from './supabaseClient.js';

export const DEFAULT_CATALOG_CACHE_TTL_MS = 300_000;
export const CATALOG_PAGE_SIZE = 5000;

const INGREDIENTS_PATH =
  '/rest/v1/ingredients?select=id,name,base_unit,category&is_active=eq.true&order=name.asc';
const ALIASES_PATH =
  '/rest/v1/ingredient_aliases?select=ingredient_id,alias_name,confidence&is_approved=eq.true';
const UNIT_CONVERSIONS_PATH =
  '/rest/v1/unit_conversions?select=ingredient_id,from_unit,to_base_unit,factor,conversion_status';
const RECIPE_INGREDIENTS_PATH = '/rest/v1/recipe_ingredients?select=ingredient_id';

const CONTENT_RANGE_PATTERN = /^(?:items\s+)?(\d+)-(\d+)\/(\d+|\*)$/i;

interface IngredientRow {
  id: string;
  name: string;
  base_unit: BaseUnit;
  category: string;
}

interface IngredientAliasRow {
  ingredient_id: string;
  alias_name: string;
  confidence: number | string;
}

interface UnitConversionRow {
  ingredient_id: string | null;
  from_unit: string;
  to_base_unit: BaseUnit;
  factor: number | string;
  conversion_status: 'EXACT' | 'ESTIMATED';
}

interface RecipeIngredientRow {
  ingredient_id: string | null;
}

interface NormalizedAliasEntry {
  readonly acc: string;
  readonly noAcc: string;
}

interface SearchableIngredient {
  readonly item: IngredientSearchItem;
  readonly accName: string;
  readonly noAccName: string;
  readonly aliases: readonly NormalizedAliasEntry[];
}

interface CachedCatalogState {
  readonly snapshot: CatalogSnapshot;
  readonly matcher: OcrCatalogMatcherService;
  readonly byId: ReadonlyMap<string, IngredientSearchItem>;
  readonly topByRecipeCount: readonly IngredientSearchItem[];
  readonly searchableIngredients: readonly SearchableIngredient[];
}

export interface SupabaseCatalogRepositoryOptions {
  readonly ttlMs?: number;
  readonly now?: () => number;
  readonly fetchImpl?: typeof fetch;
}

interface ParsedContentRange {
  readonly start: number;
  readonly end: number;
  readonly total: number | null;
}

function parseContentRange(header: string | null): ParsedContentRange | null {
  if (!header) return null;
  const match = CONTENT_RANGE_PATTERN.exec(header.trim());
  if (!match) return null;

  const start = Number(match[1]);
  const end = Number(match[2]);
  const totalPart = match[3];
  const total = totalPart === '*' ? null : Number(totalPart);

  if (!Number.isFinite(start) || !Number.isFinite(end)) return null;
  if (total !== null && !Number.isFinite(total)) return null;

  return { start, end, total };
}

function toFiniteNumber(value: number | string, fallback: number): number {
  const numeric = typeof value === 'number' ? value : Number(value);
  return Number.isFinite(numeric) ? numeric : fallback;
}

function scoreDirectMatch(
  entry: SearchableIngredient,
  accQuery: string,
  noAccQuery: string,
  queryHasDiacritics: boolean,
): number {
  let tier = 0;

  if (queryHasDiacritics) {
    if (entry.accName === accQuery) {
      tier = 100;
    } else if (noAccQuery && entry.noAccName === noAccQuery) {
      tier = 90;
    } else if (accQuery && entry.accName.startsWith(accQuery)) {
      tier = 60;
    } else if (noAccQuery && entry.noAccName.startsWith(noAccQuery)) {
      tier = 50;
    } else if (accQuery && entry.accName.includes(accQuery)) {
      tier = 30;
    } else if (noAccQuery && entry.noAccName.includes(noAccQuery)) {
      tier = 25;
    }
  } else {
    if (entry.noAccName === noAccQuery) {
      tier = 100;
    } else if (noAccQuery && entry.noAccName.startsWith(noAccQuery)) {
      tier = 60;
    } else if (noAccQuery && entry.noAccName.includes(noAccQuery)) {
      tier = 30;
    }
  }

  for (const alias of entry.aliases) {
    let aliasTier = 0;
    if (queryHasDiacritics) {
      if (alias.acc === accQuery) {
        aliasTier = 80;
      } else if (noAccQuery && alias.noAcc === noAccQuery) {
        aliasTier = 70;
      } else if (accQuery && alias.acc.startsWith(accQuery)) {
        aliasTier = 45;
      } else if (noAccQuery && alias.noAcc.startsWith(noAccQuery)) {
        aliasTier = 40;
      } else if (accQuery && alias.acc.includes(accQuery)) {
        aliasTier = 20;
      } else if (noAccQuery && alias.noAcc.includes(noAccQuery)) {
        aliasTier = 15;
      }
    } else {
      if (alias.noAcc === noAccQuery) {
        aliasTier = 80;
      } else if (noAccQuery && alias.noAcc.startsWith(noAccQuery)) {
        aliasTier = 45;
      } else if (noAccQuery && alias.noAcc.includes(noAccQuery)) {
        aliasTier = 20;
      }
    }

    if (aliasTier > tier) {
      tier = aliasTier;
    }
  }

  return tier;
}

/**
 * Loads read-only catalog data (ingredients, aliases, unit rules, recipe counts)
 * from PostgREST using the caller's Supabase JWT, caches it in-memory with TTL
 * and in-flight deduplication, and serves Vietnamese ingredient search.
 */
export class SupabaseCatalogRepository implements CatalogRepository {
  private readonly ttlMs: number;
  private readonly customNow?: () => number;
  private readonly customFetch?: typeof fetch;
  private cache: CachedCatalogState | null = null;
  private inFlightLoad: Promise<CachedCatalogState> | null = null;

  constructor(
    private readonly config: SupabaseHttpConfig,
    options: SupabaseCatalogRepositoryOptions = {},
  ) {
    this.ttlMs = options.ttlMs ?? DEFAULT_CATALOG_CACHE_TTL_MS;
    this.customNow = options.now;
    this.customFetch = options.fetchImpl;
  }

  async getCatalog(accessToken: string): Promise<CatalogSnapshot> {
    const state = await this.getCatalogState(accessToken);
    return state.snapshot;
  }

  async searchIngredients(
    accessToken: string,
    query: string,
    limit: number,
  ): Promise<IngredientSearchItem[]> {
    const safeLimit = Math.max(0, Math.trunc(limit));
    if (safeLimit === 0) {
      return [];
    }

    const state = await this.getCatalogState(accessToken);
    const cleanQuery = query.trim();
    if (!cleanQuery) {
      return state.topByRecipeCount.slice(0, safeLimit);
    }

    const accQuery = normalizeTextPreserveAccents(cleanQuery);
    const noAccQuery = normalizeTextAccentless(cleanQuery);
    if (!accQuery && !noAccQuery) {
      return [];
    }

    const queryHasDiacritics = hasVietnameseDiacritics(cleanQuery);
    const scoredById = new Map<
      string,
      { item: IngredientSearchItem; tier: number; fuzzyScore: number }
    >();

    for (const entry of state.searchableIngredients) {
      const tier = scoreDirectMatch(entry, accQuery, noAccQuery, queryHasDiacritics);
      if (tier > 0) {
        scoredById.set(entry.item.id, {
          item: entry.item,
          tier,
          fuzzyScore: 0,
        });
      }
    }

    const fuzzyMatch = state.matcher.match(cleanQuery, Math.max(1, safeLimit) * 2);
    for (const candidate of fuzzyMatch.candidates) {
      if (scoredById.has(candidate.ingredientId)) continue;
      const item = state.byId.get(candidate.ingredientId);
      if (!item) continue;
      scoredById.set(item.id, {
        item,
        tier: 10,
        fuzzyScore: candidate.score,
      });
    }

    return [...scoredById.values()]
      .sort((a, b) => {
        if (b.tier !== a.tier) return b.tier - a.tier;
        if (a.tier === 10 && b.fuzzyScore !== a.fuzzyScore) {
          return b.fuzzyScore - a.fuzzyScore;
        }
        if (b.item.recipe_count !== a.item.recipe_count) {
          return b.item.recipe_count - a.item.recipe_count;
        }
        if (a.item.name.length !== b.item.name.length) {
          return a.item.name.length - b.item.name.length;
        }
        return a.item.name.localeCompare(b.item.name, 'vi');
      })
      .slice(0, safeLimit)
      .map((entry) => entry.item);
  }

  private now(): number {
    return this.customNow ? this.customNow() : Date.now();
  }

  private async getCatalogState(accessToken: string): Promise<CachedCatalogState> {
    const currentMs = this.now();
    if (this.cache !== null && currentMs - this.cache.snapshot.loadedAtMs < this.ttlMs) {
      return this.cache;
    }

    this.cache = null;

    if (this.inFlightLoad !== null) {
      return this.inFlightLoad;
    }

    const loadPromise = this.fetchCatalogState(accessToken)
      .then((loaded) => {
        this.cache = loaded;
        return loaded;
      })
      .finally(() => {
        if (this.inFlightLoad === loadPromise) {
          this.inFlightLoad = null;
        }
      });

    this.inFlightLoad = loadPromise;
    return loadPromise;
  }

  private async fetchCatalogState(accessToken: string): Promise<CachedCatalogState> {
    const [ingredientRows, aliasRows, unitRows, recipeIngredientRows] = await Promise.all([
      this.fetchPaginatedRows<IngredientRow>(accessToken, INGREDIENTS_PATH),
      this.fetchPaginatedRows<IngredientAliasRow>(accessToken, ALIASES_PATH),
      this.fetchPaginatedRows<UnitConversionRow>(accessToken, UNIT_CONVERSIONS_PATH),
      this.fetchPaginatedRows<RecipeIngredientRow>(accessToken, RECIPE_INGREDIENTS_PATH),
    ]);

    const recipeCounts = new Map<string, number>();
    for (const row of recipeIngredientRows) {
      if (!row.ingredient_id) continue;
      recipeCounts.set(row.ingredient_id, (recipeCounts.get(row.ingredient_id) ?? 0) + 1);
    }

    const ingredients: CatalogIngredient[] = ingredientRows.map((row) => ({
      id: row.id,
      name: row.name,
      baseUnit: row.base_unit,
      category: row.category,
      recipeCount: recipeCounts.get(row.id) ?? 0,
    }));

    const aliases: CatalogAlias[] = aliasRows.map((row) => ({
      ingredientId: row.ingredient_id,
      aliasName: row.alias_name,
      confidence: toFiniteNumber(row.confidence, 1),
    }));

    const unitRules: UnitConversionRule[] = unitRows.map((row) => ({
      ingredientId: row.ingredient_id,
      fromUnit: row.from_unit,
      toBaseUnit: row.to_base_unit,
      factor: toFiniteNumber(row.factor, 1),
      conversionStatus: row.conversion_status,
    }));

    const snapshot: CatalogSnapshot = {
      ingredients,
      aliases,
      unitRules,
      loadedAtMs: this.now(),
    };

    const matcher = new OcrCatalogMatcherService(ingredients, aliases);

    const aliasesByIngredient = new Map<string, NormalizedAliasEntry[]>();
    for (const alias of aliases) {
      const acc = normalizeTextPreserveAccents(alias.aliasName);
      const noAcc = normalizeTextAccentless(alias.aliasName);
      if (!acc && !noAcc) continue;
      const list = aliasesByIngredient.get(alias.ingredientId) ?? [];
      list.push({ acc, noAcc });
      aliasesByIngredient.set(alias.ingredientId, list);
    }

    const byId = new Map<string, IngredientSearchItem>();
    const searchableIngredients: SearchableIngredient[] = [];
    const searchItems: IngredientSearchItem[] = [];

    for (const ing of ingredients) {
      const item: IngredientSearchItem = {
        id: ing.id,
        name: ing.name,
        category: ing.category,
        base_unit: ing.baseUnit,
        recipe_count: ing.recipeCount,
      };
      byId.set(ing.id, item);
      searchItems.push(item);
      searchableIngredients.push({
        item,
        accName: normalizeTextPreserveAccents(ing.name),
        noAccName: normalizeTextAccentless(ing.name),
        aliases: aliasesByIngredient.get(ing.id) ?? [],
      });
    }

    const topByRecipeCount = [...searchItems].sort((a, b) => {
      if (b.recipe_count !== a.recipe_count) {
        return b.recipe_count - a.recipe_count;
      }
      return a.name.localeCompare(b.name, 'vi');
    });

    return {
      snapshot,
      matcher,
      byId,
      topByRecipeCount,
      searchableIngredients,
    };
  }

  private async fetchPaginatedRows<TRow>(accessToken: string, path: string): Promise<TRow[]> {
    const baseUrl = this.config.supabaseUrl.replace(/\/+$/, '');
    const url = `${baseUrl}${path}`;
    const fetchFn = this.customFetch ?? fetch;
    const allRows: TRow[] = [];

    let start = 0;
    while (true) {
      const end = start + CATALOG_PAGE_SIZE - 1;
      let response: Response;
      try {
        response = await fetchFn(url, {
          method: 'GET',
          headers: {
            apikey: this.config.supabaseAnonKey,
            Authorization: `Bearer ${accessToken}`,
            Accept: 'application/json',
            Prefer: 'count=exact',
            Range: `${start}-${end}`,
            'Range-Unit': 'items',
          },
        });
      } catch (cause) {
        throw AppError.serviceUnavailable('Không thể kết nối tới Supabase', {
          cause: cause instanceof Error ? cause.message : 'network_error',
        });
      }

      if (response.status === 416 && start > 0) {
        break;
      }

      const text = await response.text();
      let parsed: unknown = null;
      if (text.length > 0) {
        try {
          parsed = JSON.parse(text);
        } catch {
          parsed = { message: text };
        }
      }

      if (!response.ok) {
        throw mapSupabaseError(response.status, parsed);
      }

      if (!Array.isArray(parsed)) {
        throw AppError.serviceUnavailable('Dữ liệu catalog từ Supabase không hợp lệ');
      }

      const rows = parsed as TRow[];
      allRows.push(...rows);

      if (rows.length === 0) {
        break;
      }

      const contentRange = parseContentRange(response.headers.get('content-range'));
      if (!contentRange) {
        break;
      }

      if (contentRange.total !== null) {
        if (contentRange.end + 1 < contentRange.total) {
          start = contentRange.end + 1;
          continue;
        }
        break;
      }

      if (rows.length >= CATALOG_PAGE_SIZE) {
        start = contentRange.end + 1;
        continue;
      }
      break;
    }

    return allRows;
  }
}
