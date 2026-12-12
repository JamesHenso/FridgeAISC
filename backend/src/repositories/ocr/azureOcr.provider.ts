import type {
  OcrExtractedLine,
  OcrExtractionResult,
  OcrExtractRequest,
  OcrInputImage,
  OcrProvider,
} from '../../models/ocr.model.js';
import { AppError } from '../../utils/appError.js';

export const AZURE_OCR_MAX_IMAGE_BYTES = 4 * 1024 * 1024;
export const AZURE_OCR_SUPPORTED_MIME_TYPES = new Set<string>(['image/jpeg', 'image/png']);

const DEFAULT_TIMEOUT_MS = 25_000;
const DEFAULT_MAX_RETRIES = 1;
const DEFAULT_RETRY_BASE_DELAY_MS = 250;

export interface AzureOcrProviderConfig {
  readonly baseUrl: string;
  readonly timeoutMs?: number;
  readonly maxRetries?: number;
  readonly retryBaseDelayMs?: number;
  readonly fetchImpl?: typeof fetch;
  readonly sleep?: (ms: number) => Promise<void>;
  readonly now?: () => number;
}

interface AzureOcrRawItem {
  readonly raw_name?: unknown;
  readonly name?: unknown;
  readonly qty_display?: unknown;
  readonly unit_display?: unknown;
  readonly unit_price_vnd?: unknown;
  readonly price_vnd?: unknown;
  readonly expiry_date?: unknown;
}

interface AzureOcrPageResponse {
  readonly merchant?: unknown;
  readonly purchased_at?: unknown;
  readonly subtotal_vnd?: unknown;
  readonly discount_vnd?: unknown;
  readonly total_vnd?: unknown;
  readonly manufactured_at?: unknown;
  readonly items?: unknown;
}

function toNonEmptyString(value: unknown): string | null {
  if (typeof value !== 'string') {
    return null;
  }
  const trimmed = value.trim();
  return trimmed.length > 0 ? trimmed : null;
}

function toFiniteNumber(value: unknown): number | null {
  if (typeof value === 'number' && Number.isFinite(value)) {
    return value;
  }
  return null;
}

function isAbortError(error: unknown): boolean {
  return (
    error instanceof Error &&
    (error.name === 'AbortError' || error.message.toLowerCase().includes('abort'))
  );
}

function isRetryableStatus(status: number): boolean {
  return status === 502 || status === 503;
}

async function defaultSleep(ms: number): Promise<void> {
  await new Promise((resolve) => {
    setTimeout(resolve, ms);
  });
}

function mapRawItemToLine(
  item: AzureOcrRawItem,
  isReceipt: boolean,
  pageManufacturedAt: string | null,
): OcrExtractedLine | null {
  const rawName = toNonEmptyString(item.raw_name);
  if (!rawName) {
    return null;
  }

  return {
    rawName,
    normalizedName: toNonEmptyString(item.name),
    lineType: 'FOOD',
    purchaseQty: toFiniteNumber(item.qty_display),
    purchaseUnit: toNonEmptyString(item.unit_display),
    packQty: null,
    packUnit: null,
    unitPriceVnd: toFiniteNumber(item.unit_price_vnd),
    lineDiscountVnd: null,
    lineTotalVnd: toFiniteNumber(item.price_vnd),
    expiryDate: isReceipt ? null : toNonEmptyString(item.expiry_date),
    manufacturedAt: isReceipt ? null : pageManufacturedAt,
    ocrConfidence: null,
  };
}

/**
 * OCR provider adapter bridging Node backend to the Python Azure Document Intelligence
 * FastAPI microservice (`ocr-model/`).
 */
export class AzureOcrProvider implements OcrProvider {
  public readonly id = 'azure';
  public readonly modelId = 'prebuilt-receipt';

  private readonly baseUrl: string;
  private readonly timeoutMs: number;
  private readonly maxRetries: number;
  private readonly retryBaseDelayMs: number;
  private readonly fetchImpl: typeof fetch;
  private readonly sleep: (ms: number) => Promise<void>;
  private readonly now: () => number;

  constructor(config: AzureOcrProviderConfig) {
    const trimmedBaseUrl = config.baseUrl.trim().replace(/\/+$/, '');
    if (!trimmedBaseUrl) {
      throw new Error('AzureOcrProvider requires a non-empty baseUrl');
    }
    this.baseUrl = trimmedBaseUrl;
    this.timeoutMs = config.timeoutMs ?? DEFAULT_TIMEOUT_MS;
    this.maxRetries = config.maxRetries ?? DEFAULT_MAX_RETRIES;
    this.retryBaseDelayMs = config.retryBaseDelayMs ?? DEFAULT_RETRY_BASE_DELAY_MS;
    this.fetchImpl = config.fetchImpl ?? fetch;
    this.sleep = config.sleep ?? defaultSleep;
    this.now = config.now ?? (() => Date.now());
  }

