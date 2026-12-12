import { type RequestHandler, Router } from 'express';
import { z } from 'zod';
import type { IngredientController } from '../controllers/ingredient.controller.js';
import { validateRequest } from '../middlewares/validate.middleware.js';
import {
  DEFAULT_INGREDIENT_SEARCH_LIMIT,
  MAX_INGREDIENT_SEARCH_LIMIT,
  MIN_INGREDIENT_SEARCH_LIMIT,
} from '../services/ingredient.service.js';
import { asyncHandler } from '../utils/asyncHandler.js';

const searchIngredientsQuerySchema = z.object({
  q: z.string().trim().max(120, 'Từ khóa tìm kiếm tối đa 120 ký tự').optional().default(''),
  limit: z.coerce
    .number()
    .int('limit phải là số nguyên')
    .min(MIN_INGREDIENT_SEARCH_LIMIT, `limit tối thiểu là ${MIN_INGREDIENT_SEARCH_LIMIT}`)
    .max(MAX_INGREDIENT_SEARCH_LIMIT, `limit tối đa là ${MAX_INGREDIENT_SEARCH_LIMIT}`)
    .optional()
    .default(DEFAULT_INGREDIENT_SEARCH_LIMIT),
});

export function createIngredientRouter(
  ingredientController: IngredientController,
  requireAuth: RequestHandler,
): Router {
  const router = Router();

  router.use(requireAuth);

  router.get(
    '/',
    validateRequest({ query: searchIngredientsQuerySchema }),
    asyncHandler(ingredientController.searchIngredients),
  );

  return router;
}
