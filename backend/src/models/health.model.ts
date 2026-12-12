/**
 * Domain health states ordered from healthiest to unavailable.
 */
export type HealthStatus = 'ok' | 'degraded' | 'down';

/**
 * Result of checking an individual infrastructure or runtime dependency.
 */
export interface DependencyCheckResult {
  name: string;
  status: HealthStatus;
  latencyMs?: number;
  message?: string;
}

/**
 * Liveness payload returned to process/container probes.
 */
export interface LivenessReport {
  status: 'ok';
  service: string;
  timestamp: string;
}

/**
 * Aggregated readiness report across registered dependency providers.
 */
export interface SystemHealthReport {
  status: HealthStatus;
  service: string;
  version: string;
  environment: string;
  uptimeSeconds: number;
  timestamp: string;
  checks: DependencyCheckResult[];
}

/**
 * Port interface implemented by infrastructure adapters to report dependency health.
 */
export interface HealthCheckProvider {
  readonly name: string;
  check(): Promise<DependencyCheckResult>;
}
