import { describe, expect, it, vi } from 'vitest';
import type { CatalogRepository, IngredientSearchItem } from '../../../src/models/scan.model.js';
import {
  DEFAULT_CATALOG_CACHE_TTL_MS,
  SupabaseCatalogRepository,
} from '../../../src/repositories/supabaseCatalog.repository.js';
import { IngredientService } from '../../../src/services/ingredient.service.js';
import { AppError, ERROR_CODES } from '../../../src/utils/appError.js';

const TEST_CONFIG = {
  supabaseUrl: 'https://project-ref.supabase.co',
  supabaseAnonKey: 'anon-key-test',
};

interface IngredientRow {
  id: string;
  name: string;
  base_unit: 'g' | 'ml' | 'pcs';
  category: string;
}

interface AliasRow {
  ingredient_id: string;
  alias_name: string;
  confidence: number;
}

interface UnitConversionRow {
  ingredient_id: string | null;
  from_unit: string;
  to_base_unit: 'g' | 'ml' | 'pcs';
  factor: number;
  conversion_status: 'EXACT' | 'ESTIMATED';
}

interface RecipeIngredientRow {
  ingredient_id: string;
}

function jsonResponse(body: unknown, status = 200, headers: Record<string, string> = {}): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: {
      'Content-Type': 'application/json',
      ...headers,
    },
  });
}

function createSampleCatalogData(): {
  ingredients: IngredientRow[];
  aliases: AliasRow[];
  unitConversions: UnitConversionRow[];
  recipeIngredients: RecipeIngredientRow[];
} {
  const ingredients: IngredientRow[] = [
    { id: 'ing-ca-chua', name: 'Cà chua', base_unit: 'g', category: 'Rau củ' },
    { id: 'ing-ca-chua-bi', name: 'Cà chua bi', base_unit: 'g', category: 'Rau củ' },
    { id: 'ing-sot-ca-chua', name: 'Sốt cà chua', base_unit: 'ml', category: 'Gia vị & nước chấm' },
    { id: 'ing-ca-rot', name: 'Cà rốt', base_unit: 'g', category: 'Rau củ' },
    { id: 'ing-ca-hoi', name: 'Cá hồi', base_unit: 'g', category: 'Hải sản' },
    { id: 'ing-dua', name: 'Dứa', base_unit: 'g', category: 'Trái cây' },
    { id: 'ing-thom-ngon', name: 'Thơm lừng', base_unit: 'g', category: 'Gia vị & nước chấm' },
    { id: 'ing-thit-ba-chi', name: 'Thịt ba chỉ', base_unit: 'g', category: 'Thịt' },
    { id: 'ing-thit-ba-chi-cuon', name: 'Thịt ba chỉ cuộn', base_unit: 'g', category: 'Thịt' },
    { id: 'ing-sua-chua', name: 'Sữa chua', base_unit: 'ml', category: 'Sữa & chế phẩm' },
  ];

  const aliases: AliasRow[] = [
    { ingredient_id: 'ing-dua', alias_name: 'Thơm', confidence: 0.98 },
    { ingredient_id: 'ing-dua', alias_name: 'Khóm', confidence: 0.95 },
    { ingredient_id: 'ing-sua-chua', alias_name: 'Yaourt', confidence: 0.95 },
    { ingredient_id: 'ing-ca-rot', alias_name: 'Củ cải đỏ', confidence: 0.92 },
  ];

  const unitConversions: UnitConversionRow[] = [
    {
      ingredient_id: null,
      from_unit: 'kg',
      to_base_unit: 'g',
      factor: 1000,
      conversion_status: 'EXACT',
    },
    {
      ingredient_id: 'ing-ca-chua',
      from_unit: 'quả',
      to_base_unit: 'g',
      factor: 150,
      conversion_status: 'ESTIMATED',
    },
  ];

  const recipeIngredients: RecipeIngredientRow[] = [
    // Cà chua: 5
    { ingredient_id: 'ing-ca-chua' },
    { ingredient_id: 'ing-ca-chua' },
    { ingredient_id: 'ing-ca-chua' },
    { ingredient_id: 'ing-ca-chua' },
    { ingredient_id: 'ing-ca-chua' },
    // Cá hồi: 4
    { ingredient_id: 'ing-ca-hoi' },
    { ingredient_id: 'ing-ca-hoi' },
    { ingredient_id: 'ing-ca-hoi' },
    { ingredient_id: 'ing-ca-hoi' },
    // Cà rốt: 3
    { ingredient_id: 'ing-ca-rot' },
    { ingredient_id: 'ing-ca-rot' },
    { ingredient_id: 'ing-ca-rot' },
    // Thịt ba chỉ: 3
    { ingredient_id: 'ing-thit-ba-chi' },
    { ingredient_id: 'ing-thit-ba-chi' },
    { ingredient_id: 'ing-thit-ba-chi' },
    // Thịt ba chỉ cuộn: 1
    { ingredient_id: 'ing-thit-ba-chi-cuon' },
    // Sữa chua: 2
    { ingredient_id: 'ing-sua-chua' },
    { ingredient_id: 'ing-sua-chua' },
    // Sốt cà chua: 2
    { ingredient_id: 'ing-sot-ca-chua' },
    { ingredient_id: 'ing-sot-ca-chua' },
    // Thơm lừng: 6 (higher recipe count than Dứa to prove alias exact > prefix)
    { ingredient_id: 'ing-thom-ngon' },
    { ingredient_id: 'ing-thom-ngon' },
    { ingredient_id: 'ing-thom-ngon' },
    { ingredient_id: 'ing-thom-ngon' },
    { ingredient_id: 'ing-thom-ngon' },
    { ingredient_id: 'ing-thom-ngon' },
    // Cà chua bi: 1
    { ingredient_id: 'ing-ca-chua-bi' },
    // Dứa: 1
    { ingredient_id: 'ing-dua' },
  ];

  return { ingredients, aliases, unitConversions, recipeIngredients };
}

