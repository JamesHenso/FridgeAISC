import { describe, it } from "node:test";
import assert from "node:assert/strict";
import type { NextFunction, Request, Response } from "express";
import { requireRetailManager } from "../src/retail/authorization.js";

function invoke(user: unknown, body: unknown = {}, headers: Record<string, string> = {}) {
  let statusCode = 200;
  let payload: unknown;
  let nextCalls = 0;
  const req = { user, body, headers } as unknown as Request;
  const res = {
    status(code: number) { statusCode = code; return this; },
    json(value: unknown) { payload = value; return this; },
  } as unknown as Response;
  const next = (() => { nextCalls += 1; }) as NextFunction;

  requireRetailManager(req, res, next);
  return { statusCode, payload, nextCalls };
}

describe("retail manager authorization", () => {
  it("allows an authenticated retail_manager", () => {
    const result = invoke({ id: "manager-1", role: "retail_manager" });

    assert.equal(result.nextCalls, 1);
    assert.equal(result.payload, undefined);
  });

  it("forbids missing and non-manager authenticated roles", () => {
    const missing = invoke(undefined);
    const member = invoke({ id: "member-1", role: "member" });

    assert.equal(missing.statusCode, 403);
    assert.deepEqual(missing.payload, { error: "retail_manager role required" });
    assert.equal(missing.nextCalls, 0);
    assert.equal(member.statusCode, 403);
    assert.equal(member.nextCalls, 0);
  });

  it("does not trust role values supplied by request body or headers", () => {
    const bodyAttempt = invoke({ id: "member-1", role: "member" }, { role: "retail_manager" });
    const headerAttempt = invoke({ id: "member-1" }, {}, { "x-role": "retail_manager" });

    assert.equal(bodyAttempt.statusCode, 403);
    assert.equal(bodyAttempt.nextCalls, 0);
    assert.equal(headerAttempt.statusCode, 403);
    assert.equal(headerAttempt.nextCalls, 0);
  });
});
