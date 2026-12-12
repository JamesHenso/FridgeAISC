import type {
  CatalogAlias,
  CatalogIngredient,
  CatalogMatchCandidate,
  CatalogMatchResult,
} from '../models/ocr.model.js';

const PACKAGE_SIZE_REGEX =
  /(?<![\p{L}\p{N}.,])\d+(?:[.,]\d+)?\s*(?:x\s*\d+(?:[.,]\d+)?)?\s*(?:kg|g|gr|gam|gram|ml|l|lit|lít|cm|mm)(?![\p{L}\p{N}])/giu;

export function normalizeTextPreserveAccents(text: string): string {
  return text
    .normalize('NFC')
    .toLowerCase()
    .replace(PACKAGE_SIZE_REGEX, ' ')
    .replace(/[^\p{L}\p{N}]+/gu, ' ')
    .replace(/\s+/g, ' ')
    .trim();
}

export function normalizeTextAccentless(text: string): string {
  return normalizeTextPreserveAccents(text)
    .replace(/đ/g, 'd')
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .replace(/[^a-z0-9]+/g, ' ')
    .replace(/\s+/g, ' ')
    .trim();
}

export function hasVietnameseDiacritics(text: string): boolean {
  const accented = normalizeTextPreserveAccents(text);
  return accented !== normalizeTextAccentless(accented);
}

interface IndexedDoc {
  readonly ingredient: CatalogIngredient;
  readonly sourceText: string;
  readonly isAlias: boolean;
  readonly aliasConfidence: number;
  readonly accentedTokens: readonly string[];
  readonly accentlessTokens: readonly string[];
  readonly accentedTf: ReadonlyMap<string, number>;
  readonly accentlessTf: ReadonlyMap<string, number>;
  readonly charTrigrams: ReadonlySet<string>;
}

function buildTfMap(tokens: readonly string[]): Map<string, number> {
  const map = new Map<string, number>();
  for (const token of tokens) {
    map.set(token, (map.get(token) ?? 0) + 1);
  }
  return map;
}

function buildCharTrigrams(normalizedAccentless: string): Set<string> {
  const padded = ` ${normalizedAccentless} `;
  const set = new Set<string>();
  for (let i = 0; i <= padded.length - 3; i++) {
    set.add(padded.slice(i, i + 3));
  }
  return set;
}

function diceCoefficient(a: ReadonlySet<string>, b: ReadonlySet<string>): number {
  if (a.size === 0 || b.size === 0) return 0;
  let overlap = 0;
  for (const gram of a) {
    if (b.has(gram)) overlap++;
  }
  return (2 * overlap) / (a.size + b.size);
}

function areTokenSubsetRelated(aName: string, bName: string): boolean {
  const aTokens = new Set(normalizeTextAccentless(aName).split(' ').filter(Boolean));
  const bTokens = new Set(normalizeTextAccentless(bName).split(' ').filter(Boolean));
  if (aTokens.size === 0 || bTokens.size === 0) return false;
  const [smaller, larger] = aTokens.size <= bTokens.size ? [aTokens, bTokens] : [bTokens, aTokens];
  for (const t of smaller) {
    if (!larger.has(t)) return false;
  }
  return true;
}

function recipeTieBreakBoost(recipeCount: number): number {
  if (recipeCount <= 0) return 1.0;
  // Gentle 0..12% boost so recipe-linked canonical ingredients win close variant ties
  // (e.g., "Cà chua" [33 recipes] vs "Cà chua beef" [0 recipes]) without overriding
  // genuinely distinct ingredients.
  return 1.0 + 0.12 * Math.min(1.0, Math.log1p(recipeCount) / Math.log1p(20));
}

export interface CatalogMatcherOptions {
  readonly k1?: number;
  readonly b?: number;
  readonly coveragePower?: number;
  readonly minAutoMatchScore?: number;
  readonly minMarginRatio?: number;
}