function createCatalogMockFetch(data = createSampleCatalogData()): {
  fetchImpl: typeof fetch;
  calls: Array<{ url: string; headers: Record<string, string> }>;
} {
  const calls: Array<{ url: string; headers: Record<string, string> }> = [];

  const fetchImpl: typeof fetch = vi.fn(async (input, init) => {
    const url = String(input);
    const headers = (init?.headers ?? {}) as Record<string, string>;
    calls.push({ url, headers });

    if (url.includes('/rest/v1/ingredients?')) {
      return jsonResponse(data.ingredients, 200, {
        'Content-Range': `0-${data.ingredients.length - 1}/${data.ingredients.length}`,
      });
    }
    if (url.includes('/rest/v1/ingredient_aliases?')) {
      return jsonResponse(data.aliases, 200, {
        'Content-Range': `0-${data.aliases.length - 1}/${data.aliases.length}`,
      });
    }
    if (url.includes('/rest/v1/unit_conversions?')) {
      return jsonResponse(data.unitConversions, 200, {
        'Content-Range': `0-${data.unitConversions.length - 1}/${data.unitConversions.length}`,
      });
    }
    if (url.includes('/rest/v1/recipe_ingredients?')) {
      return jsonResponse(data.recipeIngredients, 200, {
        'Content-Range': `0-${data.recipeIngredients.length - 1}/${data.recipeIngredients.length}`,
      });
    }

    return jsonResponse({ message: `Unexpected path: ${url}` }, 404);
  });

  return { fetchImpl, calls };
}

