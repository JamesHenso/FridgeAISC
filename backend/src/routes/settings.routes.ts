import { type RequestHandler, Router } from 'express';
import { z } from 'zod';
import type { SettingsController } from '../controllers/settings.controller.js';
import { validateRequest } from '../middlewares/validate.middleware.js';
import { asyncHandler } from '../utils/asyncHandler.js';

const timePattern = /^([01]\d|2[0-3]):[0-5]\d(:[0-5]\d)?$/;

const updateSettingsBodySchema = z
  .object({
    expiry_reminder_enabled: z.boolean().optional(),
    reminder_lead_days: z.union([z.literal(3), z.literal(5), z.literal(7)]).optional(),
    quiet_hours_start: z.string().regex(timePattern, 'Giờ không hợp lệ (HH:mm)').optional(),
    quiet_hours_end: z.string().regex(timePattern, 'Giờ không hợp lệ (HH:mm)').optional(),
    timezone: z.string().trim().min(1).optional(),
    active_fridge_id: z.string().uuid('active_fridge_id phải là UUID hợp lệ').nullable().optional(),
  })
  .refine((data) => Object.keys(data).length > 0, {
    message: 'Cần ít nhất một trường để cập nhật',
  });

export function createSettingsRouter(
  settingsController: SettingsController,
  requireAuth: RequestHandler,
): Router {
  const router = Router();

  router.use(requireAuth);

  router.get('/', asyncHandler(settingsController.getSettings));
  router.patch(
    '/',
    validateRequest({ body: updateSettingsBodySchema }),
    asyncHandler(settingsController.updateSettings),
  );

  return router;
}
