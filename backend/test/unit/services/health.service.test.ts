import { describe, expect, it, vi } from 'vitest';
import type { HealthCheckProvider } from '../../../src/models/health.model.js';
import { HealthService } from '../../../src/services/health.service.js';

describe('HealthService', () => {
  it('returns ok liveness payload with deterministic timestamp', () => {
    const fixedNow = new Date('2026-11-17T12:00:00.000Z');
    const service = new HealthService({
      serviceName: 'fridgewise-backend',
      version: '0.1.0',
      environment: 'test',
      now: () => fixedNow,
      getUptimeSeconds: () => 42,
    });

    expect(service.getLiveness()).toEqual({
      status: 'ok',
      service: 'fridgewise-backend',
      timestamp: '2026-11-17T12:00:00.000Z',
    });
  });

  it('aggregates provider checks as ok when all checks pass', async () => {
    const okProvider: HealthCheckProvider = {
      name: 'runtime',
      check: async () => ({ name: 'runtime', status: 'ok', latencyMs: 1 }),
    };

    const service = new HealthService({
      serviceName: 'fridgewise-backend',
      version: '0.1.0',
      environment: 'test',
      providers: [okProvider],
      now: () => new Date('2026-11-17T12:00:00.000Z'),
      getUptimeSeconds: () => 12.345,
    });

    const report = await service.getReadiness();

    expect(report).toEqual({
      status: 'ok',
      service: 'fridgewise-backend',
      version: '0.1.0',
      environment: 'test',
      uptimeSeconds: 12.35,
      timestamp: '2026-11-17T12:00:00.000Z',
      checks: [{ name: 'runtime', status: 'ok', latencyMs: 1 }],
    });
  });

  it('reports degraded when a provider returns degraded and no provider is down', async () => {
    const okProvider: HealthCheckProvider = {
      name: 'runtime',
      check: async () => ({ name: 'runtime', status: 'ok' }),
    };
    const degradedProvider: HealthCheckProvider = {
      name: 'ocr-queue',
      check: async () => ({ name: 'ocr-queue', status: 'degraded', message: 'High latency' }),
    };

    const service = new HealthService({
      serviceName: 'fridgewise-backend',
      version: '0.1.0',
      environment: 'test',
      providers: [okProvider, degradedProvider],
    });

    const report = await service.getReadiness();

    expect(report.status).toBe('degraded');
    expect(report.checks).toHaveLength(2);
  });

  it('reports down and sanitizes thrown provider exception messages', async () => {
    const onProviderError = vi.fn();
    const failingProvider: HealthCheckProvider = {
      name: 'database',
      check: async () => {
        throw new Error('postgres://user:secret@10.0.0.5:5432/fridgewise connection refused');
      },
    };

    const service = new HealthService({
      serviceName: 'fridgewise-backend',
      version: '0.1.0',
      environment: 'test',
      providers: [failingProvider],
      onProviderError,
    });

    const report = await service.getReadiness();

    expect(report.status).toBe('down');
    expect(report.checks).toEqual([
      {
        name: 'database',
        status: 'down',
        message: 'Dependency check failed',
      },
    ]);
    expect(JSON.stringify(report)).not.toContain('postgres://');
    expect(onProviderError).toHaveBeenCalledWith('database', expect.any(Error));
  });
});
