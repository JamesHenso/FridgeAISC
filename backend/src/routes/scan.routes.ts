import { type RequestHandler, Router } from 'express';
import { z } from 'zod';
import type { ScanController } from '../controllers/scan.controller.js';
import { validateRequest } from '../middlewares/validate.middleware.js';
import { asyncHandler } from '../utils/asyncHandler.js';

const fridgeIdParamsSchema = z.object({
  fridge_id: z.string().uuid('fridge_id phải là UUID hợp lệ'),
});

const scanIdParamsSchema = z.object({
  scan_id: z.string().uuid('scan_id phải là UUID hợp lệ'),
});

const scanItemParamsSchema = z.object({
  scan_id: z.string().uuid('scan_id phải là UUID hợp lệ'),
  item_id: z.string().uuid('item_id phải là UUID hợp lệ'),
});

const createScanBodySchema = z.object({
  id: z.string().uuid('id phải là UUID hợp lệ'),
  source_type: z.enum(['RECEIPT', 'EXPIRY_LABEL', 'PRODUCT_LABEL']),
  bill_storage_paths: z
    .array(z.string().trim().min(1, 'Đường dẫn ảnh không được để trống'))
    .min(1, 'Cần ít nhất 1 đường dẫn ảnh')
    .max(4, 'Tối đa 4 ảnh cho mỗi lần quét'),
  bill_storage_path: z.string().trim().nullable().optional(),
});

const listScanHistoryQuerySchema = z.object({
  status: z
    .enum(['UPLOADED', 'PROCESSING', 'NEEDS_REVIEW', 'CONFIRMED', 'FAILED', 'CANCELLED'])
    .optional(),
  cursor: z.string().trim().min(1, 'cursor không hợp lệ').optional(),
  limit: z.coerce
    .number()
    .int('limit phải là số nguyên')
    .min(1, 'limit tối thiểu là 1')
    .max(100, 'limit tối đa là 100')
    .optional()
    .default(20),
});

const ISO_DATE_PATTERN = /^\d{4}-\d{2}-\d{2}$/;

const updateScanItemBodySchema = z
  .object({
    ingredient_id: z.string().uuid('ingredient_id phải là UUID hợp lệ').nullable().optional(),
    name: z
      .string()
      .trim()
      .min(1, 'Tên món không được để trống')
      .max(120, 'Tên món tối đa 120 ký tự')
      .optional(),
    qty_display: z
      .number()
      .finite('Số lượng không hợp lệ')
      .positive('Số lượng phải lớn hơn 0')
      .nullable()
      .optional(),
    unit_display: z.string().trim().max(40, 'Đơn vị tối đa 40 ký tự').nullable().optional(),
    expiry_date: z
      .string()
      .trim()
      .regex(ISO_DATE_PATTERN, 'Ngày hết hạn phải có định dạng YYYY-MM-DD')
      .nullable()
      .optional(),
    expiry_source: z.enum(['LABEL', 'USER_INPUT', 'ESTIMATED', 'NONE']).optional(),
    purchased_at: z
      .string()
      .trim()
      .datetime({ offset: true, message: 'Ngày mua phải là ISO datetime hợp lệ' })
      .nullable()
      .optional(),
    unit_price_vnd: z
      .number()
      .int('Đơn giá phải là số nguyên')
      .min(0, 'Đơn giá không được âm')
      .nullable()
      .optional(),
    price_vnd: z
      .number()
      .int('Thành tiền phải là số nguyên')
      .min(0, 'Thành tiền không được âm')
      .nullable()
      .optional(),
    review_status: z.enum(['PENDING', 'APPROVED', 'SKIPPED']).optional(),
    skip_reason: z
      .enum(['NON_FOOD', 'BAG_OR_FEE', 'DISCOUNT_LINE', 'USER_SKIPPED'])
      .nullable()
      .optional(),
  })
  .refine((obj) => Object.keys(obj).length > 0, {
    message: 'Cần ít nhất một trường để cập nhật',
  });

export function createFridgeScanRouter(
  scanController: ScanController,
  requireAuth: RequestHandler,
): Router {
  const router = Router();

  router.use(requireAuth);

  router.post(
    '/:fridge_id/scans',
    validateRequest({
      params: fridgeIdParamsSchema,
      body: createScanBodySchema,
    }),
    asyncHandler(scanController.createScan),
  );

  router.get(
    '/:fridge_id/scans',
    validateRequest({
      params: fridgeIdParamsSchema,
      query: listScanHistoryQuerySchema,
    }),
    asyncHandler(scanController.listScanHistory),
  );

  return router;
}

export function createScanRouter(
  scanController: ScanController,
  requireAuth: RequestHandler,
): Router {
  const router = Router();

  router.use(requireAuth);

  router.post(
    '/:scan_id/process',
    validateRequest({ params: scanIdParamsSchema }),
    asyncHandler(scanController.processScan),
  );

  router.get(
    '/:scan_id',
    validateRequest({ params: scanIdParamsSchema }),
    asyncHandler(scanController.getScan),
  );

  router.patch(
    '/:scan_id/items/:item_id',
    validateRequest({
      params: scanItemParamsSchema,
      body: updateScanItemBodySchema,
    }),
    asyncHandler(scanController.updateScanItem),
  );

  router.post(
    '/:scan_id/confirm',
    validateRequest({ params: scanIdParamsSchema }),
    asyncHandler(scanController.confirmScan),
  );

  router.post(
    '/:scan_id/cancel',
    validateRequest({ params: scanIdParamsSchema }),
    asyncHandler(scanController.cancelScan),
  );

  return router;
}
