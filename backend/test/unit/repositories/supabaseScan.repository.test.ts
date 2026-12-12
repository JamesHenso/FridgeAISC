import { afterEach, describe, expect, it, vi } from 'vitest';
import type {
  CompleteScanUpdateInput,
  ScanItemInsertInput,
} from '../../../src/models/scan.model.js';
import { mapSupabaseError } from '../../../src/repositories/supabaseClient.js';
import { SupabaseScanRepository } from '../../../src/repositories/supabaseScan.repository.js';
import {
  MAX_RECEIPT_IMAGE_BYTES,
  SupabaseStorageClient,
  detectImageMimeFromMagicBytes,
} from '../../../src/repositories/supabaseStorage.client.js';
import { AppError, ERROR_CODES } from '../../../src/utils/appError.js';

const TEST_CONFIG = {
  supabaseUrl: 'https://project-ref.supabase.co',
  supabaseAnonKey: 'anon-key-test',
};

const FRIDGE_ID = '88ea1fa1-d04d-472b-9138-0600b2ffcae2';
const USER_ID = 'a781fc23-6db9-481e-b75b-64136d391cff';
const SCAN_ID = '8ec086a0-d4ac-4802-99a1-02ed3d2b51bb';
const ITEM_ID = '3f9a1c10-5c1f-4d1c-8c1e-001122334455';
const ACCESS_TOKEN = 'user-jwt-token';

function jsonResponse(body: unknown, status = 200, headers: Record<string, string> = {}): Response {
  return new Response(body === undefined ? null : JSON.stringify(body), {
    status,
    headers: {
      'Content-Type': 'application/json',
      ...headers,
    },
  });
}

function makeJpegBytes(size = 16): Uint8Array {
  const bytes = new Uint8Array(size);
  bytes[0] = 0xff;
  bytes[1] = 0xd8;
  bytes[2] = 0xff;
  bytes[3] = 0xe0;
  return bytes;
}

function makePngBytes(size = 16): Uint8Array {
  const bytes = new Uint8Array(size);
  bytes.set([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a], 0);
  return bytes;
}

function makeWebpBytes(size = 16): Uint8Array {
  const bytes = new Uint8Array(size);
  bytes.set([0x52, 0x49, 0x46, 0x46], 0); // RIFF
  bytes.set([0x57, 0x45, 0x42, 0x50], 8); // WEBP
  return bytes;
}

function makeScanRow(overrides: Record<string, unknown> = {}): Record<string, unknown> {
  return {
    id: SCAN_ID,
    fridge_id: FRIDGE_ID,
    source_type: 'RECEIPT',
    status: 'UPLOADED',
    bill_storage_path: `${FRIDGE_ID}/${SCAN_ID}/page_01.jpg`,
    bill_storage_paths: [`${FRIDGE_ID}/${SCAN_ID}/page_01.jpg`],
    merchant: null,
    purchased_at: null,
    receipt_subtotal_vnd: null,
    receipt_discount_vnd: null,
    receipt_line_total_vnd: null,
    receipt_total_vnd: null,
    ocr_version: null,
    error_message: null,
    confirmed_at: null,
    created_at: '2026-11-25T15:00:00Z',
    ...overrides,
  };
}

function makeScanItemRow(overrides: Record<string, unknown> = {}): Record<string, unknown> {
  return {
    id: ITEM_ID,
    line_number: 1,
    ingredient_id: '82de1a34-cd5f-497a-b5c8-95570fe5a6f6',
    ingredient: { name: 'Thịt ba chỉ' },
    raw_name: 'Thit ba chi heo',
    name: 'Thịt ba chỉ heo',
    qty_display: '0.3560',
    unit_display: 'kg',
    qty_base: '356.0000',
    base_unit: 'g',
    conversion_status: 'EXACT',
    expiry_date: null,
    expiry_source: 'NONE',
    purchased_at: '2026-11-20T00:00:00Z',
    unit_price_vnd: '159000',
    price_vnd: '56604',
    source_type: 'RECEIPT',
    match_status: 'AUTO_MATCHED',
    review_status: 'APPROVED',
    skip_reason: null,
    audit_flags: [],
    confidence_score: '0.950',
    ...overrides,
  };
}

afterEach(() => {
  vi.unstubAllGlobals();
  vi.restoreAllMocks();
});

