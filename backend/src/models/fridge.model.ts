export type FridgeRole = 'OWNER' | 'EDITOR' | 'VIEWER';

export interface FridgeSummary {
  id: string;
  name: string;
  role: FridgeRole;
}

export interface CreateFridgeResult {
  fridge_id: string;
  name: string;
  role: 'OWNER';
}

export interface EnsureDefaultFridgeResult {
  created: boolean;
  fridge_id: string;
  name?: string;
}

export interface RenameFridgeResult {
  id: string;
  name: string;
  role: 'OWNER';
}

export interface GetInviteCodeResult {
  fridge_id: string;
  invite_code: string | null;
  expires_at: string | null;
  rotated_at: string | null;
  is_expired: boolean;
}

export interface RotateInviteCodeResult {
  fridge_id: string;
  invite_code: string;
  expires_at: string;
  rotated_at: string;
}

export interface JoinFridgeResult {
  status: 'JOINED' | 'ALREADY_MEMBER';
  fridge_id: string;
  name: string;
  role: FridgeRole;
}

export type JoinFridgeRpcResult =
  | JoinFridgeResult
  | {
      status: 'INVALID_OR_EXPIRED';
    }
  | {
      status: 'RATE_LIMITED';
      retry_after_minutes?: number;
    };

export interface UserSettings {
  user_id: string;
  expiry_reminder_enabled: boolean;
  reminder_lead_days: 3 | 5 | 7;
  quiet_hours_start: string;
  quiet_hours_end: string;
  timezone: string;
  active_fridge_id: string | null;
}

export interface UpdateSettingsInput {
  expiry_reminder_enabled?: boolean;
  reminder_lead_days?: 3 | 5 | 7;
  quiet_hours_start?: string;
  quiet_hours_end?: string;
  timezone?: string;
  active_fridge_id?: string | null;
}

export interface FridgeRepository {
  listMyFridges(accessToken: string, userId: string): Promise<FridgeSummary[]>;
  createFridge(
    accessToken: string,
    name: string,
    idempotencyKey: string,
  ): Promise<CreateFridgeResult>;
  ensureDefaultFridge(accessToken: string): Promise<EnsureDefaultFridgeResult>;
  renameFridge(accessToken: string, fridgeId: string, name: string): Promise<RenameFridgeResult>;
  joinFridgeByInviteCode(accessToken: string, inviteCode: string): Promise<JoinFridgeRpcResult>;
  getInviteCode(accessToken: string, fridgeId: string): Promise<GetInviteCodeResult>;
  rotateInviteCode(
    accessToken: string,
    fridgeId: string,
    ttlDays: number,
  ): Promise<RotateInviteCodeResult>;
}

export interface SettingsRepository {
  getSettings(accessToken: string): Promise<UserSettings>;
  updateSettings(
    accessToken: string,
    userId: string,
    input: UpdateSettingsInput,
  ): Promise<UserSettings>;
}
