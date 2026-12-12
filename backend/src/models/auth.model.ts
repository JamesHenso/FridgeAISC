export interface AuthenticatedUser {
  id: string;
  email?: string;
  accessToken: string;
}

export interface AuthTokenVerifier {
  verifyAccessToken(accessToken: string): Promise<AuthenticatedUser>;
}