export class OcrCatalogMatcherService {
  private readonly ingredientsById: ReadonlyMap<string, CatalogIngredient>;
  private readonly exactAccented = new Map<string, CatalogIngredient[]>();
  private readonly exactAccentless = new Map<string, CatalogIngredient[]>();
  private readonly aliasExactAccented = new Map<
    string,
    Array<{ ingredient: CatalogIngredient; confidence: number }>
  >();
  private readonly aliasExactAccentless = new Map<
    string,
    Array<{ ingredient: CatalogIngredient; confidence: number }>
  >();
  private readonly docs: readonly IndexedDoc[];
  private readonly accentedDf = new Map<string, number>();
  private readonly accentlessDf = new Map<string, number>();
  private readonly avgAccentedLen: number;
  private readonly avgAccentlessLen: number;
  private readonly k1: number;
  private readonly b: number;
  private readonly coveragePower: number;
  private readonly minAutoMatchScore: number;
  private readonly minMarginRatio: number;

  constructor(
    ingredients: readonly CatalogIngredient[],
    aliases: readonly CatalogAlias[] = [],
    options: CatalogMatcherOptions = {},
  ) {
    this.k1 = options.k1 ?? 1.5;
    this.b = options.b ?? 0.75;
    this.coveragePower = options.coveragePower ?? 1.5;
    this.minAutoMatchScore = options.minAutoMatchScore ?? 4.2;
    this.minMarginRatio = options.minMarginRatio ?? 1.12;

    const byId = new Map<string, CatalogIngredient>();
    for (const ing of ingredients) {
      byId.set(ing.id, ing);
    }
    this.ingredientsById = byId;

    const docs: IndexedDoc[] = [];

    for (const ing of ingredients) {
      const acc = normalizeTextPreserveAccents(ing.name);
      const noAcc = normalizeTextAccentless(ing.name);
      if (acc) {
        const list = this.exactAccented.get(acc) ?? [];
        list.push(ing);
        this.exactAccented.set(acc, list);
      }
      if (noAcc) {
        const list = this.exactAccentless.get(noAcc) ?? [];
        list.push(ing);
        this.exactAccentless.set(noAcc, list);
      }

      const accTokens = acc ? acc.split(' ') : [];
      const noAccTokens = noAcc ? noAcc.split(' ') : [];
      docs.push({
        ingredient: ing,
        sourceText: ing.name,
        isAlias: false,
        aliasConfidence: 1.0,
        accentedTokens: accTokens,
        accentlessTokens: noAccTokens,
        accentedTf: buildTfMap(accTokens),
        accentlessTf: buildTfMap(noAccTokens),
        charTrigrams: buildCharTrigrams(noAcc),
      });
    }

    for (const alias of aliases) {
      const ing = byId.get(alias.ingredientId);
      if (!ing) continue;
      const acc = normalizeTextPreserveAccents(alias.aliasName);
      const noAcc = normalizeTextAccentless(alias.aliasName);
      if (acc) {
        const list = this.aliasExactAccented.get(acc) ?? [];
        list.push({ ingredient: ing, confidence: alias.confidence });
        this.aliasExactAccented.set(acc, list);
      }
      if (noAcc) {
        const list = this.aliasExactAccentless.get(noAcc) ?? [];
        list.push({ ingredient: ing, confidence: alias.confidence });
        this.aliasExactAccentless.set(noAcc, list);
      }

      const accTokens = acc ? acc.split(' ') : [];
      const noAccTokens = noAcc ? noAcc.split(' ') : [];
      docs.push({
        ingredient: ing,
        sourceText: alias.aliasName,
        isAlias: true,
        aliasConfidence: alias.confidence,
        accentedTokens: accTokens,
        accentlessTokens: noAccTokens,
        accentedTf: buildTfMap(accTokens),
        accentlessTf: buildTfMap(noAccTokens),
        charTrigrams: buildCharTrigrams(noAcc),
      });
    }

    this.docs = docs;
    let sumAccLen = 0;
    let sumNoAccLen = 0;
    for (const doc of docs) {
      sumAccLen += doc.accentedTokens.length;
      sumNoAccLen += doc.accentlessTokens.length;
      for (const tok of new Set(doc.accentedTokens)) {
        this.accentedDf.set(tok, (this.accentedDf.get(tok) ?? 0) + 1);
      }
      for (const tok of new Set(doc.accentlessTokens)) {
        this.accentlessDf.set(tok, (this.accentlessDf.get(tok) ?? 0) + 1);
      }
    }
    this.avgAccentedLen = docs.length > 0 ? sumAccLen / docs.length : 1;
    this.avgAccentlessLen = docs.length > 0 ? sumNoAccLen / docs.length : 1;
  }

