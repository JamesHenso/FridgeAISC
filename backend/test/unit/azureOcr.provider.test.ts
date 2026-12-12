import { describe, expect, it, vi } from 'vitest';
import type { OcrInputImage } from '../../src/models/ocr.model.js';
import {
  AZURE_OCR_MAX_IMAGE_BYTES,
  AzureOcrProvider,
} from '../../src/repositories/ocr/azureOcr.provider.js';
import { AppError, ERROR_CODES } from '../../src/utils/appError.js';

function makeImage(overrides: Partial<OcrInputImage> = {}): OcrInputImage {
  return {
    filename: 'page_01.jpg',
    mimeType: 'image/jpeg',
    data: new Uint8Array([0xff, 0xd8, 0xff, 0xe0, 0x00, 0x10]),
    ...overrides,
  };
}

function jsonResponse(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'content-type': 'application/json' },
  });
}

describe('AzureOcrProvider', () => {
  it('scans a single RECEIPT image via /api/receipts/scan and maps fields without trusting ingredient_id', async () => {
    const fetchMock = vi.fn<typeof fetch>().mockResolvedValueOnce(
      jsonResponse({
        mode: 'receipt',
        merchant: 'WinMart+',
        purchased_at: '2026-12-10',
        subtotal_vnd: 85000,
        discount_vnd: 5000,
        total_vnd: 80000,
        items: [
          {
            raw_name: 'THIT BA ROI 500G',
            name: 'Thịt ba rọi',
            ingredient_id: 'stale-csv-id-should-be-ignored',
            qty_display: 0.5,
            unit_display: 'kg',
            unit_price_vnd: 170000,
            price_vnd: 85000,
            expiry_date: '2026-12-20',
          },
        ],
        excluded_items: [],
      }),
    );

    let tick = 1000;
    const provider = new AzureOcrProvider({
      baseUrl: 'http://127.0.0.1:8000/',
      fetchImpl: fetchMock,
      now: () => {
        tick += 120;
        return tick;
      },
    });

    const result = await provider.extract({
      sourceType: 'RECEIPT',
      images: [makeImage()],
    });

    expect(fetchMock).toHaveBeenCalledTimes(1);
    const [url, init] = fetchMock.mock.calls[0]!;
    expect(url).toBe('http://127.0.0.1:8000/api/receipts/scan');
    expect(init?.method).toBe('POST');
    expect(init?.body).toBeInstanceOf(FormData);
    const uploaded = (init?.body as FormData).get('file');
    expect(uploaded).toBeInstanceOf(File);
    expect((uploaded as File).name).toBe('page_01.jpg');
    expect((uploaded as File).type).toBe('image/jpeg');

    expect(result).toEqual({
      providerId: 'azure',
      modelId: 'prebuilt-receipt',
      sourceType: 'RECEIPT',
      merchant: 'WinMart+',
      purchasedAt: '2026-12-10',
      receiptSubtotalVnd: 85000,
      receiptDiscountVnd: 5000,
      receiptTotalVnd: 80000,
      lines: [
        {
          rawName: 'THIT BA ROI 500G',
          normalizedName: 'Thịt ba rọi',
          lineType: 'FOOD',
          purchaseQty: 0.5,
          purchaseUnit: 'kg',
          packQty: null,
          packUnit: null,
          unitPriceVnd: 170000,
          lineDiscountVnd: null,
          lineTotalVnd: 85000,
          expiryDate: null,
          manufacturedAt: null,
          ocrConfidence: null,
        },
      ],
      usage: {
        latencyMs: 120,
        promptTokens: null,
        thoughtsTokens: null,
        outputTokens: null,
        totalTokens: null,
        pagesProcessed: 1,
        estimatedCostUsd: null,
      },
      warnings: [],
    });
  });

  it('merges multi-page RECEIPT scans in order (first merchant/purchasedAt, last totals, concatenated lines)', async () => {
    const fetchMock = vi
      .fn<typeof fetch>()
      .mockResolvedValueOnce(
        jsonResponse({
          mode: 'receipt',
          merchant: 'Co.opmart',
          purchased_at: '2026-12-11',
          subtotal_vnd: null,
          discount_vnd: null,
          total_vnd: null,
          items: [
            {
              raw_name: 'TRUNG GA 10 QUA',
              name: 'Trứng gà',
              qty_display: 10,
              unit_display: 'quả',
              unit_price_vnd: 3500,
              price_vnd: 35000,
            },
          ],
        }),
      )
      .mockResolvedValueOnce(
        jsonResponse({
          mode: 'receipt',
          merchant: 'Second Page Header',
          purchased_at: '2026-12-12',
          subtotal_vnd: 75000,
          discount_vnd: 3000,
          total_vnd: 72000,
          items: [
            {
              raw_name: 'SUA TUOI VINAMILK 1L',
              name: 'Sữa tươi',
              qty_display: 1,
              unit_display: 'l',
              unit_price_vnd: 40000,
              price_vnd: 40000,
            },
          ],
        }),
      );

    const provider = new AzureOcrProvider({
      baseUrl: 'http://127.0.0.1:8000',
      fetchImpl: fetchMock,
    });

    const result = await provider.extract({
      sourceType: 'RECEIPT',
      images: [
        makeImage({ filename: 'page_01.jpg' }),
        makeImage({ filename: 'page_02.png', mimeType: 'image/png' }),
      ],
    });

    expect(fetchMock).toHaveBeenCalledTimes(2);
    expect(result.merchant).toBe('Co.opmart');
    expect(result.purchasedAt).toBe('2026-12-11');
    expect(result.receiptSubtotalVnd).toBe(75000);
    expect(result.receiptDiscountVnd).toBe(3000);
    expect(result.receiptTotalVnd).toBe(72000);
    expect(result.usage.pagesProcessed).toBe(2);
    expect(result.lines.map((l) => l.rawName)).toEqual(['TRUNG GA 10 QUA', 'SUA TUOI VINAMILK 1L']);
  });

  it('scans EXPIRY_LABEL and PRODUCT_LABEL via /api/products/scan with prebuilt-read and preserves expiry/manufactured dates', async () => {
    const fetchMock = vi.fn<typeof fetch>().mockImplementation(async () =>
      jsonResponse({
        mode: 'product',
        manufactured_at: '2026-11-01',
        items: [
          {
            raw_name: 'Sữa chua Vinamilk có đường',
            name: 'Sữa chua',
            qty_display: 4,
            unit_display: 'hộp',
            unit_price_vnd: null,
            price_vnd: null,
            expiry_date: '2026-12-25',
          },
        ],
        excluded_items: [],
      }),
    );

    const provider = new AzureOcrProvider({
      baseUrl: 'http://127.0.0.1:8000',
      fetchImpl: fetchMock,
    });

    for (const sourceType of ['EXPIRY_LABEL', 'PRODUCT_LABEL'] as const) {
      const result = await provider.extract({
        sourceType,
        images: [makeImage({ filename: 'label.png', mimeType: 'image/png' })],
      });

      expect(result.providerId).toBe('azure');
      expect(result.modelId).toBe('prebuilt-read');
      expect(result.sourceType).toBe(sourceType);
      expect(result.lines).toHaveLength(1);
      expect(result.lines[0]?.expiryDate).toBe('2026-12-25');
      expect(result.lines[0]?.manufacturedAt).toBe('2026-11-01');
    }

    expect(fetchMock).toHaveBeenCalledTimes(2);
    expect(fetchMock.mock.calls[0]?.[0]).toBe('http://127.0.0.1:8000/api/products/scan');
    expect(fetchMock.mock.calls[1]?.[0]).toBe('http://127.0.0.1:8000/api/products/scan');
  });

  it('rejects images larger than 4 MB or unsupported MIME types (image/webp) before calling fetch', async () => {
    const fetchMock = vi.fn<typeof fetch>();
    const provider = new AzureOcrProvider({
      baseUrl: 'http://127.0.0.1:8000',
      fetchImpl: fetchMock,
    });

    const oversized = makeImage({
      filename: 'huge.jpg',
      data: new Uint8Array(AZURE_OCR_MAX_IMAGE_BYTES + 1),
    });

    await expect(
      provider.extract({ sourceType: 'RECEIPT', images: [oversized] }),
    ).rejects.toMatchObject({
      statusCode: 413,
      code: ERROR_CODES.PAYLOAD_TOO_LARGE,
    });

    const webpImage = makeImage({
      filename: 'photo.webp',
      mimeType: 'image/webp',
    });

    await expect(
      provider.extract({ sourceType: 'RECEIPT', images: [webpImage] }),
    ).rejects.toMatchObject({
      statusCode: 415,
      code: ERROR_CODES.UNSUPPORTED_MEDIA_TYPE,
    });

    expect(fetchMock).not.toHaveBeenCalled();
  });

  it('retries transient HTTP 502 once and throws AppError(503) on persistent 502 or HTTP 500', async () => {
    const sleepMock = vi.fn<(ms: number) => Promise<void>>().mockResolvedValue(undefined);

    const fetch502 = vi
      .fn<typeof fetch>()
      .mockResolvedValueOnce(new Response('Bad Gateway', { status: 502 }))
      .mockResolvedValueOnce(new Response('Bad Gateway again', { status: 502 }));

    const provider502 = new AzureOcrProvider({
      baseUrl: 'http://127.0.0.1:8000',
      maxRetries: 1,
      fetchImpl: fetch502,
      sleep: sleepMock,
    });

    await expect(
      provider502.extract({ sourceType: 'RECEIPT', images: [makeImage()] }),
    ).rejects.toMatchObject({
      statusCode: 503,
      code: ERROR_CODES.SERVICE_UNAVAILABLE,
    });
    expect(fetch502).toHaveBeenCalledTimes(2);
    expect(sleepMock).toHaveBeenCalledTimes(1);

    const fetch500 = vi
      .fn<typeof fetch>()
      .mockResolvedValueOnce(new Response('Internal Server Error', { status: 500 }));

    const provider500 = new AzureOcrProvider({
      baseUrl: 'http://127.0.0.1:8000',
      maxRetries: 1,
      fetchImpl: fetch500,
      sleep: sleepMock,
    });

    await expect(
      provider500.extract({ sourceType: 'RECEIPT', images: [makeImage()] }),
    ).rejects.toMatchObject({
      statusCode: 503,
      code: ERROR_CODES.SERVICE_UNAVAILABLE,
    });
    expect(fetch500).toHaveBeenCalledTimes(1);
  });

  it('aborts and throws AppError(503) when the request times out (AbortError)', async () => {
    const fetchTimeout = vi.fn<typeof fetch>().mockImplementation(async (_url, init) => {
      return await new Promise<Response>((_resolve, reject) => {
        init?.signal?.addEventListener('abort', () => {
          const abortErr = new Error('The operation was aborted');
          abortErr.name = 'AbortError';
          reject(abortErr);
        });
      });
    });

    const provider = new AzureOcrProvider({
      baseUrl: 'http://127.0.0.1:8000',
      timeoutMs: 25,
      fetchImpl: fetchTimeout,
    });

    await expect(
      provider.extract({ sourceType: 'RECEIPT', images: [makeImage()] }),
    ).rejects.toSatisfy((err: unknown) => {
      return (
        err instanceof AppError &&
        err.statusCode === 503 &&
        err.code === ERROR_CODES.SERVICE_UNAVAILABLE &&
        /timed out/i.test(err.message)
      );
    });
  });
});