describe('mapSupabaseError (OCR & confirm_scan RPC errors)', () => {
  it('maps HTTP 400 RPC conflict errors with details.reason before generic 400 fallback', () => {
    const conflictReasons = [
      'SCAN_HAS_PENDING_ITEMS',
      'SCAN_ALREADY_CONFIRMED',
      'SCAN_INVALID_STATUS',
      'IDEMPOTENCY_KEY_CONFLICT',
    ] as const;

    for (const reason of conflictReasons) {
      const mapped = mapSupabaseError(400, {
        code: 'P0001',
        message: reason,
      });

      expect(mapped).toBeInstanceOf(AppError);
      expect(mapped.statusCode).toBe(409);
      expect(mapped.code).toBe(ERROR_CODES.CONFLICT);
      expect(mapped.details).toEqual({ reason });
    }
  });

  it('maps HTTP 400 SCAN_NOT_FOUND to 404 NOT_FOUND with details.reason', () => {
    const mapped = mapSupabaseError(400, {
      code: 'P0001',
      message: 'SCAN_NOT_FOUND',
    });

    expect(mapped).toBeInstanceOf(AppError);
    expect(mapped.statusCode).toBe(404);
    expect(mapped.code).toBe(ERROR_CODES.NOT_FOUND);
    expect(mapped.details).toEqual({ reason: 'SCAN_NOT_FOUND' });
  });

  it('maps HTTP 400 INVALID_SCAN_ITEM_QUANTITY and IDEMPOTENCY_KEY_REQUIRED to 400 VALIDATION_ERROR with details.reason', () => {
    for (const reason of ['INVALID_SCAN_ITEM_QUANTITY', 'IDEMPOTENCY_KEY_REQUIRED'] as const) {
      const mapped = mapSupabaseError(400, {
        code: 'P0001',
        message: reason,
      });

      expect(mapped).toBeInstanceOf(AppError);
      expect(mapped.statusCode).toBe(400);
      expect(mapped.code).toBe(ERROR_CODES.VALIDATION_ERROR);
      expect(mapped.details).toEqual({ reason });
    }
  });

  it('maps Postgres 23503 foreign_key_violation to 400 INGREDIENT_NOT_FOUND or FOREIGN_KEY_VIOLATION without leaking SQL details', () => {
    const ingredientFk = mapSupabaseError(409, {
      code: '23503',
      message:
        'insert or update on table "scan_items" violates foreign key constraint "scan_items_ingredient_id_fkey"',
      details:
        'Key (ingredient_id)=(11111111-1111-4111-8111-111111111111) is not present in table "ingredients".',
    });

    expect(ingredientFk).toBeInstanceOf(AppError);
    expect(ingredientFk.statusCode).toBe(400);
    expect(ingredientFk.code).toBe(ERROR_CODES.VALIDATION_ERROR);
    expect(ingredientFk.details).toEqual({ reason: 'INGREDIENT_NOT_FOUND' });
    expect(ingredientFk.message).not.toMatch(/violates|constraint|scan_items|ingredients/i);

    const genericFk = mapSupabaseError(409, {
      code: '23503',
      message:
        'insert or update on table "scans" violates foreign key constraint "scans_fridge_id_fkey"',
      details:
        'Key (fridge_id)=(22222222-2222-4222-8222-222222222222) is not present in table "fridges".',
    });

    expect(genericFk).toBeInstanceOf(AppError);
    expect(genericFk.statusCode).toBe(400);
    expect(genericFk.code).toBe(ERROR_CODES.VALIDATION_ERROR);
    expect(genericFk.details).toEqual({ reason: 'FOREIGN_KEY_VIOLATION' });
    expect(genericFk.message).not.toMatch(/violates|constraint|scans|fridges/i);
  });

  it('sanitizes Postgres 23505, 23514, 400, and 409 messages while keeping safe domain checks', () => {
    const uniqueErr = mapSupabaseError(409, {
      code: '23505',
      message:
        'duplicate key value violates unique constraint "uq_scans_fridge_confirm_idempotency"',
    });
    expect(uniqueErr.statusCode).toBe(409);
    expect(uniqueErr.code).toBe(ERROR_CODES.CONFLICT);
    expect(uniqueErr.message).not.toMatch(/duplicate key|violates|constraint|uq_scans/i);

    const checkErr = mapSupabaseError(400, {
      code: '23514',
      message:
        'new row for relation "scan_items" violates check constraint "chk_scan_items_qty_base_pos"',
    });
    expect(checkErr.statusCode).toBe(400);
    expect(checkErr.code).toBe(ERROR_CODES.VALIDATION_ERROR);
    expect(checkErr.message).not.toMatch(/relation|violates|constraint|scan_items|chk_/i);

    const generic400 = mapSupabaseError(400, {
      code: '22P02',
      message: 'invalid input syntax for type uuid: "not-a-uuid"',
    });
    expect(generic400.statusCode).toBe(400);
    expect(generic400.code).toBe(ERROR_CODES.VALIDATION_ERROR);
    expect(generic400.message).not.toMatch(/syntax|uuid/i);

    const fridgeNameErr = mapSupabaseError(400, {
      code: 'P0001',
      message: 'INVALID_FRIDGE_NAME',
    });
    expect(fridgeNameErr.statusCode).toBe(400);
    expect(fridgeNameErr.code).toBe(ERROR_CODES.VALIDATION_ERROR);
    expect(fridgeNameErr.details).toEqual({ reason: 'INVALID_FRIDGE_NAME' });
  });
});