  getIngredient(id: string): CatalogIngredient | undefined {
    return this.ingredientsById.get(id);
  }

  match(query: string, topK = 3): CatalogMatchResult {
    const cleanQuery = query.trim();
    if (!cleanQuery || this.docs.length === 0) {
      return {
        matchStatus: 'UNMATCHED',
        ingredientId: null,
        canonicalName: null,
        category: null,
        confidence: 0,
        candidates: [],
      };
    }

    const queryHasDiacritics = hasVietnameseDiacritics(cleanQuery);
    const accQuery = normalizeTextPreserveAccents(cleanQuery);
    const noAccQuery = normalizeTextAccentless(cleanQuery);

    // 1. Exact canonical ingredient lookup
    const exactHits = queryHasDiacritics
      ? (this.exactAccented.get(accQuery) ?? [])
      : (this.exactAccentless.get(noAccQuery) ?? []);

    if (exactHits.length > 0) {
      const sortedExact = [...exactHits].sort((a, b) => b.recipeCount - a.recipeCount);
      const best = sortedExact[0]!;
      const candidates = this.buildExactPlusRelated(best, cleanQuery, 'EXACT', topK);
      const isUniqueOrClear =
        sortedExact.length === 1 || best.recipeCount > (sortedExact[1]?.recipeCount ?? 0);
      if (isUniqueOrClear) {
        // Recipe-aware promotion: if the exact SKU/variant has 0 recipes (e.g. "Cà chua beef"),
        // link `ingredientId` to a strongly matching parent ingredient with recipes ("Cà chua" [33]),
        // while keeping the informative display name ("Cà chua beef").
        const recipeCore =
          best.recipeCount === 0
            ? candidates
                .slice(1)
                .find(
                  (c) =>
                    c.recipeCount > 0 && c.score >= 10 && areTokenSubsetRelated(c.name, best.name),
                )
            : undefined;
        return {
          matchStatus: 'AUTO_MATCHED',
          ingredientId: recipeCore ? recipeCore.ingredientId : best.id,
          canonicalName: best.name,
          category: recipeCore ? recipeCore.category : best.category,
          confidence: 0.99,
          candidates,
        };
      }
    }

    // 2. Exact alias lookup
    const aliasHits = queryHasDiacritics
      ? (this.aliasExactAccented.get(accQuery) ?? [])
      : (this.aliasExactAccentless.get(noAccQuery) ?? []);

    if (aliasHits.length > 0) {
      const sortedAliases = [...aliasHits].sort(
        (a, b) =>
          b.confidence * recipeTieBreakBoost(b.ingredient.recipeCount) -
          a.confidence * recipeTieBreakBoost(a.ingredient.recipeCount),
      );
      const best = sortedAliases[0]!;
      if (best.confidence >= 0.9) {
        return {
          matchStatus: 'AUTO_MATCHED',
          ingredientId: best.ingredient.id,
          canonicalName: best.ingredient.name,
          category: best.ingredient.category,
          confidence: Number(best.confidence.toFixed(3)),
          candidates: sortedAliases.slice(0, topK).map((entry) => ({
            ingredientId: entry.ingredient.id,
            name: entry.ingredient.name,
            category: entry.ingredient.category,
            score: Number((entry.confidence * 10).toFixed(3)),
            recipeCount: entry.ingredient.recipeCount,
            matchSource: 'ALIAS',
          })),
        };
      }
    }

    // 3. Dual-field BM25 + coverage + char-trigram fallback + recipe-aware ranking
    const ranked = this.searchHybrid(accQuery, noAccQuery, queryHasDiacritics, topK);
    if (ranked.length === 0) {
      return {
        matchStatus: 'UNMATCHED',
        ingredientId: null,
        canonicalName: null,
        category: null,
        confidence: 0,
        candidates: [],
      };
    }

    const top = ranked[0]!;
    const second = ranked[1];
    const queryTokenCount = noAccQuery ? noAccQuery.split(' ').length : 0;

    // Guard against short-word substring hijacks (e.g., "Phi lê ức gà" matching "Lê")
    const shortWordTrap =
      top.docTokenCount === 1 && queryTokenCount >= 3 && top.queryCoverage < 0.5;
    const siblingSubsetPair =
      second !== undefined &&
      areTokenSubsetRelated(top.ingredient.name, second.ingredient.name) &&
      top.score >= this.minAutoMatchScore * 2;
    const clearMargin =
      !second || top.score >= second.score * this.minMarginRatio || siblingSubsetPair;

    const autoMatched =
      !shortWordTrap &&
      top.docCoverage >= 0.75 &&
      top.queryCoverage >= 0.35 &&
      top.score >= this.minAutoMatchScore &&
      clearMargin;

    // If top & second are parent/child siblings and top has 0 recipes while parent has recipes, prefer parent.
    const chosen =
      autoMatched &&
      siblingSubsetPair &&
      second &&
      top.ingredient.recipeCount === 0 &&
      second.ingredient.recipeCount > 0
        ? second
        : top;

    const confidence = Number(Math.min(0.95, Math.max(0.1, chosen.score / 12)).toFixed(3));
    const candidates: CatalogMatchCandidate[] = ranked.map((r) => ({
      ingredientId: r.ingredient.id,
      name: r.ingredient.name,
      category: r.ingredient.category,
      score: Number(r.score.toFixed(3)),
      recipeCount: r.ingredient.recipeCount,
      matchSource: 'BM25_HYBRID',
    }));

    return {
      matchStatus: autoMatched ? 'AUTO_MATCHED' : 'UNMATCHED',
      ingredientId: autoMatched ? chosen.ingredient.id : null,
      canonicalName: autoMatched ? chosen.ingredient.name : null,
      category: autoMatched ? chosen.ingredient.category : null,
      confidence,
      candidates,
    };
  }