describe('SupabaseCatalogRepository', () => {
  it('loads active ingredients, approved aliases, unit conversions, and recipe_ingredients counts in parallel with Range: 0-4999 header and caches within TTL', async () => {
    let nowMs = 1_000_000;
    const { fetchImpl, calls } = createCatalogMockFetch();
    const repo = new SupabaseCatalogRepository(TEST_CONFIG, {
      ttlMs: DEFAULT_CATALOG_CACHE_TTL_MS,
      now: () => nowMs,
      fetchImpl,
    });

    const snapshot1 = await repo.getCatalog('user-jwt-1');
    expect(calls).toHaveLength(4);

    for (const call of calls) {
      expect(call.headers['apikey']).toBe(TEST_CONFIG.supabaseAnonKey);
      expect(call.headers['Authorization']).toBe('Bearer user-jwt-1');
      expect(call.headers['Accept']).toBe('application/json');
      expect(call.headers['Prefer']).toBe('count=exact');
      expect(call.headers['Range']).toBe('0-4999');
      expect(call.headers['Range-Unit']).toBe('items');
    }

    const requestedUrls = calls.map((c) => c.url);
    expect(requestedUrls).toContain(
      'https://project-ref.supabase.co/rest/v1/ingredients?select=id,name,base_unit,category&is_active=eq.true&order=name.asc',
    );
    expect(requestedUrls).toContain(
      'https://project-ref.supabase.co/rest/v1/ingredient_aliases?select=ingredient_id,alias_name,confidence&is_approved=eq.true',
    );
    expect(requestedUrls).toContain(
      'https://project-ref.supabase.co/rest/v1/unit_conversions?select=ingredient_id,from_unit,to_base_unit,factor,conversion_status',
    );
    expect(requestedUrls).toContain(
      'https://project-ref.supabase.co/rest/v1/recipe_ingredients?select=ingredient_id',
    );

    expect(snapshot1.ingredients).toHaveLength(10);
    expect(snapshot1.ingredients.find((i) => i.id === 'ing-ca-chua')).toEqual({
      id: 'ing-ca-chua',
      name: 'Cà chua',
      baseUnit: 'g',
      category: 'Rau củ',
      recipeCount: 5,
    });
    expect(snapshot1.aliases).toHaveLength(4);
    expect(snapshot1.unitRules).toHaveLength(2);
    expect(snapshot1.loadedAtMs).toBe(1_000_000);

    // Within TTL (299,999 ms later): no additional HTTP requests
    nowMs += DEFAULT_CATALOG_CACHE_TTL_MS - 1;
    const snapshot2 = await repo.getCatalog('user-jwt-2');
    expect(calls).toHaveLength(4);
    expect(snapshot2).toBe(snapshot1);
  });

  it('paginates follow-up Range requests when PostgREST Content-Range indicates total exceeds page window', async () => {
    const page1Ingredients: IngredientRow[] = [
      { id: 'ing-1', name: 'Bắp cải', base_unit: 'g', category: 'Rau củ' },
      { id: 'ing-2', name: 'Cà chua', base_unit: 'g', category: 'Rau củ' },
    ];
    const page2Ingredients: IngredientRow[] = [
      { id: 'ing-3', name: 'Hành lá', base_unit: 'g', category: 'Rau củ' },
    ];

    const recipePage1: RecipeIngredientRow[] = Array.from({ length: 5000 }, () => ({
      ingredient_id: 'ing-2',
    }));
    const recipePage2: RecipeIngredientRow[] = [
      { ingredient_id: 'ing-2' },
      { ingredient_id: 'ing-3' },
    ];

    const ingredientRanges: string[] = [];
    const recipeRanges: string[] = [];
    const aliasRanges: string[] = [];

    const fetchImpl: typeof fetch = vi.fn(async (input, init) => {
      const url = String(input);
      const headers = (init?.headers ?? {}) as Record<string, string>;
      const range = headers['Range'] ?? '';

      if (url.includes('/rest/v1/ingredients?')) {
        ingredientRanges.push(range);
        if (range === '0-4999') {
          // Simulate PostgREST max-rows=2 cap returning 206 Partial Content with 0-1/3
          return jsonResponse(page1Ingredients, 206, {
            'Content-Range': 'items 0-1/3',
          });
        }
        return jsonResponse(page2Ingredients, 200, {
          'Content-Range': 'items 2-2/3',
        });
      }

      if (url.includes('/rest/v1/recipe_ingredients?')) {
        recipeRanges.push(range);
        if (range === '0-4999') {
          return jsonResponse(recipePage1, 200, {
            'Content-Range': '0-4999/5002',
          });
        }
        return jsonResponse(recipePage2, 200, {
          'Content-Range': '5000-5001/5002',
        });
      }

      if (url.includes('/rest/v1/ingredient_aliases?')) {
        aliasRanges.push(range);
        // Simulate total '*' with exact pageSize followed by 416 on empty follow-up
        if (range === '0-4999') {
          const fullPage: AliasRow[] = Array.from({ length: 5000 }, (_, idx) => ({
            ingredient_id: 'ing-1',
            alias_name: `Alias ${idx}`,
            confidence: 0.9,
          }));
          return jsonResponse(fullPage, 200, {
            'Content-Range': '0-4999/*',
          });
        }
        return jsonResponse({ message: 'Requested range not satisfiable' }, 416);
      }

      if (url.includes('/rest/v1/unit_conversions?')) {
        return jsonResponse([], 200, { 'Content-Range': '*/0' });
      }

      return jsonResponse({}, 404);
    });

    const repo = new SupabaseCatalogRepository(TEST_CONFIG, { fetchImpl });
    const snapshot = await repo.getCatalog('jwt-page');

    expect(ingredientRanges).toEqual(['0-4999', '2-5001']);
    expect(recipeRanges).toEqual(['0-4999', '5000-9999']);
    expect(aliasRanges).toEqual(['0-4999', '5000-9999']);

    expect(snapshot.ingredients).toHaveLength(3);
    expect(snapshot.ingredients.find((i) => i.id === 'ing-2')?.recipeCount).toBe(5001);
    expect(snapshot.ingredients.find((i) => i.id === 'ing-3')?.recipeCount).toBe(1);
    expect(snapshot.aliases).toHaveLength(5000);
    expect(snapshot.unitRules).toHaveLength(0);
  });

  it('deduplicates concurrent cold-start loads (in-flight promise sharing — only 1 batch of 4 HTTP calls) and does not cache failed fetches', async () => {
    const data = createSampleCatalogData();
    let releaseIngredients!: (resp: Response) => void;
    let callCount = 0;

    const fetchImpl: typeof fetch = vi.fn(async (input) => {
      callCount++;
      const url = String(input);

      if (url.includes('/rest/v1/ingredients?')) {
        return new Promise<Response>((resolve) => {
          releaseIngredients = resolve;
        });
      }
      if (url.includes('/rest/v1/ingredient_aliases?')) {
        return jsonResponse(data.aliases, 200, { 'Content-Range': '0-3/4' });
      }
      if (url.includes('/rest/v1/unit_conversions?')) {
        return jsonResponse(data.unitConversions, 200, { 'Content-Range': '0-1/2' });
      }
      return jsonResponse(data.recipeIngredients, 200, { 'Content-Range': '0-27/28' });
    });

    const repo = new SupabaseCatalogRepository(TEST_CONFIG, { fetchImpl });

    // Start 3 concurrent cold-start calls before first resolves
    const p1 = repo.getCatalog('jwt-a');
    const p2 = repo.getCatalog('jwt-b');
    const p3 = repo.searchIngredients('jwt-c', 'ca chua', 5);

    // Wait a microtask tick so parallel fetches start
    await Promise.resolve();
    expect(callCount).toBe(4);

    releaseIngredients(jsonResponse(data.ingredients, 200, { 'Content-Range': '0-9/10' }));

    const [s1, s2, searchRes] = await Promise.all([p1, p2, p3]);
    expect(s1).toBe(s2);
    expect(searchRes[0]?.id).toBe('ing-ca-chua');
    expect(callCount).toBe(4);

    // Now test failed fetch is NOT cached and subsequent healthy call recovers
    let attempt = 0;
    const flakyFetch: typeof fetch = vi.fn(async (input) => {
      attempt++;
      if (attempt <= 8) {
        return jsonResponse({ message: 'Service down' }, 500);
      }
      const url = String(input);
      if (url.includes('/rest/v1/ingredients?')) {
        return jsonResponse(data.ingredients, 200, { 'Content-Range': '0-9/10' });
      }
      return jsonResponse([], 200, { 'Content-Range': '*/0' });
    });
    const flakyRepo = new SupabaseCatalogRepository(TEST_CONFIG, { fetchImpl: flakyFetch });

    await expect(flakyRepo.getCatalog('jwt-fail')).rejects.toThrow(AppError);
    await expect(flakyRepo.getCatalog('jwt-fail')).rejects.toMatchObject({
      statusCode: 503,
      code: ERROR_CODES.SERVICE_UNAVAILABLE,
    });
    // Each failed call attempted a fresh batch of 4 fetches (never cached failure)
    expect(flakyFetch).toHaveBeenCalledTimes(8);

    // Third call succeeds after transient failure without caching error
    const recovered = await flakyRepo.getCatalog('jwt-ok');
    expect(recovered.ingredients).toHaveLength(10);
    expect(flakyFetch).toHaveBeenCalledTimes(12);
  });

  it('reloads snapshot after TTL expires', async () => {
    let nowMs = 5_000;
    let version = 1;

    const fetchImpl: typeof fetch = vi.fn(async (input) => {
      const url = String(input);
      if (url.includes('/rest/v1/ingredients?')) {
        return jsonResponse(
          [
            {
              id: 'ing-1',
              name: version === 1 ? 'Cà chua' : 'Cà chua hữu cơ',
              base_unit: 'g',
              category: 'Rau củ',
            },
          ],
          200,
          { 'Content-Range': '0-0/1' },
        );
      }
      return jsonResponse([], 200, { 'Content-Range': '*/0' });
    });

    const repo = new SupabaseCatalogRepository(TEST_CONFIG, {
      ttlMs: 10_000,
      now: () => nowMs,
      fetchImpl,
    });

    const first = await repo.getCatalog('jwt-1');
    expect(first.ingredients[0]?.name).toBe('Cà chua');
    expect(fetchImpl).toHaveBeenCalledTimes(4);

    // Advance exactly to TTL boundary -> expires and reloads
    version = 2;
    nowMs += 10_000;
    const second = await repo.getCatalog('jwt-1');
    expect(second.ingredients[0]?.name).toBe('Cà chua hữu cơ');
    expect(second.loadedAtMs).toBe(15_000);
    expect(fetchImpl).toHaveBeenCalledTimes(8);
  });

  it('searchIngredients matches accented & accentless Vietnamese queries, ranking exact -> alias exact -> prefix -> substring -> fuzzy fallback with higher recipeCount first, and returns top recipeCount items on empty query', async () => {
    const { fetchImpl } = createCatalogMockFetch();
    const repo = new SupabaseCatalogRepository(TEST_CONFIG, { fetchImpl });

    // Empty / whitespace query -> top recipeCount items
    const emptyRes = await repo.searchIngredients('jwt-1', '   ', 3);
    expect(emptyRes.map((i) => i.id)).toEqual(['ing-thom-ngon', 'ing-ca-chua', 'ing-ca-hoi']);
    expect(emptyRes[0]).toEqual({
      id: 'ing-thom-ngon',
      name: 'Thơm lừng',
      category: 'Gia vị & nước chấm',
      base_unit: 'g',
      recipe_count: 6,
    });

    // Exact canonical (accentless) beats prefix ("Cà chua bi") & substring ("Sốt cà chua"), followed by fuzzy fallback
    const caChuaNoAcc = await repo.searchIngredients('jwt-1', 'ca chua', 10);
    expect(caChuaNoAcc.slice(0, 3).map((i) => i.id)).toEqual([
      'ing-ca-chua',
      'ing-ca-chua-bi',
      'ing-sot-ca-chua',
    ]);

    // Exact canonical (accented)
    const caChuaAcc = await repo.searchIngredients('jwt-1', 'Cà chua', 10);
    expect(caChuaAcc[0]?.id).toBe('ing-ca-chua');

    // Exact alias ("Thơm" -> "Dứa", recipe_count 1) beats canonical prefix ("Thơm lừng", recipe_count 6)
    const aliasExact = await repo.searchIngredients('jwt-1', 'thom', 10);
    expect(aliasExact.slice(0, 2).map((i) => i.id)).toEqual(['ing-dua', 'ing-thom-ngon']);
    expect(aliasExact[0]?.name).toBe('Dứa');

    // Prefix ranking: accentless "ca" matches all "Cà..." / "Cá..." prefixes sorted by recipeCount DESC, BEFORE substring "Sốt cà chua"
    const prefixNoAcc = await repo.searchIngredients('jwt-1', 'ca', 10);
    expect(prefixNoAcc.slice(0, 4).map((i) => i.id)).toEqual([
      'ing-ca-chua', // 5 recipes
      'ing-ca-hoi', // 4 recipes
      'ing-ca-rot', // 3 recipes
      'ing-ca-chua-bi', // 1 recipe
    ]);
    expect(prefixNoAcc[4]?.id).toBe('ing-sot-ca-chua'); // substring after all prefixes

    // Accented prefix "Cà" ranks accented "Cà..." prefixes ahead of accentless-only "Cá hồi"
    const prefixAcc = await repo.searchIngredients('jwt-1', 'Cà', 10);
    expect(prefixAcc.slice(0, 3).map((i) => i.id)).toEqual([
      'ing-ca-chua',
      'ing-ca-rot',
      'ing-ca-chua-bi',
    ]);

    // Substring ranking: "chua" matches "Cà chua" (5), "Sốt cà chua" (2), "Sữa chua" (2), "Cà chua bi" (1)
    const substringRes = await repo.searchIngredients('jwt-1', 'chua', 10);
    expect(substringRes[0]?.id).toBe('ing-ca-chua');
    expect(substringRes[substringRes.length - 1]?.id).toBe('ing-ca-chua-bi');
    expect(substringRes.map((i) => i.id)).toEqual(
      expect.arrayContaining(['ing-ca-chua', 'ing-sot-ca-chua', 'ing-sua-chua', 'ing-ca-chua-bi']),
    );

    // Fuzzy fallback (1-char OCR typo) ranks higher recipeCount first
    const fuzzyRes = await repo.searchIngredients('jwt-1', 'thlt ba chi', 5);
    expect(fuzzyRes.slice(0, 2).map((i) => i.id)).toEqual([
      'ing-thit-ba-chi',
      'ing-thit-ba-chi-cuon',
    ]);

    // Punctuation-only query & non-positive limit return empty
    expect(await repo.searchIngredients('jwt-1', '---', 5)).toEqual([]);
    expect(await repo.searchIngredients('jwt-1', 'ca', 0)).toEqual([]);
  });
});

