export interface Session {
  accessToken: string;
  userId: string;
}

export interface SupaConfig {
  supabaseUrl: string;
  supabaseAnonKey: string;
}

export interface SupaResult<T> {
  status: number;
  json: T;
  headers: Record<string, string>;
}

/** GoTrue password grant, same call the app/backend live tests use. */
export async function signIn(
  config: SupaConfig,
  email: string,
  password: string,
): Promise<Session> {
  const res = await fetch(`${config.supabaseUrl}/auth/v1/token?grant_type=password`, {
    method: 'POST',
    headers: { apikey: config.supabaseAnonKey, 'Content-Type': 'application/json' },
    body: JSON.stringify({ email, password }),
  });
  if (!res.ok) {
    throw new Error(`sign-in failed: HTTP ${res.status}`);
  }
  const body = (await res.json()) as { access_token: string; user: { id: string } };
  return { accessToken: body.access_token, userId: body.user.id };
}

/** Direct PostgREST call with the end-user JWT (RLS applies, same as the app's Supabase SDK). */
export async function postgrest<T>(
  config: SupaConfig,
  token: string,
  method: 'GET' | 'POST' | 'PATCH' | 'DELETE',
  apiPath: string,
  body?: unknown,
  extraHeaders?: Record<string, string>,
): Promise<SupaResult<T>> {
  const res = await fetch(`${config.supabaseUrl}/rest/v1${apiPath}`, {
    method,
    headers: {
      apikey: config.supabaseAnonKey,
      Authorization: `Bearer ${token}`,
      Accept: 'application/json',
      ...(body !== undefined ? { 'Content-Type': 'application/json' } : {}),
      ...extraHeaders,
    },
    body: body !== undefined ? JSON.stringify(body) : undefined,
  });
  const text = await res.text();
  let json: unknown = null;
  try {
    json = text.length > 0 ? JSON.parse(text) : null;
  } catch {
    json = { raw: text };
  }
  return { status: res.status, json: json as T, headers: headersToObject(res.headers) };
}

/** PostgREST RPC call (POST /rest/v1/rpc/<fn>). */
export function rpc<T>(
  config: SupaConfig,
  token: string,
  fn: string,
  args: Record<string, unknown>,
): Promise<SupaResult<T>> {
  return postgrest<T>(config, token, 'POST', `/rpc/${fn}`, args);
}

function headersToObject(headers: Headers): Record<string, string> {
  const out: Record<string, string> = {};
  headers.forEach((value, key) => {
    out[key] = value;
  });
  return out;
}
