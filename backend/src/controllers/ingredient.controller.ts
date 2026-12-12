import type { Request, Response } from 'express';
import type { IngredientService } from '../services/ingredient.service.js';
import { buildSuccessResponse } from '../utils/apiResponse.js';
import { AppError } from '../utils/appError.js';

export interface IngredientController {
  searchIngredients: (req: Request, res: Response) => Promise<void>;
}

function requireAccessToken(req: Request): string {
  const token = req.auth?.accessToken;
  if (!token) {
    throw AppError.unauthorized('Yêu cầu xác thực');
  }
  return token;
}

/**
 * Creates HTTP controller handlers for catalog ingredient search endpoints.
 */
export function createIngredientController(
  ingredientService: IngredientService,
): IngredientController {
  return {
    async searchIngredients(req, res) {
      const accessToken = requireAccessToken(req);
      const { q = '', limit } = req.query as unknown as {
        q?: string;
        limit?: number;
      };
      const items = await ingredientService.search(accessToken, q, limit);
      res.status(200).json(buildSuccessResponse(items));
    },
  };
}
