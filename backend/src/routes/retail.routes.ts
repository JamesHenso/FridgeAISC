import { Router } from "express";
import { createRetailController } from "../controllers/retail.controller.js";
import { requireAuth } from "../middlewares/auth.js";
import { createRetailApplication, type RetailApplicationService } from "../retail/application.js";
import { requireRetailManager } from "../retail/authorization.js";

export function createRetailRoutes(application: RetailApplicationService = createRetailApplication()) {
  const routes = Router();
  const controller = createRetailController(application);
  routes.use(requireAuth, requireRetailManager);
  routes.post("/reset", controller.reset);
  routes.post("/risks/run", controller.runRiskDetection);
  routes.get("/risks", controller.listRiskCases);
  routes.post("/risks/:riskCaseId/recommendation", controller.generateRecommendation);
  routes.get("/proposals/:planId/evidence", controller.proposalEvidence);
  routes.post("/proposals/:planId/approve", controller.approve);
  routes.post("/proposals/:planId/reject", controller.reject);
  routes.post("/proposals/:planId/execute", controller.execute);
  routes.post("/proposals/:planId/outcome", controller.recordOutcome);
  routes.get("/proposals/:planId/outcome", controller.outcome);
  return routes;
}

export default createRetailRoutes;

