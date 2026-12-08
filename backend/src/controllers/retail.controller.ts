import type { Request, Response } from "express";
import type { RetailApplicationService } from "../retail/application.js";

type Handler = (req: Request, res: Response) => void;

function statusFor(error: Error): number {
  if (/Unknown|No outcome/i.test(error.message)) return 404;
  if (/requires|already|Transition/i.test(error.message)) return 409;
  return 400;
}

function safe(handler: Handler): Handler {
  return (req, res) => {
    try {
      handler(req, res);
    } catch (error) {
      const caught = error instanceof Error ? error : new Error("Unknown retail error");
      res.status(statusFor(caught)).json({ error: caught.message });
    }
  };
}

export function createRetailController(application: RetailApplicationService) {
  return {
    reset: safe((req, res) => {
      const seed = req.body?.seed === undefined ? undefined : Number(req.body.seed);
      const asOf = req.body?.as_of === undefined ? undefined : String(req.body.as_of);
      if (seed !== undefined && !Number.isInteger(seed)) throw new Error("seed must be an integer");
      const dataset = application.reset(seed, asOf);
      res.json({
        data_origin: dataset.data_origin,
        seed: dataset.seed,
        as_of: dataset.as_of,
        counts: {
          stores: dataset.stores.length,
          products: dataset.products.length,
          lots: dataset.inventory_lots.length,
          sales: dataset.sales_history.length,
          customers: dataset.customers.length,
        },
      });
    }),
    runRiskDetection: safe((_req, res) => { res.json(application.runRiskDetection()); }),
    listRiskCases: safe((_req, res) => { res.json(application.listRiskCases()); }),
    generateRecommendation: safe((req, res) => {
      res.status(201).json(application.generateRecommendation(req.params.riskCaseId));
    }),
    proposalEvidence: safe((req, res) => { res.json(application.getProposalEvidence(req.params.planId)); }),
    approve: safe((req, res) => {
      res.json(application.approveProposal(
        req.params.planId,
        req.user!.id,
        req.body?.manager_edits === undefined ? undefined : String(req.body.manager_edits),
      ));
    }),
    reject: safe((req, res) => {
      res.json(application.rejectProposal(
        req.params.planId,
        req.user!.id,
        req.body?.note === undefined ? undefined : String(req.body.note),
      ));
    }),
    execute: safe((req, res) => { res.json(application.executeProposal(req.params.planId)); }),
    recordOutcome: safe((req, res) => { res.status(201).json(application.recordOutcome(req.params.planId)); }),
    outcome: safe((req, res) => { res.json(application.getOutcomeReport(req.params.planId)); }),
  };
}

