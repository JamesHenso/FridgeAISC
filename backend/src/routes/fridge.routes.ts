import { type RequestHandler, Router } from 'express';
import { z } from 'zod';
import type { FridgeController } from '../controllers/fridge.controller.js';
import { validateRequest } from '../middlewares/validate.middleware.js';
import {
  FRIDGE_NAME_MAX_LENGTH,
  FRIDGE_NAME_MIN_LENGTH,
  INVITE_CODE_MAX_LENGTH,
  INVITE_CODE_MIN_LENGTH,
  INVITE_CODE_TTL_MAX_DAYS,
  INVITE_CODE_TTL_MIN_DAYS,
} from '../services/fridge.service.js';
import { asyncHandler } from '../utils/asyncHandler.js';

const fridgeNameBodySchema = z.object({
  name: z
    .string({ required_error: 'Tên tủ lạnh là bắt buộc' })
    .transform((value) => value.trim().replace(/\s+/g, ' '))
    .pipe(
      z
        .string()
        .min(FRIDGE_NAME_MIN_LENGTH, 'Tên tủ lạnh không được để trống')
        .max(FRIDGE_NAME_MAX_LENGTH, `Tên tủ lạnh tối đa ${FRIDGE_NAME_MAX_LENGTH} ký tự`),
    ),
});

const joinFridgeBodySchema = z.object({
  invite_code: z
    .string({ required_error: 'Mã mời là bắt buộc' })
    .transform((value) => value.trim().replace(/\s+/g, '').toUpperCase())
    .pipe(
      z
        .string()
        .min(
          INVITE_CODE_MIN_LENGTH,
          `Mã mời phải từ ${INVITE_CODE_MIN_LENGTH} đến ${INVITE_CODE_MAX_LENGTH} ký tự`,
        )
        .max(
          INVITE_CODE_MAX_LENGTH,
          `Mã mời phải từ ${INVITE_CODE_MIN_LENGTH} đến ${INVITE_CODE_MAX_LENGTH} ký tự`,
        ),
    ),
});

const fridgeIdParamsSchema = z.object({
  fridge_id: z.string().uuid('fridge_id phải là UUID hợp lệ'),
});

const rotateInviteCodeBodySchema = z
  .object({
    ttl_days: z
      .number({ invalid_type_error: 'ttl_days phải là số nguyên' })
      .int('ttl_days phải là số nguyên')
      .min(
        INVITE_CODE_TTL_MIN_DAYS,
        `ttl_days phải từ ${INVITE_CODE_TTL_MIN_DAYS} đến ${INVITE_CODE_TTL_MAX_DAYS}`,
      )
      .max(
        INVITE_CODE_TTL_MAX_DAYS,
        `ttl_days phải từ ${INVITE_CODE_TTL_MIN_DAYS} đến ${INVITE_CODE_TTL_MAX_DAYS}`,
      )
      .optional(),
  })
  .optional()
  .default({});

export function createFridgeRouter(
  fridgeController: FridgeController,
  requireAuth: RequestHandler,
): Router {
  const router = Router();

  router.use(requireAuth);

  router.get('/', asyncHandler(fridgeController.listMyFridges));
  router.post(
    '/',
    validateRequest({ body: fridgeNameBodySchema }),
    asyncHandler(fridgeController.createFridge),
  );
  router.post('/default', asyncHandler(fridgeController.ensureDefaultFridge));
  router.post(
    '/join',
    validateRequest({ body: joinFridgeBodySchema }),
    asyncHandler(fridgeController.joinFridge),
  );
  router.get(
    '/:fridge_id/invite-code',
    validateRequest({ params: fridgeIdParamsSchema }),
    asyncHandler(fridgeController.getInviteCode),
  );
  router.post(
    '/:fridge_id/invite-code',
    validateRequest({
      params: fridgeIdParamsSchema,
      body: rotateInviteCodeBodySchema,
    }),
    asyncHandler(fridgeController.rotateInviteCode),
  );
  router.patch(
    '/:fridge_id',
    validateRequest({
      params: fridgeIdParamsSchema,
      body: fridgeNameBodySchema,
    }),
    asyncHandler(fridgeController.renameFridge),
  );

  return router;
}