  private buildExactPlusRelated(
    exact: CatalogIngredient,
    rawQuery: string,
    source: 'EXACT' | 'ALIAS',
    topK: number,
  ): CatalogMatchCandidate[] {
    const out: CatalogMatchCandidate[] = [
      {
        ingredientId: exact.id,
        name: exact.name,
        category: exact.category,
        score: 100,
        recipeCount: exact.recipeCount,
        matchSource: source,
      },
    ];
    if (topK <= 1) return out;

    const related = this.searchHybrid(
      normalizeTextPreserveAccents(rawQuery),
      normalizeTextAccentless(rawQuery),
      hasVietnameseDiacritics(rawQuery),
      topK + 1,
    );
    for (const item of related) {
      if (item.ingredient.id === exact.id) continue;
      out.push({
        ingredientId: item.ingredient.id,
        name: item.ingredient.name,
        category: item.ingredient.category,
        score: Number(item.score.toFixed(3)),
        recipeCount: item.ingredient.recipeCount,
        matchSource: 'BM25_HYBRID',
      });
      if (out.length >= topK) break;
    }
    return out;
  }

  private bm25Score(
    queryTokens: readonly string[],
    docTf: ReadonlyMap<string, number>,
    docLen: number,
    dfMap: ReadonlyMap<string, number>,
    avgLen: number,
  ): { score: number; matchedUnique: number } {
    if (queryTokens.length === 0 || docLen === 0) {
      return { score: 0, matchedUnique: 0 };
    }
    const uniqueQuery = new Set(queryTokens);
    let score = 0;
    let matchedUnique = 0;
    const nDocs = this.docs.length;

    for (const term of uniqueQuery) {
      const tf = docTf.get(term) ?? 0;
      if (tf === 0) continue;
      matchedUnique++;
      const df = dfMap.get(term) ?? 0;
      const idf = Math.log(1 + (nDocs - df + 0.5) / (df + 0.5));
      const lenNorm = 1 - this.b + (this.b * docLen) / avgLen;
      score += (idf * (tf * (this.k1 + 1))) / (tf + this.k1 * lenNorm);
    }

    return { score, matchedUnique };
  }

