import type { NextFunction, Request, Response } from "express";

export function requireRetailManager(req: Request, res: Response, next: NextFunction) {
  if (req.user?.role !== "retail_manager") {
    return res.status(403).json({ error: "retail_manager role required" });
  }
  next();
}

