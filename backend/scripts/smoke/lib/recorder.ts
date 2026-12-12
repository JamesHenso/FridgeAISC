import { mkdirSync, writeFileSync } from 'node:fs';
import path from 'node:path';
import type { ApiResult } from './http.js';
import type { SupaResult } from './supabase.js';

export type StepResult = 'PASS' | 'FAIL';

export interface StepRow {
  id: string;
  feature: string;
  actor: string;
  method: string;
  path: string;
  status: number | string;
  requestId: string;
  result: StepResult;
  note: string;
  ms: number;
}

/** Anything with enough call metadata to fill a table row. */
export interface CallInfo {
  status: number | string;
  requestId?: string;
  method?: string;
  path?: string;
}

export interface StepOutcome {
  call: CallInfo;
  note?: string;
}

export class StepError extends Error {}

function fail(message: string): never {
  throw new StepError(message);
}

export function expect(condition: unknown, message: string): void {
  if (!condition) fail(`expect failed: ${message}`);
}

export function expectStatus(call: { status: number }, expected: number | number[]): void {
  const allowed = Array.isArray(expected) ? expected : [expected];
  if (!allowed.includes(call.status)) {
    fail(`expected status ${allowed.join('|')}, got ${call.status}`);
  }
}

interface EnvelopeJson {
  success?: boolean;
  data?: unknown;
  error?: { code?: string; message?: string; requestId?: string };
}

export function expectSuccess<T>(call: { status: number; json: unknown }): T {
  const json = call.json as EnvelopeJson | null;
  if (json?.success !== true) {
    fail(`expected success envelope, got ${JSON.stringify(call.json)?.slice(0, 200)}`);
  }
  return json.data as T;
}

export function expectError(call: { status: number; json: unknown }, code: string): void {
  const json = call.json as EnvelopeJson | null;
  const actual = json?.error?.code;
  if (json?.success !== false || actual !== code) {
    fail(`expected error ${code}, got ${JSON.stringify(call.json)?.slice(0, 200)}`);
  }
}

/** Wraps a direct PostgREST/RPC result into a table-row call descriptor. */
export function pgCall(method: string, apiPath: string, res: SupaResult<unknown>): StepOutcome {
  return { call: { status: res.status, requestId: '-', method, path: `PostgREST ${apiPath}` } };
}

/** Wraps an Express API result into a table-row call descriptor. */
export function apiCall(res: ApiResult<unknown>, note?: string): StepOutcome {
  return { call: res, note };
}

export class Recorder {
  private readonly rows: StepRow[] = [];

  async step(
    id: string,
    feature: string,
    actor: string,
    description: string,
    fn: () => Promise<StepOutcome>,
  ): Promise<boolean> {
    const start = Date.now();
    try {
      const outcome = await fn();
      this.push(id, feature, actor, outcome, 'PASS', Date.now() - start);
      return true;
    } catch (error) {
      const message = error instanceof Error ? error.message : String(error);
      this.push(
        id,
        feature,
        actor,
        undefined,
        'FAIL',
        Date.now() - start,
        `${description} :: ${message}`,
      );
      return false;
    }
  }

  private push(
    id: string,
    feature: string,
    actor: string,
    outcome: StepOutcome | undefined,
    result: StepResult,
    ms: number,
    failNote?: string,
  ): void {
    this.rows.push({
      id,
      feature,
      actor,
      method: outcome?.call.method ?? '-',
      path: outcome?.call.path ?? '-',
      status: outcome?.call.status ?? 'ERR',
      requestId: outcome?.call.requestId ?? '-',
      result,
      note: failNote ?? outcome?.note ?? '',
      ms,
    });
  }

  get table(): readonly StepRow[] {
    return this.rows;
  }

  get passCount(): number {
    return this.rows.filter((row) => row.result === 'PASS').length;
  }

  get failCount(): number {
    return this.rows.filter((row) => row.result === 'FAIL').length;
  }

  printConsoleTable(): void {
    const header = 'id | feature | actor | method | path | status | reqId | result | ms | note';
    const divider = '-'.repeat(header.length);
    const out = (line: string): void => {
      process.stdout.write(`${line}\n`);
    };
    out(divider);
    out(header);
    out(divider);
    for (const row of this.rows) {
      out(
        [
          row.id,
          row.feature,
          row.actor,
          row.method,
          row.path,
          String(row.status),
          row.requestId,
          row.result,
          String(row.ms),
          row.note,
        ].join(' | '),
      );
    }
    out(divider);
    out(`${this.passCount} PASS, ${this.failCount} FAIL`);
  }

  writeMarkdownLog(
    logPath: string,
    meta: { runId: string; apiBaseUrl: string; maskedEmail: string },
  ): void {
    const lines = [
      '# FW-Q3-03 API smoke log',
      '',
      `Date: ${new Date().toISOString()}`,
      `Run id: ${meta.runId}`,
      `API base: ${new URL(meta.apiBaseUrl).host}`,
      `Account: ${meta.maskedEmail}`,
      `Result: ${this.passCount} PASS, ${this.failCount} FAIL`,
      '',
      '| Step | Feature | Actor | Method | Path | Status | ReqId | Result | ms | Note |',
      '| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |',
      ...this.rows.map(
        (row) =>
          `| ${row.id} | ${row.feature} | ${row.actor} | ${row.method} | ${row.path} | ${row.status} | ${row.requestId} | ${row.result} | ${row.ms} | ${row.note} |`,
      ),
      '',
    ];
    mkdirSync(path.dirname(logPath), { recursive: true });
    writeFileSync(logPath, lines.join('\n'), 'utf8');
  }
}
