import { describe, expect, it, vi } from 'vitest';
import type { FridgeRepository, FridgeSummary } from '../../../src/models/fridge.model.js';
import { FridgeService, normalizeFridgeName } from '../../../src/services/fridge.service.js';
import { AppError, ERROR_CODES } from '../../../src/utils/appError.js';

const USER_ID = 'user-1';

const FRIDGE_OWNED: FridgeSummary = {
  id: '14832a84-3df0-4973-8c72-a4f5a9f191f0',
  name: 'Tủ bếp chính',
  role: 'OWNER',
};

const FRIDGE_SHARED: FridgeSummary = {
  id: '24b7ebc0-1ae5-45b6-8e8c-1b158e8c2f6b',
  name: 'Tủ chung',
  role: 'EDITOR',
};

function createMockRepo(
  initial: FridgeSummary[] = [FRIDGE_OWNED, FRIDGE_SHARED],
): FridgeRepository {
  return {
    listMyFridges: vi.fn(async () => [...initial]),
    createFridge: vi.fn(async (_token, name) => ({
      fridge_id: '88ea1fa1-d04d-472b-9138-0600b2ffcae2',
      name,
      role: 'OWNER' as const,
    })),
    ensureDefaultFridge: vi.fn(async () => ({
      created: false,
      fridge_id: FRIDGE_OWNED.id,
    })),
    renameFridge: vi.fn(async (_token, fridgeId, name) => ({
      id: fridgeId,
      name,
      role: 'OWNER' as const,
    })),
    joinFridgeByInviteCode: vi.fn(async (_token, inviteCode) => {
      if (inviteCode === 'RATE1234') {
        return { status: 'RATE_LIMITED' as const, retry_after_minutes: 15 };
      }
      if (inviteCode === 'EXPIRED1') {
        return { status: 'INVALID_OR_EXPIRED' as const };
      }
      return {
        status: 'JOINED' as const,
        fridge_id: '99ea1fa1-d04d-472b-9138-0600b2ffcae9',
        name: 'Tủ gia đình',
        role: 'EDITOR' as const,
      };
    }),
    getInviteCode: vi.fn(async (_token, fridgeId) => ({
      fridge_id: fridgeId,
      invite_code: 'ABCD2345',
      expires_at: '2026-11-25T04:00:00Z',
      rotated_at: '2026-11-18T04:00:00Z',
      is_expired: false,
    })),
    rotateInviteCode: vi.fn(async (_token, fridgeId, _ttlDays) => ({
      fridge_id: fridgeId,
      invite_code: 'WXYZ6789',
      expires_at: '2026-11-25T04:00:00Z',
      rotated_at: '2026-11-18T04:00:00Z',
    })),
  };
}

