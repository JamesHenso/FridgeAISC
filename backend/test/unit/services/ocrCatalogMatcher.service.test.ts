import { readFile } from 'node:fs/promises';
import path from 'node:path';
import { beforeAll, describe, expect, it } from 'vitest';
import type { BaseUnit, CatalogAlias, CatalogIngredient } from '../../../src/models/ocr.model.js';
import { OcrCatalogMatcherService } from '../../../src/services/ocrCatalogMatcher.service.js';

/** Minimal RFC-4180 CSV parser supporting quoted fields, escaped quotes, and CRLF/LF. */
function parseCsvRecords(content: string): Record<string, string>[] {
  const cleaned = content.replace(/^\uFEFF/, '');
  const rows: string[][] = [];
  let row: string[] = [];
  let field = '';
  let inQuotes = false;

  for (let i = 0; i < cleaned.length; i++) {
    const ch = cleaned[i]!;
    if (inQuotes) {
      if (ch === '"') {
        if (cleaned[i + 1] === '"') {
          field += '"';
          i++;
        } else {
          inQuotes = false;
        }
      } else {
        field += ch;
      }
      continue;
    }

    if (ch === '"') {
      inQuotes = true;
    } else if (ch === ',') {
      row.push(field);
      field = '';
    } else if (ch === '\r') {
      if (cleaned[i + 1] === '\n') i++;
      row.push(field);
      rows.push(row);
      row = [];
      field = '';
    } else if (ch === '\n') {
      row.push(field);
      rows.push(row);
      row = [];
      field = '';
    } else {
      field += ch;
    }
  }

  if (field.length > 0 || row.length > 0) {
    row.push(field);
    rows.push(row);
  }

  if (rows.length <= 1) return [];
  const header = rows[0]!.map((h) => h.trim());
  const records: Record<string, string>[] = [];

  for (let r = 1; r < rows.length; r++) {
    const values = rows[r]!;
    if (values.length === 1 && values[0]!.trim() === '') continue;
    const rec: Record<string, string> = {};
    for (let c = 0; c < header.length; c++) {
      const key = header[c]!;
      rec[key] = (values[c] ?? '').trim();
    }
    records.push(rec);
  }

  return records;
}

async function loadTestCatalogFromCsv(catalogDir: string): Promise<{
  ingredients: CatalogIngredient[];
  aliases: CatalogAlias[];
}> {
  const [ingredientsRaw, aliasesRaw, recipeIngredientsRaw] = await Promise.all([
    readFile(path.join(catalogDir, 'ingredients.csv'), 'utf8'),
    readFile(path.join(catalogDir, 'ingredient_aliases.csv'), 'utf8'),
    readFile(path.join(catalogDir, 'recipe_ingredients.csv'), 'utf8'),
  ]);

  const recipeCountByIngredient = new Map<string, number>();
  for (const row of parseCsvRecords(recipeIngredientsRaw)) {
    const id = row['ingredient_id'];
    if (!id) continue;
    recipeCountByIngredient.set(id, (recipeCountByIngredient.get(id) ?? 0) + 1);
  }

  const ingredients: CatalogIngredient[] = [];
  for (const row of parseCsvRecords(ingredientsRaw)) {
    const id = row['id'];
    const name = row['name'];
    const baseUnit = row['base_unit'] as BaseUnit | undefined;
    const category = row['category'] || 'Khác';
    if (!id || !name || !baseUnit || row['is_active'] === 'false') continue;
    ingredients.push({
      id,
      name,
      baseUnit,
      category,
      recipeCount: recipeCountByIngredient.get(id) ?? 0,
    });
  }

  const aliases: CatalogAlias[] = [];
  for (const row of parseCsvRecords(aliasesRaw)) {
    const ingredientId = row['ingredient_id'];
    const aliasName = row['alias_name'];
    if (!ingredientId || !aliasName || row['is_approved'] === 'false') continue;
    const confidence = Number(row['confidence'] || '1');
    aliases.push({
      ingredientId,
      aliasName,
      confidence: Number.isFinite(confidence) ? confidence : 1,
    });
  }

  return { ingredients, aliases };
}

describe('OcrCatalogMatcherService (against cleaned FridgeWise catalog)', () => {
  let matcher: OcrCatalogMatcherService;

  beforeAll(async () => {
    const catalogDir = path.resolve(import.meta.dirname, '../../fixtures/catalog');
    const catalog = await loadTestCatalogFromCsv(catalogDir);
    matcher = new OcrCatalogMatcherService(catalog.ingredients, catalog.aliases);
  });

  it('auto-matches accented and accentless receipt items cleanly', () => {
    const accented = matcher.match('Nước mắm Nam Ngư 500ml');
    expect(accented.matchStatus).toBe('AUTO_MATCHED');
    expect(accented.canonicalName).toBe('Nước mắm');

    const accentless = matcher.match('RAU MUONG WINECO 300G');
    expect(accentless.candidates[0]?.name).toBe('Rau muống');
    expect(accentless.matchStatus).toBe('AUTO_MATCHED');
  });

  it('does NOT hijack multi-word chicken breast label to single-word pear "Lê"', () => {
    const res = matcher.match('MEATDeli Phi lê ức gà');
    expect(res.canonicalName).not.toBe('Lê');
    if (res.candidates.length > 0) {
      expect(res.candidates[0]!.name.toLowerCase()).toContain('ức gà');
    }
  });

  it('keeps retail drinks absent from cooking catalog UNMATCHED instead of forcing a wrong match', () => {
    const coke = matcher.match('Nước ngọt Coca Cola lon 320ml');
    expect(coke.matchStatus).toBe('UNMATCHED');
    expect(coke.ingredientId).toBeNull();
  });

  it('recovers from 1-char OCR noise via char-trigram fallback', () => {
    const noisy = matcher.match('thlt ba chi heo');
    expect(noisy.candidates.some((c) => c.name.toLowerCase().includes('ba chỉ'))).toBe(true);
  });

  it('prefers recipe-linked canonical "Thịt ba chỉ" (9 recipes) when ranking close variants', () => {
    const res = matcher.match('Thịt ba chỉ');
    expect(res.matchStatus).toBe('AUTO_MATCHED');
    expect(res.ingredientId).toBe('978db9d2-3162-4385-a385-005fa933dd66');
    expect(res.candidates[0]!.recipeCount).toBeGreaterThanOrEqual(9);
  });

  it('auto-matches sibling variant "Thịt ba chỉ heo nhập khẩu" and links 0-recipe "Cà chua beef" to core "Cà chua" (33 recipes)', () => {
    const pork = matcher.match('Thịt ba chỉ heo nhập khẩu');
    expect(pork.matchStatus).toBe('AUTO_MATCHED');
    expect(pork.ingredientId).toBe('82de1a34-cd5f-497a-b5c8-95570fe5a6f6');

    const tomato = matcher.match('Cà chua beef');
    expect(tomato.matchStatus).toBe('AUTO_MATCHED');
    expect(tomato.ingredientId).toBe('d8b9095a-f2c5-4d0f-ad7e-03f3990ecb2c');
  });
});
