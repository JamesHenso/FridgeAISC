import type { AuthenticatedUser, AuthTokenVerifier } from '../models/auth.model.js';
import { AppError } from '../utils/appError.js';
import { type SupabaseHttpConfig, supabaseFetchJson } from './supabaseClient.js';

interface SupabaseAuthUserResponse {
  id?: string;
  email?: string;
}

export class SupabaseAuthVerifier implements AuthTokenVerifier {
  constructor(private readonly config: SupabaseHttpConfig) {}

  async verifyAccessToken(accessToken: string): Promise<AuthenticatedUser> {
    let user: SupabaseAuthUserResponse;
    try {
      user = await supabaseFetchJson<SupabaseAuthUserResponse>(this.config, '/auth/v1/user', {
        method: 'GET',
        accessToken,
      });
    } catch (err) {
      if (err instanceof AppError && (err.statusCode === 401 || err.statusCode === 403)) {
        throw AppError.unauthorized('Phiên đăng nhập không hợp lệ hoặc đã hết hạn');
      }
      throw err;
    }

    if (!user.id) {
      throw AppError.unauthorized('Token xác thực không hợp lệ');
    }

    return {
      id: user.id,
      email: user.email,
      accessToken,
    };
  }
}