describe('FridgeService', () => {
  it('normalizes extra spaces in fridge names', () => {
    expect(normalizeFridgeName('   Tủ   bếp   chính  ')).toBe('Tủ bếp chính');
  });

  it('creates a fridge when name is valid and unique', async () => {
    const repo = createMockRepo();
    const service = new FridgeService(repo);

    const result = await service.createFridge('jwt-1', USER_ID, '  Tủ   phòng trọ ', 'idem-key-1');

    expect(result).toEqual({
      fridge_id: '88ea1fa1-d04d-472b-9138-0600b2ffcae2',
      name: 'Tủ phòng trọ',
      role: 'OWNER',
    });
    expect(repo.createFridge).toHaveBeenCalledWith('jwt-1', 'Tủ phòng trọ', 'idem-key-1');
  });

  it('rejects duplicate fridge name case-insensitively on create', async () => {
    const repo = createMockRepo();
    const service = new FridgeService(repo);

    await expect(
      service.createFridge('jwt-1', USER_ID, '  tủ BẾP chính  ', 'idem-key-2'),
    ).rejects.toThrow(AppError);

    try {
      await service.createFridge('jwt-1', USER_ID, '  tủ BẾP chính  ', 'idem-key-2');
    } catch (err) {
      expect(err).toBeInstanceOf(AppError);
      const appErr = err as AppError;
      expect(appErr.statusCode).toBe(409);
      expect(appErr.code).toBe(ERROR_CODES.CONFLICT);
    }
  });

  it('rejects blank or overly long fridge names', async () => {
    const repo = createMockRepo();
    const service = new FridgeService(repo);

    await expect(service.createFridge('jwt-1', USER_ID, '   ', 'idem-key-3')).rejects.toMatchObject(
      {
        statusCode: 400,
        code: ERROR_CODES.VALIDATION_ERROR,
      },
    );

    await expect(
      service.createFridge('jwt-1', USER_ID, 'a'.repeat(101), 'idem-key-4'),
    ).rejects.toMatchObject({
      statusCode: 400,
      code: ERROR_CODES.VALIDATION_ERROR,
    });
  });

  it('allows OWNER to rename their fridge, including changing case of its own name', async () => {
    const repo = createMockRepo();
    const service = new FridgeService(repo);

    const renamed = await service.renameFridge('jwt-1', USER_ID, FRIDGE_OWNED.id, 'tủ bếp chính');
    expect(renamed).toEqual({
      id: FRIDGE_OWNED.id,
      name: 'tủ bếp chính',
      role: 'OWNER',
    });
  });

  it('rejects rename when user is EDITOR or VIEWER (403)', async () => {
    const repo = createMockRepo();
    const service = new FridgeService(repo);

    await expect(
      service.renameFridge('jwt-1', USER_ID, FRIDGE_SHARED.id, 'Tủ mới'),
    ).rejects.toMatchObject({
      statusCode: 403,
      code: ERROR_CODES.FORBIDDEN,
    });
  });

  it('rejects rename when target name duplicates another fridge (409)', async () => {
    const repo = createMockRepo();
    const service = new FridgeService(repo);

    await expect(
      service.renameFridge('jwt-1', USER_ID, FRIDGE_OWNED.id, '  tủ CHUNG '),
    ).rejects.toMatchObject({
      statusCode: 409,
      code: ERROR_CODES.CONFLICT,
    });
  });

  it('returns 404 when renaming a fridge the user does not belong to', async () => {
    const repo = createMockRepo();
    const service = new FridgeService(repo);

    await expect(
      service.renameFridge('jwt-1', USER_ID, '99999999-9999-4999-8999-999999999999', 'Tủ khác'),
    ).rejects.toMatchObject({
      statusCode: 404,
      code: ERROR_CODES.NOT_FOUND,
    });
  });

  it('normalizes and joins a fridge by invite code, mapping invalid and rate-limited states', async () => {
    const repo = createMockRepo();
    const service = new FridgeService(repo);

    const joined = await service.joinFridge('jwt-1', '  ab cd 2345 ');
    expect(joined.status).toBe('JOINED');
    expect(repo.joinFridgeByInviteCode).toHaveBeenCalledWith('jwt-1', 'ABCD2345');

    await expect(service.joinFridge('jwt-1', 'SHORT')).rejects.toMatchObject({
      statusCode: 400,
      code: ERROR_CODES.VALIDATION_ERROR,
    });

    await expect(service.joinFridge('jwt-1', 'EXPIRED1')).rejects.toMatchObject({
      statusCode: 400,
      code: ERROR_CODES.VALIDATION_ERROR,
    });

    await expect(service.joinFridge('jwt-1', 'RATE1234')).rejects.toMatchObject({
      statusCode: 429,
      code: ERROR_CODES.RATE_LIMITED,
    });
  });

  it('returns the invite code for an OWNER fridge', async () => {
    const repo = createMockRepo();
    const service = new FridgeService(repo);

    const result = await service.getInviteCode('jwt-1', USER_ID, FRIDGE_OWNED.id);
    expect(result).toEqual({
      fridge_id: FRIDGE_OWNED.id,
      invite_code: 'ABCD2345',
      expires_at: '2026-11-25T04:00:00Z',
      rotated_at: '2026-11-18T04:00:00Z',
      is_expired: false,
    });
    expect(repo.getInviteCode).toHaveBeenCalledWith('jwt-1', FRIDGE_OWNED.id);
  });

  it('passes null/expired invite code results through unchanged', async () => {
    const repo = createMockRepo();
    vi.mocked(repo.getInviteCode).mockResolvedValueOnce({
      fridge_id: FRIDGE_OWNED.id,
      invite_code: null,
      expires_at: null,
      rotated_at: null,
      is_expired: true,
    });
    const service = new FridgeService(repo);

    const result = await service.getInviteCode('jwt-1', USER_ID, FRIDGE_OWNED.id);
    expect(result.invite_code).toBeNull();
    expect(result.is_expired).toBe(true);
  });

  it('rejects invite code read for EDITOR/VIEWER (403) and non-member (404)', async () => {
    const repo = createMockRepo();
    const service = new FridgeService(repo);

    await expect(service.getInviteCode('jwt-1', USER_ID, FRIDGE_SHARED.id)).rejects.toMatchObject({
      statusCode: 403,
      code: ERROR_CODES.FORBIDDEN,
    });
    await expect(
      service.getInviteCode('jwt-1', USER_ID, 'fd107223-230c-4161-88c1-a3202ac0b2e6'),
    ).rejects.toMatchObject({
      statusCode: 404,
      code: ERROR_CODES.NOT_FOUND,
    });
    expect(repo.getInviteCode).not.toHaveBeenCalled();
  });

  it('rotates invite code for OWNER with valid ttl and blocks others', async () => {
    const repo = createMockRepo();
    const service = new FridgeService(repo);

    const rotated = await service.rotateInviteCode('jwt-1', USER_ID, FRIDGE_OWNED.id, 14);
    expect(rotated.invite_code).toBe('WXYZ6789');
    expect(repo.rotateInviteCode).toHaveBeenCalledWith('jwt-1', FRIDGE_OWNED.id, 14);

    await expect(
      service.rotateInviteCode('jwt-1', USER_ID, FRIDGE_SHARED.id, 7),
    ).rejects.toMatchObject({
      statusCode: 403,
      code: ERROR_CODES.FORBIDDEN,
    });
    await expect(
      service.rotateInviteCode('jwt-1', USER_ID, 'fd107223-230c-4161-88c1-a3202ac0b2e6', 7),
    ).rejects.toMatchObject({
      statusCode: 404,
      code: ERROR_CODES.NOT_FOUND,
    });
  });

  it('rejects ttl_days outside 1..30 or non-integer', async () => {
    const repo = createMockRepo();
    const service = new FridgeService(repo);

    for (const badTtl of [0, 31, 2.5, Number.NaN]) {
      await expect(
        service.rotateInviteCode('jwt-1', USER_ID, FRIDGE_OWNED.id, badTtl),
      ).rejects.toMatchObject({
        statusCode: 400,
        code: ERROR_CODES.VALIDATION_ERROR,
      });
    }
    expect(repo.rotateInviteCode).not.toHaveBeenCalled();
  });

  it('forwards the authenticated userId to listMyFridges', async () => {
    const repo = createMockRepo();
    const service = new FridgeService(repo);

    await service.listMyFridges('jwt-1', USER_ID);
    await service.renameFridge('jwt-1', USER_ID, FRIDGE_OWNED.id, 'Tủ mới 2');

    expect(repo.listMyFridges).toHaveBeenCalledWith('jwt-1', USER_ID);
    expect(vi.mocked(repo.listMyFridges).mock.calls).toHaveLength(2);
  });

  it('denies rename and invite access when the member row role is not OWNER', async () => {
    // Regression: a shared fridge must only surface the caller's own
    // membership row (EDITOR here), never another member's OWNER row.
    const memberRowOnly = createMockRepo([FRIDGE_SHARED]);
    const service = new FridgeService(memberRowOnly);

    await expect(
      service.renameFridge('jwt-1', USER_ID, FRIDGE_SHARED.id, 'Tủ mới'),
    ).rejects.toMatchObject({
      statusCode: 403,
      code: ERROR_CODES.FORBIDDEN,
      message: 'Chỉ chủ tủ (OWNER) mới có quyền đổi tên tủ lạnh',
    });
    await expect(service.getInviteCode('jwt-1', USER_ID, FRIDGE_SHARED.id)).rejects.toMatchObject({
      statusCode: 403,
      code: ERROR_CODES.FORBIDDEN,
    });
    await expect(
      service.rotateInviteCode('jwt-1', USER_ID, FRIDGE_SHARED.id, 7),
    ).rejects.toMatchObject({
      statusCode: 403,
      code: ERROR_CODES.FORBIDDEN,
    });
    expect(memberRowOnly.renameFridge).not.toHaveBeenCalled();
    expect(memberRowOnly.getInviteCode).not.toHaveBeenCalled();
    expect(memberRowOnly.rotateInviteCode).not.toHaveBeenCalled();
  });
});
