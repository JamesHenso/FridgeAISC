import type { OcrInputImage, SupportedOcrMimeType } from '../models/ocr.model.js';
import type { ReceiptStorageClient } from '../models/scan.model.js';
import { AppError } from '../utils/appError.js';
import type { SupabaseHttpConfig } from './supabaseClient.js';

export const MAX_RECEIPT_IMAGE_BYTES = 10 * 1024 * 1024;

export interface SupabaseStorageClientOptions {
  readonly maxBytes?: number;
  readonly fetchImpl?: typeof fetch;
}

interface SupabaseStorageErrorBody {
  statusCode?: string | number;
  error?: string;
  message?: string;
}

/**
 * Identifies JPEG, PNG, or WebP images solely from leading file magic bytes.
 */
export function detectImageMimeFromMagicBytes(bytes: Uint8Array): SupportedOcrMimeType | null {
  if (bytes.length >= 3 && bytes[0] === 0xff && bytes[1] === 0xd8 && bytes[2] === 0xff) {
    return 'image/jpeg';
  }

  if (
    bytes.length >= 8 &&
    bytes[0] === 0x89 &&
    bytes[1] === 0x50 &&
    bytes[2] === 0x4e &&
    bytes[3] === 0x47 &&
    bytes[4] === 0x0d &&
    bytes[5] === 0x0a &&
    bytes[6] === 0x1a &&
    bytes[7] === 0x0a
  ) {
    return 'image/png';
  }

  if (
    bytes.length >= 12 &&
    bytes[0] === 0x52 &&
    bytes[1] === 0x49 &&
    bytes[2] === 0x46 &&
    bytes[3] === 0x46 &&
    bytes[8] === 0x57 &&
    bytes[9] === 0x45 &&
    bytes[10] === 0x42 &&
    bytes[11] === 0x50
  ) {
    return 'image/webp';
  }

  return null;
}

function mapStorageError(status: number, body: unknown): AppError {
  const err = (typeof body === 'object' && body !== null ? body : {}) as SupabaseStorageErrorBody;
  const statusCode = err.statusCode !== undefined ? String(err.statusCode) : '';
  const error = (err.error ?? '').toLowerCase();
  const message = (err.message ?? '').toLowerCase();

  if (status === 401 || statusCode === '401') {
    return AppError.unauthorized('Phiên đăng nhập không hợp lệ hoặc đã hết hạn');
  }
  if (status === 403 || statusCode === '403') {
    return AppError.forbidden('Bạn không có quyền truy cập ảnh hóa đơn này');
  }
  if (
    status === 404 ||
    (status === 400 &&
      (statusCode === '404' || error.includes('not_found') || message.includes('not found')))
  ) {
    return AppError.notFound('Không tìm thấy ảnh hóa đơn trong Storage', {
      reason: 'STORAGE_OBJECT_NOT_FOUND',
    });
  }
  if (status === 413) {
    return AppError.payloadTooLarge('Dung lượng ảnh hóa đơn vượt quá giới hạn cho phép', {
      reason: 'IMAGE_TOO_LARGE',
    });
  }
  if (status === 400) {
    return AppError.badRequest(err.message || 'Yêu cầu tải ảnh từ Storage không hợp lệ');
  }

  return AppError.serviceUnavailable('Không thể tải ảnh hóa đơn từ Supabase Storage');
}

/**
 * Downloads receipt images from the private Supabase Storage `receipts` bucket
 * using the caller's JWT and enforces size and magic-byte constraints.
 */
export class SupabaseStorageClient implements ReceiptStorageClient {
  private readonly maxBytes: number;
  private readonly customFetch?: typeof fetch;

  constructor(
    private readonly config: SupabaseHttpConfig,
    options: SupabaseStorageClientOptions = {},
  ) {
    this.maxBytes = options.maxBytes ?? MAX_RECEIPT_IMAGE_BYTES;
    this.customFetch = options.fetchImpl;
  }

  async downloadReceiptImage(accessToken: string, storagePath: string): Promise<OcrInputImage> {
    const segments = storagePath.split('/').filter(Boolean);
    if (segments.length === 0 || segments.some((segment) => segment === '.' || segment === '..')) {
      throw AppError.badRequest('Đường dẫn ảnh hóa đơn không hợp lệ', {
        reason: 'INVALID_STORAGE_PATH',
      });
    }

    const encodedPath = segments.map(encodeURIComponent).join('/');
    const filename = segments[segments.length - 1] ?? 'receipt.jpg';
    const baseUrl = this.config.supabaseUrl.replace(/\/+$/, '');
    const url = `${baseUrl}/storage/v1/object/authenticated/receipts/${encodedPath}`;
    const fetchFn = this.customFetch ?? fetch;

    let response: Response;
    try {
      response = await fetchFn(url, {
        method: 'GET',
        headers: {
          apikey: this.config.supabaseAnonKey,
          Authorization: `Bearer ${accessToken}`,
        },
      });
    } catch (cause) {
      throw AppError.serviceUnavailable('Không thể kết nối tới Supabase Storage', {
        cause: cause instanceof Error ? cause.message : 'network_error',
      });
    }

    if (!response.ok) {
      const text = await response.text().catch(() => '');
      let parsed: unknown = null;
      if (text.length > 0) {
        try {
          parsed = JSON.parse(text);
        } catch {
          parsed = { message: text };
        }
      }
      throw mapStorageError(response.status, parsed);
    }

    const contentLengthHeader = response.headers.get('content-length');
    if (contentLengthHeader !== null && contentLengthHeader.trim() !== '') {
      const contentLength = Number(contentLengthHeader);
      if (Number.isFinite(contentLength) && contentLength > this.maxBytes) {
        await response.body?.cancel().catch(() => {});
        throw AppError.payloadTooLarge('Dung lượng ảnh hóa đơn vượt quá giới hạn cho phép', {
          reason: 'IMAGE_TOO_LARGE',
        });
      }
    }

    let arrayBuffer: ArrayBuffer;
    try {
      arrayBuffer = await response.arrayBuffer();
    } catch (cause) {
      throw AppError.serviceUnavailable('Không thể đọc dữ liệu ảnh từ Supabase Storage', {
        cause: cause instanceof Error ? cause.message : 'read_error',
      });
    }

    const data = new Uint8Array(arrayBuffer);
    if (data.byteLength > this.maxBytes) {
      throw AppError.payloadTooLarge('Dung lượng ảnh hóa đơn vượt quá giới hạn cho phép', {
        reason: 'IMAGE_TOO_LARGE',
      });
    }

    const mimeType = detectImageMimeFromMagicBytes(data);
    if (!mimeType) {
      throw AppError.unsupportedMediaType(
        'Định dạng ảnh không được hỗ trợ (chỉ hỗ trợ JPEG, PNG, WebP)',
        { reason: 'UNSUPPORTED_IMAGE_FORMAT' },
      );
    }

    return {
      filename,
      mimeType,
      data,
    };
  }
}