  async extract(request: OcrExtractRequest): Promise<OcrExtractionResult> {
    if (request.images.length === 0) {
      throw AppError.badRequest('OCR request requires at least one image');
    }

    for (const image of request.images) {
      this.validateImage(image);
    }

    const isReceipt = request.sourceType === 'RECEIPT';
    const endpointPath = isReceipt ? '/api/receipts/scan' : '/api/products/scan';
    const endpointUrl = `${this.baseUrl}${endpointPath}`;
    const modelId = isReceipt ? 'prebuilt-receipt' : 'prebuilt-read';

    const startedAt = this.now();

    let merchant: string | null = null;
    let purchasedAt: string | null = null;
    let receiptSubtotalVnd: number | null = null;
    let receiptDiscountVnd: number | null = null;
    let receiptTotalVnd: number | null = null;
    const lines: OcrExtractedLine[] = [];

    for (const image of request.images) {
      const page = await this.scanSingleImage(endpointUrl, image);

      const pageMerchant = toNonEmptyString(page.merchant);
      if (merchant === null && pageMerchant !== null) {
        merchant = pageMerchant;
      }

      const pagePurchasedAt = toNonEmptyString(page.purchased_at);
      if (purchasedAt === null && pagePurchasedAt !== null) {
        purchasedAt = pagePurchasedAt;
      }

      const pageSubtotal = toFiniteNumber(page.subtotal_vnd);
      if (pageSubtotal !== null) {
        receiptSubtotalVnd = pageSubtotal;
      }

      const pageDiscount = toFiniteNumber(page.discount_vnd);
      if (pageDiscount !== null) {
        receiptDiscountVnd = pageDiscount;
      }

      const pageTotal = toFiniteNumber(page.total_vnd);
      if (pageTotal !== null) {
        receiptTotalVnd = pageTotal;
      }

      const pageManufacturedAt = toNonEmptyString(page.manufactured_at);
      if (Array.isArray(page.items)) {
        for (const rawItem of page.items) {
          if (rawItem && typeof rawItem === 'object') {
            const mapped = mapRawItemToLine(
              rawItem as AzureOcrRawItem,
              isReceipt,
              pageManufacturedAt,
            );
            if (mapped) {
              lines.push(mapped);
            }
          }
        }
      }
    }

    const latencyMs = Math.max(0, this.now() - startedAt);

    return {
      providerId: this.id,
      modelId,
      sourceType: request.sourceType,
      merchant,
      purchasedAt,
      receiptSubtotalVnd,
      receiptDiscountVnd,
      receiptTotalVnd,
      lines,
      usage: {
        latencyMs,
        promptTokens: null,
        thoughtsTokens: null,
        outputTokens: null,
        totalTokens: null,
        pagesProcessed: request.images.length,
        estimatedCostUsd: null,
      },
      warnings: [],
    };
  }

  private validateImage(image: OcrInputImage): void {
    if (!AZURE_OCR_SUPPORTED_MIME_TYPES.has(image.mimeType)) {
      throw AppError.unsupportedMediaType(
        `Azure OCR only supports image/jpeg and image/png (got ${image.mimeType})`,
        { filename: image.filename, mimeType: image.mimeType },
      );
    }

    if (image.data.byteLength === 0) {
      throw AppError.badRequest(`Image ${image.filename} is empty`, {
        filename: image.filename,
      });
    }

    if (image.data.byteLength > AZURE_OCR_MAX_IMAGE_BYTES) {
      throw AppError.payloadTooLarge(
        `Image ${image.filename} exceeds the 4 MB Azure Document Intelligence limit`,
        {
          filename: image.filename,
          sizeBytes: image.data.byteLength,
          maxBytes: AZURE_OCR_MAX_IMAGE_BYTES,
        },
      );
    }
  }

  private async scanSingleImage(
    endpointUrl: string,
    image: OcrInputImage,
  ): Promise<AzureOcrPageResponse> {
    let lastError: unknown;

    for (let attempt = 0; attempt <= this.maxRetries; attempt++) {
      const controller = new AbortController();
      const timeoutHandle = setTimeout(() => {
        controller.abort();
      }, this.timeoutMs);

      try {
        const formData = new FormData();
        const bytes = new Uint8Array(image.data);
        const blob = new Blob([bytes], { type: image.mimeType });
        formData.append('file', blob, image.filename);

        const response = await this.fetchImpl(endpointUrl, {
          method: 'POST',
          body: formData,
          signal: controller.signal,
        });

        clearTimeout(timeoutHandle);

        if (!response.ok) {
          const errorBody = await this.safeReadText(response);
          const error = AppError.serviceUnavailable(
            `Azure OCR service error (${response.status})${errorBody ? `: ${errorBody}` : ''}`,
            { status: response.status, endpoint: endpointUrl },
          );

          if (isRetryableStatus(response.status) && attempt < this.maxRetries) {
            lastError = error;
            await this.sleep(this.retryBaseDelayMs * (attempt + 1));
            continue;
          }

          throw error;
        }

        const payload = (await response.json()) as unknown;
        if (!payload || typeof payload !== 'object' || Array.isArray(payload)) {
          throw AppError.serviceUnavailable('Azure OCR service returned an invalid JSON payload', {
            endpoint: endpointUrl,
          });
        }

        return payload as AzureOcrPageResponse;
      } catch (error) {
        clearTimeout(timeoutHandle);

        if (error instanceof AppError) {
          throw error;
        }

        if (isAbortError(error)) {
          throw AppError.serviceUnavailable(
            `Azure OCR request timed out after ${this.timeoutMs}ms`,
            { endpoint: endpointUrl, timeoutMs: this.timeoutMs },
          );
        }

        lastError = error;
        if (attempt < this.maxRetries) {
          await this.sleep(this.retryBaseDelayMs * (attempt + 1));
          continue;
        }

        const message = error instanceof Error ? error.message : String(error);
        throw AppError.serviceUnavailable(`Azure OCR network error: ${message}`, {
          endpoint: endpointUrl,
        });
      }
    }

    throw lastError instanceof AppError
      ? lastError
      : AppError.serviceUnavailable('Azure OCR request failed');
  }

  private async safeReadText(response: Response): Promise<string> {
    try {
      return (await response.text()).trim().slice(0, 300);
    } catch {
      return '';
    }
  }
}