describe('SupabaseStorageClient', () => {
  it('detectImageMimeFromMagicBytes identifies JPEG, PNG, and WebP and rejects non-images', () => {
    expect(detectImageMimeFromMagicBytes(makeJpegBytes())).toBe('image/jpeg');
    expect(detectImageMimeFromMagicBytes(makePngBytes())).toBe('image/png');
    expect(detectImageMimeFromMagicBytes(makeWebpBytes())).toBe('image/webp');
    expect(detectImageMimeFromMagicBytes(new TextEncoder().encode('%PDF-1.7'))).toBeNull();
    expect(detectImageMimeFromMagicBytes(new Uint8Array([0x47, 0x49, 0x46, 0x38]))).toBeNull();
    expect(detectImageMimeFromMagicBytes(new Uint8Array(0))).toBeNull();
  });

  it('downloadReceiptImage calls /storage/v1/object/authenticated/receipts/... with user JWT + apikey and accepts valid JPEG/PNG/WebP magic bytes', async () => {
    const payloads = [
      { bytes: makeJpegBytes(32), path: `${FRIDGE_ID}/${SCAN_ID}/page 01.jpg`, mime: 'image/jpeg' },
      { bytes: makePngBytes(32), path: `${FRIDGE_ID}/${SCAN_ID}/page_02.png`, mime: 'image/png' },
      {
        bytes: makeWebpBytes(32),
        path: `${FRIDGE_ID}/${SCAN_ID}/page_03.webp`,
        mime: 'image/webp',
      },
    ];

    for (const sample of payloads) {
      const fetchImpl: typeof fetch = vi.fn(async () => {
        return new Response(sample.bytes, {
          status: 200,
          headers: {
            'Content-Type': 'application/octet-stream',
            'Content-Length': String(sample.bytes.byteLength),
          },
        });
      });

      const client = new SupabaseStorageClient(TEST_CONFIG, { fetchImpl });
      const result = await client.downloadReceiptImage(ACCESS_TOKEN, sample.path);

      expect(fetchImpl).toHaveBeenCalledTimes(1);
      const [url, init] = (fetchImpl as ReturnType<typeof vi.fn>).mock.calls[0] as [
        string,
        RequestInit,
      ];
      const expectedEncodedPath = sample.path
        .split('/')
        .filter(Boolean)
        .map(encodeURIComponent)
        .join('/');
      expect(url).toBe(
        `https://project-ref.supabase.co/storage/v1/object/authenticated/receipts/${expectedEncodedPath}`,
      );
      expect(init.method).toBe('GET');
      expect((init.headers as Record<string, string>)['Authorization']).toBe(
        `Bearer ${ACCESS_TOKEN}`,
      );
      expect((init.headers as Record<string, string>)['apikey']).toBe(TEST_CONFIG.supabaseAnonKey);

      expect(result.mimeType).toBe(sample.mime);
      expect(result.filename).toBe(sample.path.split('/').pop());
      expect(Array.from(result.data)).toEqual(Array.from(sample.bytes));
    }
  });

  it('rejects non-image magic bytes with 415 UNSUPPORTED_MEDIA_TYPE (reason: UNSUPPORTED_IMAGE_FORMAT)', async () => {
    const fetchImpl: typeof fetch = vi.fn(async () => {
      return new Response(new TextEncoder().encode('<html>not an image</html>'), {
        status: 200,
        headers: { 'Content-Type': 'image/jpeg' },
      });
    });

    const client = new SupabaseStorageClient(TEST_CONFIG, { fetchImpl });

    await expect(
      client.downloadReceiptImage(ACCESS_TOKEN, `${FRIDGE_ID}/${SCAN_ID}/fake.jpg`),
    ).rejects.toMatchObject({
      statusCode: 415,
      code: ERROR_CODES.UNSUPPORTED_MEDIA_TYPE,
      details: { reason: 'UNSUPPORTED_IMAGE_FORMAT' },
    });
  });

  it('rejects >10MB via Content-Length header or payload size with 413 PAYLOAD_TOO_LARGE (reason: IMAGE_TOO_LARGE)', async () => {
    expect(MAX_RECEIPT_IMAGE_BYTES).toBe(10 * 1024 * 1024);

    // 1. Oversized Content-Length header
    const headerTooLargeFetch: typeof fetch = vi.fn(async () => {
      return new Response(makeJpegBytes(16), {
        status: 200,
        headers: { 'Content-Length': String(MAX_RECEIPT_IMAGE_BYTES + 1) },
      });
    });
    const client1 = new SupabaseStorageClient(TEST_CONFIG, { fetchImpl: headerTooLargeFetch });
    await expect(
      client1.downloadReceiptImage(ACCESS_TOKEN, `${FRIDGE_ID}/${SCAN_ID}/huge.jpg`),
    ).rejects.toMatchObject({
      statusCode: 413,
      code: ERROR_CODES.PAYLOAD_TOO_LARGE,
      details: { reason: 'IMAGE_TOO_LARGE' },
    });

    // 2. Oversized actual payload when Content-Length is absent
    const oversizedPayload = makeJpegBytes(128);
    const bodyTooLargeFetch: typeof fetch = vi.fn(async () => {
      return new Response(oversizedPayload, { status: 200 });
    });
    const client2 = new SupabaseStorageClient(TEST_CONFIG, {
      maxBytes: 64,
      fetchImpl: bodyTooLargeFetch,
    });
    await expect(
      client2.downloadReceiptImage(ACCESS_TOKEN, `${FRIDGE_ID}/${SCAN_ID}/big.jpg`),
    ).rejects.toMatchObject({
      statusCode: 413,
      code: ERROR_CODES.PAYLOAD_TOO_LARGE,
      details: { reason: 'IMAGE_TOO_LARGE' },
    });
  });

  it('maps storage HTTP 401, 403, 404 (including Storage 400 not_found), and network failures', async () => {
    const fetch401: typeof fetch = vi.fn(async () => jsonResponse({ message: 'Invalid JWT' }, 401));
    await expect(
      new SupabaseStorageClient(TEST_CONFIG, { fetchImpl: fetch401 }).downloadReceiptImage(
        ACCESS_TOKEN,
        `${FRIDGE_ID}/${SCAN_ID}/p1.jpg`,
      ),
    ).rejects.toMatchObject({ statusCode: 401, code: ERROR_CODES.UNAUTHORIZED });

    const fetch403: typeof fetch = vi.fn(async () => jsonResponse({ message: 'Forbidden' }, 403));
    await expect(
      new SupabaseStorageClient(TEST_CONFIG, { fetchImpl: fetch403 }).downloadReceiptImage(
        ACCESS_TOKEN,
        `${FRIDGE_ID}/${SCAN_ID}/p1.jpg`,
      ),
    ).rejects.toMatchObject({ statusCode: 403, code: ERROR_CODES.FORBIDDEN });

    const fetch404: typeof fetch = vi.fn(async () => jsonResponse({ message: 'Not found' }, 404));
    await expect(
      new SupabaseStorageClient(TEST_CONFIG, { fetchImpl: fetch404 }).downloadReceiptImage(
        ACCESS_TOKEN,
        `${FRIDGE_ID}/${SCAN_ID}/p1.jpg`,
      ),
    ).rejects.toMatchObject({
      statusCode: 404,
      code: ERROR_CODES.NOT_FOUND,
      details: { reason: 'STORAGE_OBJECT_NOT_FOUND' },
    });

    const fetchStorage400NotFound: typeof fetch = vi.fn(async () =>
      jsonResponse({ statusCode: '404', error: 'not_found', message: 'Object not found' }, 400),
    );
    await expect(
      new SupabaseStorageClient(TEST_CONFIG, {
        fetchImpl: fetchStorage400NotFound,
      }).downloadReceiptImage(ACCESS_TOKEN, `${FRIDGE_ID}/${SCAN_ID}/p1.jpg`),
    ).rejects.toMatchObject({
      statusCode: 404,
      code: ERROR_CODES.NOT_FOUND,
      details: { reason: 'STORAGE_OBJECT_NOT_FOUND' },
    });

    const fetchNetworkError: typeof fetch = vi.fn(async () => {
      throw new TypeError('fetch failed');
    });
    await expect(
      new SupabaseStorageClient(TEST_CONFIG, { fetchImpl: fetchNetworkError }).downloadReceiptImage(
        ACCESS_TOKEN,
        `${FRIDGE_ID}/${SCAN_ID}/p1.jpg`,
      ),
    ).rejects.toMatchObject({ statusCode: 503, code: ERROR_CODES.SERVICE_UNAVAILABLE });
  });
});