describe('IngredientService', () => {
  it('clamps limit (1..50, default 15) and trims query', async () => {
    const sampleResults: IngredientSearchItem[] = [
      {
        id: 'ing-1',
        name: 'Cà chua',
        category: 'Rau củ',
        base_unit: 'g',
        recipe_count: 33,
      },
    ];
    const mockRepo: CatalogRepository = {
      getCatalog: vi.fn(),
      searchIngredients: vi.fn(async () => sampleResults),
    };
    const service = new IngredientService(mockRepo);

    const resDefault = await service.search('jwt-1', '  cà chua  ');
    expect(resDefault).toEqual(sampleResults);
    expect(mockRepo.searchIngredients).toHaveBeenLastCalledWith('jwt-1', 'cà chua', 15);

    await service.search('jwt-1', 'ca', 0);
    expect(mockRepo.searchIngredients).toHaveBeenLastCalledWith('jwt-1', 'ca', 1);

    await service.search('jwt-1', 'ca', -10);
    expect(mockRepo.searchIngredients).toHaveBeenLastCalledWith('jwt-1', 'ca', 1);

    await service.search('jwt-1', 'ca', 100);
    expect(mockRepo.searchIngredients).toHaveBeenLastCalledWith('jwt-1', 'ca', 50);

    await service.search('jwt-1', 'ca', 25.9);
    expect(mockRepo.searchIngredients).toHaveBeenLastCalledWith('jwt-1', 'ca', 25);

    await service.search('jwt-1', '   ', Number.NaN);
    expect(mockRepo.searchIngredients).toHaveBeenLastCalledWith('jwt-1', '', 15);
  });
});
