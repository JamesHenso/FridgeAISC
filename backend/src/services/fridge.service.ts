import type {
  CreateFridgeResult,
  EnsureDefaultFridgeResult,
  FridgeRepository,
  FridgeSummary,
  GetInviteCodeResult,
  JoinFridgeResult,
  RenameFridgeResult,
  RotateInviteCodeResult,
} from '../models/fridge.model.js';
import { AppError } from '../utils/appError.js';

export const FRIDGE_NAME_MIN_LENGTH = 1;
export const FRIDGE_NAME_MAX_LENGTH = 100;
export const INVITE_CODE_MIN_LENGTH = 6;
export const INVITE_CODE_MAX_LENGTH = 16;
export const INVITE_CODE_TTL_MIN_DAYS = 1;
export const INVITE_CODE_TTL_MAX_DAYS = 30;
export const INVITE_CODE_TTL_DEFAULT_DAYS = 7;

export function normalizeFridgeName(rawName: string): string {
  return rawName.trim().replace(/\s+/g, ' ');
}

export function normalizeInviteCode(rawCode: string): string {
  return rawCode.trim().replace(/\s+/g, '').toUpperCase();
}

function normalizeNameForComparison(name: string): string {
  return normalizeFridgeName(name).toLocaleLowerCase('vi-VN');
}

export class FridgeService {
  constructor(private readonly fridgeRepository: FridgeRepository) {}

  async listMyFridges(accessToken: string, userId: string): Promise<FridgeSummary[]> {
    return this.fridgeRepository.listMyFridges(accessToken, userId);
  }

  async createFridge(
    accessToken: string,
    userId: string,
    rawName: string,
    idempotencyKey: string,
  ): Promise<CreateFridgeResult> {
    const cleanName = this.validateName(rawName);
    const cleanKey = idempotencyKey.trim();
    if (cleanKey.length === 0 || cleanKey.length > 128) {
      throw AppError.badRequest('Idempotency-Key header must be between 1 and 128 characters', {
        field: 'Idempotency-Key',
      });
    }

    const existingFridges = await this.fridgeRepository.listMyFridges(accessToken, userId);
    const targetKey = normalizeNameForComparison(cleanName);
    const hasDuplicate = existingFridges.some(
      (fridge) => normalizeNameForComparison(fridge.name) === targetKey,
    );

    if (hasDuplicate) {
      throw AppError.conflict('Tên tủ lạnh đã tồn tại. Vui lòng chọn tên khác.', {
        field: 'name',
        reason: 'FRIDGE_NAME_DUPLICATE',
      });
    }

    return this.fridgeRepository.createFridge(accessToken, cleanName, cleanKey);
  }

  async ensureDefaultFridge(accessToken: string): Promise<EnsureDefaultFridgeResult> {
    return this.fridgeRepository.ensureDefaultFridge(accessToken);
  }

  async renameFridge(
    accessToken: string,
    userId: string,
    fridgeId: string,
    rawName: string,
  ): Promise<RenameFridgeResult> {
    const cleanName = this.validateName(rawName);
    const existingFridges = await this.fridgeRepository.listMyFridges(accessToken, userId);
    const target = existingFridges.find((fridge) => fridge.id === fridgeId);

    if (!target) {
      throw AppError.notFound('Không tìm thấy tủ lạnh');
    }

    if (target.role !== 'OWNER') {
      throw AppError.forbidden('Chỉ chủ tủ (OWNER) mới có quyền đổi tên tủ lạnh');
    }

    const targetKey = normalizeNameForComparison(cleanName);
    const hasDuplicate = existingFridges.some(
      (fridge) => fridge.id !== fridgeId && normalizeNameForComparison(fridge.name) === targetKey,
    );

    if (hasDuplicate) {
      throw AppError.conflict('Tên tủ lạnh đã tồn tại. Vui lòng chọn tên khác.', {
        field: 'name',
        reason: 'FRIDGE_NAME_DUPLICATE',
      });
    }

    return this.fridgeRepository.renameFridge(accessToken, fridgeId, cleanName);
  }

