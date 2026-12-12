import type { Request, Response, NextFunction } from "express";
import { supabaseAnon } from "../config/supabase.js";

declare global {
  // eslint-disable-next-line @typescript-eslint/no-namespace
  namespace Express {
    interface Request {
      user?: { id: string; role?: string };
    }
  }
}

export async function requireAuth(req: Request, res: Response, next: NextFunction) {
  const token = (req.headers.authorization ?? "").replace(/^Bearer\s+/i, "");
  if (!token) return res.status(401).json({ error: "missing token" });
  const { data, error } = await supabaseAnon.auth.getUser(token);
  if (error || !data.user) return res.status(401).json({ error: "invalid token" });
  const metadataRole = data.user.app_metadata?.role;
  req.user = {
    id: data.user.id,
    role: typeof metadataRole === "string" ? metadataRole : undefined,
  };
  next();
}
