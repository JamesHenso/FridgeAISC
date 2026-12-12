export interface ApiResult<T = unknown> {
  status: number;
  json: T;
  /** The x-request-id echoed by the server (falls back to the id we sent). */
  requestId: string;
  method: string;
  path: string;
}

export interface ApiOptions {
  token?: string;
  body?: unknown;
  query?: Record<string, string | number | boolean | undefined>;
}

export type ApiCall = <T = unknown>(
  method: string,
  apiPath: string,
  options?: ApiOptions,
) => Promise<ApiResult<T>>;

/**
 * Creates an Express API caller bound to a base URL. Every request carries an
 * `x-request-id` of the form `smoke-<run8>-<seq>` so steps can be correlated in
 * the server logs.
 */
export function createApi(baseUrl: string, runId: string): ApiCall {
  let seq = 0;
  const base = baseUrl.replace(/\/+$/, '');

  return async function api<T = unknown>(
    method: string,
    apiPath: string,
    options: ApiOptions = {},
  ): Promise<ApiResult<T>> {
    const requestId = `smoke-${runId}-${++seq}`;
    const url = new URL(`${base}${apiPath}`);
    for (const [key, value] of Object.entries(options.query ?? {})) {
      if (value !== undefined) url.searchParams.set(key, String(value));
    }

    const res = await fetch(url, {
      method,
      headers: {
        Accept: 'application/json',
        'x-request-id': requestId,
        ...(options.token ? { Authorization: `Bearer ${options.token}` } : {}),
        ...(options.body !== undefined ? { 'Content-Type': 'application/json' } : {}),
      },
      body: options.body !== undefined ? JSON.stringify(options.body) : undefined,
    });

    const text = await res.text();
    let json: unknown = null;
    try {
      json = text.length > 0 ? JSON.parse(text) : null;
    } catch {
      json = { raw: text };
    }

    return {
      status: res.status,
      json: json as T,
      requestId: res.headers.get('x-request-id') ?? requestId,
      method,
      path: apiPath + (url.search ? url.search : ''),
    };
  };
}