  async joinFridge(accessToken: string, rawInviteCode: string): Promise<JoinFridgeResult> {
    const cleanCode = normalizeInviteCode(rawInviteCode);
    if (cleanCode.length < INVITE_CODE_MIN_LENGTH || cleanCode.length > INVITE_CODE_MAX_LENGTH) {
      throw AppError.badRequest(
        `Mã mời phải từ ${INVITE_CODE_MIN_LENGTH} đến ${INVITE_CODE_MAX_LENGTH} ký tự`,
        { field: 'invite_code' },
      );
    }

    const result = await this.fridgeRepository.joinFridgeByInviteCode(accessToken, cleanCode);

    if (result.status === 'RATE_LIMITED') {
      const rawMinutes = result.retry_after_minutes ?? 15;
      const retryMinutes =
        Number.isFinite(rawMinutes) && rawMinutes > 0 ? Math.max(1, Math.ceil(rawMinutes)) : 15;
      throw AppError.rateLimited(
        `Bạn đã thử mã mời sai quá nhiều lần. Vui lòng thử lại sau ${retryMinutes} phút.`,
        {
          reason: 'RATE_LIMITED',
          retry_after_minutes: retryMinutes,
          retry_after_seconds: retryMinutes * 60,
        },
      );
    }

    if (result.status === 'INVALID_OR_EXPIRED') {
      throw AppError.badRequest('Mã mời không hợp lệ hoặc đã hết hạn.', {
        field: 'invite_code',
        reason: 'INVALID_OR_EXPIRED',
      });
    }

    if (result.status !== 'JOINED' && result.status !== 'ALREADY_MEMBER') {
      throw AppError.internal('Phản hồi không hợp lệ khi tham gia tủ lạnh');
    }

    return result;
  }

  async getInviteCode(
    accessToken: string,
    userId: string,
    fridgeId: string,
  ): Promise<GetInviteCodeResult> {
    await this.requireOwnedFridge(accessToken, userId, fridgeId);
    return this.fridgeRepository.getInviteCode(accessToken, fridgeId);
  }

  async rotateInviteCode(
    accessToken: string,
    userId: string,
    fridgeId: string,
    ttlDays: number,
  ): Promise<RotateInviteCodeResult> {
    if (
      !Number.isInteger(ttlDays) ||
      ttlDays < INVITE_CODE_TTL_MIN_DAYS ||
      ttlDays > INVITE_CODE_TTL_MAX_DAYS
    ) {
      throw AppError.badRequest(
        `ttl_days phải là số nguyên từ ${INVITE_CODE_TTL_MIN_DAYS} đến ${INVITE_CODE_TTL_MAX_DAYS}`,
        { field: 'ttl_days' },
      );
    }

    await this.requireOwnedFridge(accessToken, userId, fridgeId);
    return this.fridgeRepository.rotateInviteCode(accessToken, fridgeId, ttlDays);
  }

  private async requireOwnedFridge(
    accessToken: string,
    userId: string,
    fridgeId: string,
  ): Promise<FridgeSummary> {
    const existingFridges = await this.fridgeRepository.listMyFridges(accessToken, userId);
    const target = existingFridges.find((fridge) => fridge.id === fridgeId);

    if (!target) {
      throw AppError.notFound('Không tìm thấy tủ lạnh');
    }

    if (target.role !== 'OWNER') {
      throw AppError.forbidden('Chỉ chủ tủ mới xem/tạo được mã mời');
    }

    return target;
  }

  private validateName(rawName: string): string {
    const cleanName = normalizeFridgeName(rawName);
    if (cleanName.length < FRIDGE_NAME_MIN_LENGTH || cleanName.length > FRIDGE_NAME_MAX_LENGTH) {
      throw AppError.badRequest(
        `Tên tủ lạnh phải từ ${FRIDGE_NAME_MIN_LENGTH} đến ${FRIDGE_NAME_MAX_LENGTH} ký tự`,
        { field: 'name' },
      );
    }
    return cleanName;
  }
}