describe('SupabaseScanRepository', () => {
  it('getUserFridgeRole filters by both fridge_id and user_id and returns role or null', async () => {
    const calls: Array<{ url: string; headers: Record<string, string> }> = [];
    const fetchMock: typeof fetch = vi.fn(async (input, init) => {
      const url = String(input);
      const headers = (init?.headers ?? {}) as Record<string, string>;
      calls.push({ url, headers });

      if (url.includes(`user_id=eq.${USER_ID}`)) {
        return jsonResponse([{ role: 'EDITOR' }]);
      }
      return jsonResponse([]);
    });
    vi.stubGlobal('fetch', fetchMock);

    const repo = new SupabaseScanRepository(TEST_CONFIG);
    const role = await repo.getUserFridgeRole(ACCESS_TOKEN, FRIDGE_ID, USER_ID);
    expect(role).toBe('EDITOR');
    expect(calls[0]?.url).toBe(
      `https://project-ref.supabase.co/rest/v1/fridge_members?fridge_id=eq.${FRIDGE_ID}&user_id=eq.${USER_ID}&select=role`,
    );
    expect(calls[0]?.headers['Authorization']).toBe(`Bearer ${ACCESS_TOKEN}`);

    const missingRole = await repo.getUserFridgeRole(ACCESS_TOKEN, FRIDGE_ID, 'other-user-id');
    expect(missingRole).toBeNull();
  });

  it('createScan inserts UPLOADED scan with bill_storage_paths and normalizes numeric & fallback fields', async () => {
    let capturedBody: unknown;
    let capturedHeaders: Record<string, string> = {};
    const fetchMock: typeof fetch = vi.fn(async (_input, init) => {
      capturedBody = init?.body ? JSON.parse(String(init.body)) : undefined;
      capturedHeaders = (init?.headers ?? {}) as Record<string, string>;
      return jsonResponse([
        makeScanRow({
          bill_storage_paths: [],
          receipt_total_vnd: '146104',
        }),
      ]);
    });
    vi.stubGlobal('fetch', fetchMock);

    const repo = new SupabaseScanRepository(TEST_CONFIG);
    const created = await repo.createScan(ACCESS_TOKEN, {
      id: SCAN_ID,
      fridge_id: FRIDGE_ID,
      created_by: USER_ID,
      source_type: 'RECEIPT',
      bill_storage_path: `${FRIDGE_ID}/${SCAN_ID}/page_01.jpg`,
      bill_storage_paths: [`${FRIDGE_ID}/${SCAN_ID}/page_01.jpg`],
    });

    expect(capturedHeaders['Prefer']).toBe('return=representation');
    expect(capturedBody).toEqual({
      id: SCAN_ID,
      fridge_id: FRIDGE_ID,
      created_by: USER_ID,
      source_type: 'RECEIPT',
      status: 'UPLOADED',
      bill_storage_path: `${FRIDGE_ID}/${SCAN_ID}/page_01.jpg`,
      bill_storage_paths: [`${FRIDGE_ID}/${SCAN_ID}/page_01.jpg`],
    });
    expect(created.bill_storage_paths).toEqual([`${FRIDGE_ID}/${SCAN_ID}/page_01.jpg`]);
    expect(created.receipt_total_vnd).toBe(146104);
  });

  it('claimScanForProcessing sends conditional PATCH status=in.(UPLOADED,FAILED) with Prefer: return=representation and returns null when empty array', async () => {
    const calls: Array<{
      url: string;
      method: string;
      headers: Record<string, string>;
      body: unknown;
    }> = [];

    let shouldReturnEmpty = false;
    const fetchMock: typeof fetch = vi.fn(async (input, init) => {
      calls.push({
        url: String(input),
        method: init?.method ?? 'GET',
        headers: (init?.headers ?? {}) as Record<string, string>,
        body: init?.body ? JSON.parse(String(init.body)) : undefined,
      });
      if (shouldReturnEmpty) {
        return jsonResponse([]);
      }
      return jsonResponse([makeScanRow({ status: 'PROCESSING', error_message: null })]);
    });
    vi.stubGlobal('fetch', fetchMock);

    const repo = new SupabaseScanRepository(TEST_CONFIG);
    const claimed = await repo.claimScanForProcessing(ACCESS_TOKEN, SCAN_ID);

    expect(claimed).not.toBeNull();
    expect(claimed?.status).toBe('PROCESSING');
    expect(calls[0]?.method).toBe('PATCH');
    expect(calls[0]?.url).toContain(`/rest/v1/scans?id=eq.${SCAN_ID}&or=`);
    const decodedUrl = decodeURIComponent(calls[0]?.url ?? '');
    expect(decodedUrl).toContain(
      'status.in.(UPLOADED,FAILED),and(status.eq.PROCESSING,updated_at.lt.',
    );
    expect(calls[0]?.headers['Prefer']).toBe('return=representation');
    expect(calls[0]?.body).toEqual({ status: 'PROCESSING', error_message: null });

    shouldReturnEmpty = true;
    const conflictClaim = await repo.claimScanForProcessing(ACCESS_TOKEN, SCAN_ID);
    expect(conflictClaim).toBeNull();
  });

  it('replaceScanItemsAndComplete deletes existing scan_items BEFORE inserting new items (retry from FAILED), patches scan to NEEDS_REVIEW, and returns ScanReviewResult with summary & reconciliation_delta_vnd', async () => {
    const sequence: Array<{ method: string; url: string; body?: unknown }> = [];

    const fetchMock: typeof fetch = vi.fn(async (input, init) => {
      const url = String(input);
      const method = init?.method ?? 'GET';
      const body = init?.body ? JSON.parse(String(init.body)) : undefined;
      sequence.push({ method, url, body });

      if (method === 'DELETE' && url.includes('/rest/v1/scan_items?')) {
        return new Response(null, { status: 204 });
      }
      if (method === 'POST' && url.includes('/rest/v1/scan_items?')) {
        return jsonResponse([
          makeScanItemRow({
            id: 'item-2',
            line_number: 2,
            review_status: 'SKIPPED',
            skip_reason: 'BAG_OR_FEE',
            audit_flags: null,
            price_vnd: '1000',
          }),
          makeScanItemRow({
            id: 'item-1',
            line_number: 1,
            review_status: 'APPROVED',
            audit_flags: [],
            price_vnd: '56604',
          }),
          makeScanItemRow({
            id: 'item-3',
            line_number: 3,
            review_status: 'PENDING',
            ingredient_id: null,
            ingredient: null,
            audit_flags: ['UNMATCHED_INGREDIENT'],
            price_vnd: '89000',
          }),
        ]);
      }
      if (method === 'PATCH' && url.includes('/rest/v1/scans?')) {
        return jsonResponse([
          makeScanRow({
            status: 'NEEDS_REVIEW',
            merchant: 'Bách hóa XANH',
            purchased_at: '2026-11-20T00:00:00Z',
            receipt_subtotal_vnd: '146604',
            receipt_discount_vnd: '500',
            receipt_line_total_vnd: '146604',
            receipt_total_vnd: '146104',
            ocr_version: 'azure:prebuilt-receipt',
          }),
        ]);
      }

      return jsonResponse({ message: `Unexpected ${method} ${url}` }, 500);
    });
    vi.stubGlobal('fetch', fetchMock);

    const update: CompleteScanUpdateInput = {
      merchant: 'Bách hóa XANH',
      purchased_at: '2026-11-20T00:00:00Z',
      receipt_subtotal_vnd: 146604,
      receipt_discount_vnd: 500,
      receipt_line_total_vnd: 146604,
      receipt_total_vnd: 146104,
      ocr_version: 'azure:prebuilt-receipt',
    };

    const items: ScanItemInsertInput[] = [
      {
        line_number: 1,
        ingredient_id: '82de1a34-cd5f-497a-b5c8-95570fe5a6f6',
        raw_name: 'Thit ba chi heo',
        name: 'Thịt ba chỉ heo',
        qty_display: 0.356,
        unit_display: 'kg',
        qty_base: 356,
        base_unit: 'g',
        conversion_status: 'EXACT',
        expiry_date: null,
        expiry_source: 'NONE',
        purchased_at: '2026-11-20T00:00:00Z',
        unit_price_vnd: 159000,
        price_vnd: 56604,
        source_type: 'RECEIPT',
        match_status: 'AUTO_MATCHED',
        review_status: 'APPROVED',
        skip_reason: null,
        audit_flags: [],
        confidence_score: 0.95,
      },
      {
        line_number: 2,
        ingredient_id: null,
        raw_name: 'TUI XOP',
        name: 'Túi xốp',
        qty_display: 1,
        unit_display: 'cái',
        qty_base: null,
        base_unit: null,
        conversion_status: 'UNKNOWN',
        expiry_date: null,
        expiry_source: 'NONE',
        purchased_at: '2026-11-20T00:00:00Z',
        unit_price_vnd: 1000,
        price_vnd: 1000,
        source_type: 'RECEIPT',
        match_status: 'UNMATCHED',
        review_status: 'SKIPPED',
        skip_reason: 'BAG_OR_FEE',
        audit_flags: [],
        confidence_score: 0.9,
      },
      {
        line_number: 3,
        ingredient_id: null,
        raw_name: 'MON LA',
        name: 'Món lạ',
        qty_display: 1,
        unit_display: 'gói',
        qty_base: null,
        base_unit: null,
        conversion_status: 'UNKNOWN',
        expiry_date: null,
        expiry_source: 'NONE',
        purchased_at: '2026-11-20T00:00:00Z',
        unit_price_vnd: 89000,
        price_vnd: 89000,
        source_type: 'RECEIPT',
        match_status: 'UNMATCHED',
        review_status: 'PENDING',
        skip_reason: null,
        audit_flags: ['UNMATCHED_INGREDIENT'],
        confidence_score: 0.7,
      },
    ];

    const repo = new SupabaseScanRepository(TEST_CONFIG);
    const review = await repo.replaceScanItemsAndComplete(ACCESS_TOKEN, SCAN_ID, update, items);

    expect(sequence).toHaveLength(3);
    expect(sequence[0]?.method).toBe('DELETE');
    expect(sequence[0]?.url).toBe(
      `https://project-ref.supabase.co/rest/v1/scan_items?scan_id=eq.${SCAN_ID}`,
    );

    expect(sequence[1]?.method).toBe('POST');
    expect(sequence[1]?.url).toContain('/rest/v1/scan_items?select=');
    expect(sequence[1]?.url).toContain('ingredient:ingredients(name,image_url)');
    expect(
      (sequence[1]?.body as Array<Record<string, unknown>>).every(
        (row) => row['scan_id'] === SCAN_ID,
      ),
    ).toBe(true);

    expect(sequence[2]?.method).toBe('PATCH');
    expect(sequence[2]?.url).toContain(
      `/rest/v1/scans?id=eq.${SCAN_ID}&status=eq.PROCESSING&select=`,
    );
    expect(sequence[2]?.body).toEqual({
      status: 'NEEDS_REVIEW',
      error_message: null,
      ...update,
    });

    expect(review.status).toBe('NEEDS_REVIEW');
    expect(review.reconciliation_delta_vnd).toBe(0);
    expect(review.summary).toEqual({
      total_items: 3,
      pending_count: 1,
      approved_count: 1,
      skipped_count: 1,
    });
    expect(review.items.map((item) => item.line_number)).toEqual([1, 2, 3]);
    expect(review.items[0]?.ingredient_name).toBe('Thịt ba chỉ');
    expect(review.items[0]?.qty_display).toBe(0.356);
    expect(review.items[0]?.price_vnd).toBe(56604);
    expect(review.items[1]?.audit_flags).toEqual([]);
  });

  it('confirmScan calls POST /rest/v1/rpc/confirm_scan with p_scan_id and p_idempotency_key using user JWT', async () => {
    let capturedUrl = '';
    let capturedMethod = '';
    let capturedHeaders: Record<string, string> = {};
    let capturedBody: unknown;

    const fetchMock: typeof fetch = vi.fn(async (input, init) => {
      capturedUrl = String(input);
      capturedMethod = init?.method ?? 'GET';
      capturedHeaders = (init?.headers ?? {}) as Record<string, string>;
      capturedBody = init?.body ? JSON.parse(String(init.body)) : undefined;

      return jsonResponse({
        scan_id: SCAN_ID,
        status: 'CONFIRMED',
        created_count: 2,
        created_food_ids: ['food-1', 'food-2'],
      });
    });
    vi.stubGlobal('fetch', fetchMock);

    const repo = new SupabaseScanRepository(TEST_CONFIG);
    const result = await repo.confirmScan(ACCESS_TOKEN, SCAN_ID, 'idem-key-123');

    expect(capturedMethod).toBe('POST');
    expect(capturedUrl).toBe('https://project-ref.supabase.co/rest/v1/rpc/confirm_scan');
    expect(capturedHeaders['Authorization']).toBe(`Bearer ${ACCESS_TOKEN}`);
    expect(capturedHeaders['apikey']).toBe(TEST_CONFIG.supabaseAnonKey);
    expect(capturedBody).toEqual({
      p_scan_id: SCAN_ID,
      p_idempotency_key: 'idem-key-123',
    });
    expect(result).toEqual({
      scan_id: SCAN_ID,
      status: 'CONFIRMED',
      created_count: 2,
      created_food_ids: ['food-1', 'food-2'],
    });
  });

  it('listScansByFridge encodes/decodes cursor pagination cleanly and rejects malformed cursors with 400', async () => {
    const requestedUrls: string[] = [];
    const fetchMock: typeof fetch = vi.fn(async (input) => {
      const url = String(input);
      requestedUrls.push(url);

      if (!url.includes('or=')) {
        return jsonResponse([
          makeScanRow({ id: 'scan-3', created_at: '2026-11-25T15:02:00Z' }),
          makeScanRow({ id: 'scan-2', created_at: '2026-11-25T15:01:00Z' }),
          makeScanRow({ id: 'scan-1', created_at: '2026-11-25T15:00:00Z' }),
        ]);
      }

      return jsonResponse([makeScanRow({ id: 'scan-1', created_at: '2026-11-25T15:00:00Z' })]);
    });
    vi.stubGlobal('fetch', fetchMock);

    const repo = new SupabaseScanRepository(TEST_CONFIG);

    const page1 = await repo.listScansByFridge(ACCESS_TOKEN, FRIDGE_ID, {
      status: 'NEEDS_REVIEW',
      limit: 2,
    });
    expect(page1.items).toHaveLength(2);
    expect(page1.nextCursor).not.toBeNull();
    expect(requestedUrls[0]).toContain(`fridge_id=eq.${FRIDGE_ID}`);
    expect(requestedUrls[0]).toContain('status=eq.NEEDS_REVIEW');
    expect(requestedUrls[0]).toContain('order=created_at.desc,id.desc');
    expect(requestedUrls[0]).toContain('limit=3');

    const decoded = JSON.parse(Buffer.from(page1.nextCursor!, 'base64url').toString('utf8'));
    expect(decoded).toEqual({
      created_at: '2026-11-25T15:01:00Z',
      id: 'scan-2',
    });

    const page2 = await repo.listScansByFridge(ACCESS_TOKEN, FRIDGE_ID, {
      cursor: page1.nextCursor!,
      limit: 2,
    });
    expect(page2.items).toHaveLength(1);
    expect(page2.nextCursor).toBeNull();
    expect(requestedUrls[1]).toContain(
      `or=(created_at.lt.${encodeURIComponent('2026-11-25T15:01:00Z')},and(created_at.eq.${encodeURIComponent('2026-11-25T15:01:00Z')},id.lt.scan-2))`,
    );

    const badCursors = [
      'not-base64!!!',
      Buffer.from('not-json', 'utf8').toString('base64url'),
      Buffer.from(JSON.stringify({ created_at: 'not-a-date', id: 'scan-1' }), 'utf8').toString(
        'base64url',
      ),
      Buffer.from(JSON.stringify({ created_at: '2026-11-25T15:00:00Z' }), 'utf8').toString(
        'base64url',
      ),
    ];

    for (const badCursor of badCursors) {
      await expect(
        repo.listScansByFridge(ACCESS_TOKEN, FRIDGE_ID, { cursor: badCursor }),
      ).rejects.toMatchObject({
        statusCode: 400,
        code: ERROR_CODES.VALIDATION_ERROR,
      });
    }
  });

  it('countRecentProcessedScans counts PROCESSING/NEEDS_REVIEW/CONFIRMED/FAILED rows since sinceIso', async () => {
    let capturedUrl = '';
    let capturedHeaders: Record<string, string> = {};

    const fetchMock: typeof fetch = vi.fn(async (input, init) => {
      capturedUrl = String(input);
      capturedHeaders = (init?.headers ?? {}) as Record<string, string>;
      return jsonResponse([{ id: 's1' }, { id: 's2' }, { id: 's3' }]);
    });
    vi.stubGlobal('fetch', fetchMock);

    const repo = new SupabaseScanRepository(TEST_CONFIG);
    const sinceIso = '2026-11-24T15:00:00.000Z';
    const count = await repo.countRecentProcessedScans(ACCESS_TOKEN, FRIDGE_ID, sinceIso);

    expect(count).toBe(3);
    expect(capturedUrl).toBe(
      `https://project-ref.supabase.co/rest/v1/scans?select=id&fridge_id=eq.${FRIDGE_ID}&status=in.(PROCESSING,NEEDS_REVIEW,CONFIRMED,FAILED)&created_at=gte.${encodeURIComponent(sinceIso)}`,
    );
    expect(capturedHeaders['Range']).toBe('0-500');
  });

  it('supports getScanById, markScanFailed, cancelScan, getScanItems, updateScanItem, and recalculateScanLineTotal', async () => {
    const fetchMock: typeof fetch = vi.fn(async (input, init) => {
      const url = String(input);
      const method = init?.method ?? 'GET';

      if (method === 'GET' && url.includes('/rest/v1/scans?')) {
        if (url.includes('id=eq.missing')) {
          return jsonResponse([]);
        }
        return jsonResponse([makeScanRow()]);
      }
      if (method === 'PATCH' && url.includes('status=neq.CONFIRMED')) {
        return jsonResponse([
          makeScanRow({ status: 'FAILED', error_message: 'NO_ITEMS_DETECTED' }),
        ]);
      }
      if (method === 'PATCH' && url.includes('status=in.(UPLOADED,NEEDS_REVIEW,FAILED)')) {
        if (url.includes('id=eq.confirmed')) {
          return jsonResponse([]);
        }
        return jsonResponse([makeScanRow({ status: 'CANCELLED' })]);
      }
      if (method === 'GET' && url.includes('/rest/v1/scan_items?')) {
        return jsonResponse([makeScanItemRow()]);
      }
      if (method === 'PATCH' && url.includes('/rest/v1/scan_items?')) {
        if (url.includes('id=eq.missing')) {
          return jsonResponse([]);
        }
        return jsonResponse([makeScanItemRow({ qty_display: 2, review_status: 'APPROVED' })]);
      }
      if (method === 'PATCH' && url.includes(`/rest/v1/scans?id=eq.${SCAN_ID}`)) {
        return new Response(null, { status: 204 });
      }

      return jsonResponse({ message: `Unexpected ${method} ${url}` }, 500);
    });
    vi.stubGlobal('fetch', fetchMock);

    const repo = new SupabaseScanRepository(TEST_CONFIG);

    expect(await repo.getScanById(ACCESS_TOKEN, SCAN_ID)).toMatchObject({ id: SCAN_ID });
    expect(await repo.getScanById(ACCESS_TOKEN, 'missing')).toBeNull();

    const failed = await repo.markScanFailed(ACCESS_TOKEN, SCAN_ID, 'NO_ITEMS_DETECTED');
    expect(failed.status).toBe('FAILED');
    expect(failed.error_message).toBe('NO_ITEMS_DETECTED');

    const cancelled = await repo.cancelScan(ACCESS_TOKEN, SCAN_ID);
    expect(cancelled.status).toBe('CANCELLED');
    await expect(repo.cancelScan(ACCESS_TOKEN, 'confirmed')).rejects.toMatchObject({
      statusCode: 409,
      code: ERROR_CODES.CONFLICT,
      details: { reason: 'SCAN_INVALID_STATUS' },
    });

    const items = await repo.getScanItems(ACCESS_TOKEN, SCAN_ID);
    expect(items).toHaveLength(1);
    expect(items[0]?.ingredient_name).toBe('Thịt ba chỉ');

    const updatedItem = await repo.updateScanItem(ACCESS_TOKEN, SCAN_ID, ITEM_ID, {
      qty_display: 2,
      review_status: 'APPROVED',
    });
    expect(updatedItem.qty_display).toBe(2);

    await expect(
      repo.updateScanItem(ACCESS_TOKEN, SCAN_ID, 'missing', { qty_display: 1 }),
    ).rejects.toMatchObject({
      statusCode: 404,
      code: ERROR_CODES.NOT_FOUND,
      details: { reason: 'SCAN_ITEM_NOT_FOUND' },
    });

    await expect(
      repo.recalculateScanLineTotal(ACCESS_TOKEN, SCAN_ID, 250000),
    ).resolves.toBeUndefined();
  });

  it('replaceScanItemsAndComplete handles empty items without POST, falls back to subtotal for reconciliation_delta_vnd, and throws 409 when PATCH returns empty', async () => {
    const methods: string[] = [];
    let returnEmptyPatch = false;

    const fetchMock: typeof fetch = vi.fn(async (_input, init) => {
      const method = init?.method ?? 'GET';
      methods.push(method);

      if (method === 'DELETE') {
        return new Response(null, { status: 204 });
      }
      if (method === 'PATCH') {
        if (returnEmptyPatch) {
          return jsonResponse([]);
        }
        return jsonResponse([
          makeScanRow({
            status: 'NEEDS_REVIEW',
            receipt_subtotal_vnd: 50000,
            receipt_discount_vnd: 2000,
            receipt_line_total_vnd: 53000,
            receipt_total_vnd: null,
          }),
        ]);
      }

      return jsonResponse({ message: `Unexpected ${method}` }, 500);
    });
    vi.stubGlobal('fetch', fetchMock);

    const repo = new SupabaseScanRepository(TEST_CONFIG);
    const update: CompleteScanUpdateInput = {
      merchant: null,
      purchased_at: null,
      receipt_subtotal_vnd: 50000,
      receipt_discount_vnd: 2000,
      receipt_line_total_vnd: 53000,
      receipt_total_vnd: null,
      ocr_version: 'azure:prebuilt-receipt',
    };

    const result = await repo.replaceScanItemsAndComplete(ACCESS_TOKEN, SCAN_ID, update, []);
    expect(methods).toEqual(['DELETE', 'PATCH']);
    expect(result.summary).toEqual({
      total_items: 0,
      pending_count: 0,
      approved_count: 0,
      skipped_count: 0,
    });
    // 53000 - 2000 - 50000 = 1000
    expect(result.reconciliation_delta_vnd).toBe(1000);

    returnEmptyPatch = true;
    await expect(
      repo.replaceScanItemsAndComplete(ACCESS_TOKEN, SCAN_ID, update, []),
    ).rejects.toMatchObject({
      statusCode: 409,
      code: ERROR_CODES.CONFLICT,
      details: { reason: 'SCAN_INVALID_STATUS' },
    });
  });
});
