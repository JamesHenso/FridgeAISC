import { AppError } from '../utils/appError.js';

export interface SupabaseHttpConfig {
  supabaseUrl: string;
  supabaseAnonKey: string;
}

interface PostgrestErrorBody {
  code?: string;
  message?: string;
  details?: string | null;
  hint?: string | null;
}

const SCAN_CONFLICT_MESSAGES: Readonly<Record<string, string>> = {
  SCAN_ALREADY_CONFIRMED: 'Bản quét đã được xác nhận trước đó',
  SCAN_INVALID_STATUS: 'Trạng thái bản quét không hợp lệ',
  SCAN_HAS_PENDING_ITEMS: 'Vẫn còn món đang chờ kiểm tra trước khi xác nhận',
  IDEMPOTENCY_KEY_CONFLICT: 'Khóa idempotency đã được sử dụng cho yêu cầu khác',
};

const SCAN_VALIDATION_MESSAGES: Readonly<Record<string, string>> = {
  IDEMPOTENCY_KEY_REQUIRED: 'Thiếu khóa Idempotency-Key',
  INVALID_SCAN_ITEM_QUANTITY: 'Số lượng hoặc đơn vị của món không hợp lệ',
  INVALID_FRIDGE_NAME: 'Tên tủ lạnh không hợp lệ',
  INGREDIENT_NOT_FOUND: 'Nguyên liệu được chọn không tồn tại',
};

export function mapSupabaseError(status: number, body: unknown): AppError {
  const err = (typeof body === 'object' && body !== null ? body : {}) as PostgrestErrorBody;
  const msg = err.message ?? '';

  if (status === 401 || msg.includes('UNAUTHORIZED')) {
    return AppError.unauthorized('Phiên đăng nhập không hợp lệ hoặc đã hết hạn');
  }
  if (status === 403 || err.code === '42501' || msg.includes('FORBIDDEN')) {
    return AppError.forbidden('Bạn không có quyền thực hiện thao tác này');
  }
  if (msg.includes('SCAN_NOT_FOUND')) {
    return AppError.notFound('Không tìm thấy bản quét', { reason: 'SCAN_NOT_FOUND' });
  }
  if (status === 404 || msg.includes('FRIDGE_NOT_FOUND')) {
    return AppError.notFound('Không tìm thấy tài nguyên');
  }

  for (const [reason, message] of Object.entries(SCAN_CONFLICT_MESSAGES)) {
    if (msg.includes(reason)) {
      return AppError.conflict(message, { reason });
    }
  }

  for (const [reason, message] of Object.entries(SCAN_VALIDATION_MESSAGES)) {
    if (msg.includes(reason)) {
      return AppError.badRequest(message, { reason });
    }
  }

  if (err.code === '23503') {
    const fkContext = `${msg} ${err.details ?? ''}`.toLowerCase();
    if (fkContext.includes('ingredient_id') || fkContext.includes('ingredients')) {
      return AppError.badRequest('Nguyên liệu được chọn không tồn tại', {
        reason: 'INGREDIENT_NOT_FOUND',
      });
    }
    return AppError.badRequest('Tham chiếu dữ liệu liên kết không hợp lệ', {
      reason: 'FOREIGN_KEY_VIOLATION',
    });
  }

  if (err.code === '23514' || status === 400) {
    return AppError.badRequest('Dữ liệu không thỏa ràng buộc hợp lệ');
  }
  if (err.code === '23505' || status === 409) {
    return AppError.conflict('Bản ghi đã tồn tại hoặc xung đột dữ liệu');
  }

  return AppError.serviceUnavailable('Không thể kết nối tới dịch vụ dữ liệu');
}

export async function supabaseFetchJson<T>(
  config: SupabaseHttpConfig,
  path: string,
  options: {
    method?: 'GET' | 'POST' | 'PATCH' | 'DELETE';
    accessToken: string;
    body?: unknown;
    headers?: Record<string, string>;
  },
): Promise<T> {
  const baseUrl = config.supabaseUrl.replace(/\/+$/, '');
  const url = `${baseUrl}${path}`;
  const headers: Record<string, string> = {
    apikey: config.supabaseAnonKey,
    Authorization: `Bearer ${options.accessToken}`,
    Accept: 'application/json',
    ...options.headers,
  };

  if (options.body !== undefined) {
    headers['Content-Type'] = 'application/json';
  }

  let response: Response;
  try {
    response = await fetch(url, {
      method: options.method ?? 'GET',
      headers,
      body: options.body !== undefined ? JSON.stringify(options.body) : undefined,
    });
  } catch (cause) {
    throw AppError.serviceUnavailable('Không thể kết nối tới Supabase', {
      cause: cause instanceof Error ? cause.message : 'network_error',
    });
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

  return parsed as T;
}