  private searchHybrid(
    accQuery: string,
    noAccQuery: string,
    queryHasDiacritics: boolean,
    topK: number,
  ): Array<{
    ingredient: CatalogIngredient;
    score: number;
    docCoverage: number;
    queryCoverage: number;
    docTokenCount: number;
  }> {
    const accQueryTokens = accQuery ? accQuery.split(' ') : [];
    const noAccQueryTokens = noAccQuery ? noAccQuery.split(' ') : [];
    const queryTrigrams = buildCharTrigrams(noAccQuery);

    const accWeight = queryHasDiacritics ? 1.0 : 0.0;
    const noAccWeight = queryHasDiacritics ? 0.3 : 1.0;
    const totalWeight = accWeight + noAccWeight;

    const bestByIngredient = new Map<
      string,
      {
        ingredient: CatalogIngredient;
        score: number;
        docCoverage: number;
        queryCoverage: number;
        docTokenCount: number;
      }
    >();

    const uniqueAccQ = new Set(accQueryTokens).size;
    const uniqueNoAccQ = new Set(noAccQueryTokens).size;

    for (const doc of this.docs) {
      const accRes = queryHasDiacritics
        ? this.bm25Score(
            accQueryTokens,
            doc.accentedTf,
            doc.accentedTokens.length,
            this.accentedDf,
            this.avgAccentedLen,
          )
        : { score: 0, matchedUnique: 0 };

      const noAccRes = this.bm25Score(
        noAccQueryTokens,
        doc.accentlessTf,
        doc.accentlessTokens.length,
        this.accentlessDf,
        this.avgAccentlessLen,
      );

      const trigramSim = diceCoefficient(queryTrigrams, doc.charTrigrams);
      if (accRes.score === 0 && noAccRes.score === 0 && trigramSim < 0.55) {
        continue;
      }

      const uniqueAccD = doc.accentedTf.size;
      const uniqueNoAccD = doc.accentlessTf.size;

      const accDocCov = uniqueAccD > 0 ? accRes.matchedUnique / uniqueAccD : 0;
      const noAccDocCov = uniqueNoAccD > 0 ? noAccRes.matchedUnique / uniqueNoAccD : 0;
      const docCoverage = (accWeight * accDocCov + noAccWeight * noAccDocCov) / totalWeight;

      const accQCov = uniqueAccQ > 0 ? accRes.matchedUnique / uniqueAccQ : 0;
      const noAccQCov = uniqueNoAccQ > 0 ? noAccRes.matchedUnique / uniqueNoAccQ : 0;
      const queryCoverage = (accWeight * accQCov + noAccWeight * noAccQCov) / totalWeight;

      const combinedBm25 = accWeight * accRes.score + noAccWeight * noAccRes.score;
      const bm25Ranked = combinedBm25 * Math.pow(docCoverage, this.coveragePower);
      // Char trigram rescues 1-char OCR typos (e.g., "thlt ba chi heo" or "ca lang")
      const trigramBonus = trigramSim >= 0.55 ? trigramSim * 3.5 : 0;

      const rawScore = (bm25Ranked + trigramBonus) * doc.aliasConfidence;
      const finalScore = rawScore * recipeTieBreakBoost(doc.ingredient.recipeCount);

      if (finalScore <= 0) continue;

      const existing = bestByIngredient.get(doc.ingredient.id);
      if (!existing || finalScore > existing.score) {
        bestByIngredient.set(doc.ingredient.id, {
          ingredient: doc.ingredient,
          score: finalScore,
          docCoverage: Math.max(docCoverage, trigramSim >= 0.78 ? trigramSim : 0),
          queryCoverage: Math.max(queryCoverage, trigramSim >= 0.78 ? trigramSim : 0),
          docTokenCount: uniqueNoAccD,
        });
      }
    }

    return [...bestByIngredient.values()]
      .sort((a, b) => {
        if (b.score !== a.score) return b.score - a.score;
        if (b.ingredient.recipeCount !== a.ingredient.recipeCount) {
          return b.ingredient.recipeCount - a.ingredient.recipeCount;
        }
        return a.ingredient.id.localeCompare(b.ingredient.id);
      })
      .slice(0, topK);
  }
}
