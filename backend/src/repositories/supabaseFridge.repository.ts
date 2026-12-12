import type {
  CreateFridgeResult,
  EnsureDefaultFridgeResult,
  FridgeRepository,
  FridgeRole,
  FridgeSummary,
  GetInviteCodeResult,
  JoinFridgeRpcResult,
  RenameFridgeResult,
  RotateInviteCodeResult,
} from '../models/fridge.model.js';
import { AppError } from '../utils/appError.js';
import { type SupabaseHttpConfig, supabaseFetchJson } from './supabaseClient.js';

interface FridgeMemberRow {
  role: FridgeRole;
  fridge: {
    id: string;
    name: string;
  } | null;
}

interface UpdatedFridgeRow {
  id: string;
  name: string;
}

export class SupabaseFridgeRepository implements FridgeRepository {
  constructor(private readonly config: SupabaseHttpConfig) {}

  async listMyFridges(accessToken: string, userId: string): Promise<FridgeSummary[]> {
    const rows = await supabaseFetchJson<FridgeMemberRow[]>(
      this.config,
      `/rest/v1/fridge_members?select=role,fridge:fridges(id,name)&user_id=eq.${encodeURIComponent(userId)}&order=joined_at.asc`,
      { method: 'GET', accessToken },
    );

    return rows
      .filter((row): row is FridgeMemberRow & { fridge: { id: string; name: string } } => {
        return row.fridge !== null;
      })
      .map((row) => ({
        id: row.fridge.id,
        name: row.fridge.name,
        role: row.role,
      }));
  }

  async createFridge(
    accessToken: string,
    name: string,
    idempotencyKey: string,
  ): Promise<CreateFridgeResult> {
    return supabaseFetchJson<CreateFridgeResult>(this.config, '/rest/v1/rpc/create_fridge', {
      method: 'POST',
      accessToken,
      body: {
        p_name: name,
        p_idempotency_key: idempotencyKey,
      },
    });
  }

  async ensureDefaultFridge(accessToken: string): Promise<EnsureDefaultFridgeResult> {
    return supabaseFetchJson<EnsureDefaultFridgeResult>(
      this.config,
      '/rest/v1/rpc/ensure_default_fridge',
      {
        method: 'POST',
        accessToken,
        body: {},
      },
    );
  }

  async renameFridge(
    accessToken: string,
    fridgeId: string,
    name: string,
  ): Promise<RenameFridgeResult> {
    const encodedId = encodeURIComponent(fridgeId);
    const rows = await supabaseFetchJson<UpdatedFridgeRow[]>(
      this.config,
      `/rest/v1/fridges?id=eq.${encodedId}&select=id,name`,
      {
        method: 'PATCH',
        accessToken,
        headers: { Prefer: 'return=representation' },
        body: { name },
      },
    );

    const updated = rows[0];
    if (!updated) {
      throw AppError.forbidden('Không thể đổi tên tủ lạnh. Kiểm tra quyền OWNER.');
    }

    return {
      id: updated.id,
      name: updated.name,
      role: 'OWNER',
    };
  }

  async joinFridgeByInviteCode(
    accessToken: string,
    inviteCode: string,
  ): Promise<JoinFridgeRpcResult> {
    return supabaseFetchJson<JoinFridgeRpcResult>(
      this.config,
      '/rest/v1/rpc/join_fridge_by_invite_code',
      {
        method: 'POST',
        accessToken,
        body: {
          p_code: inviteCode,
        },
      },
    );
  }

  async getInviteCode(accessToken: string, fridgeId: string): Promise<GetInviteCodeResult> {
    return supabaseFetchJson<GetInviteCodeResult>(
      this.config,
      '/rest/v1/rpc/get_fridge_invite_code',
      {
        method: 'POST',
        accessToken,
        body: {
          p_fridge_id: fridgeId,
        },
      },
    );
  }

  async rotateInviteCode(
    accessToken: string,
    fridgeId: string,
    ttlDays: number,
  ): Promise<RotateInviteCodeResult> {
    return supabaseFetchJson<RotateInviteCodeResult>(
      this.config,
      '/rest/v1/rpc/rotate_fridge_invite_code',
      {
        method: 'POST',
        accessToken,
        body: {
          p_fridge_id: fridgeId,
          p_ttl_days: ttlDays,
        },
      },
    );
  }
}
