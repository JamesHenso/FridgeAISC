import type {
  DependencyCheckResult,
  HealthCheckProvider,
  HealthStatus,
  LivenessReport,
  SystemHealthReport,
} from '../models/health.model.js';

export interface HealthServiceOptions {
  serviceName: string;
  version: string;
  environment: string;
  providers?: HealthCheckProvider[];
  now?: () => Date;
  getUptimeSeconds?: () => number;
  onProviderError?: (providerName: string, error: unknown) => void;
}

/**
 * Application service responsible for liveness and dependency readiness checks.
 * Depends solely on domain models and provider interfaces.
 */
export class HealthService {
  private readonly serviceName: string;
  private readonly version: string;
  private readonly environment: string;
  private readonly providers: HealthCheckProvider[];
  private readonly now: () => Date;
  private readonly getUptimeSeconds: () => number;
  private readonly onProviderError?: (providerName: string, error: unknown) => void;

  constructor(options: HealthServiceOptions) {
    this.serviceName = options.serviceName;
    this.version = options.version;
    this.environment = options.environment;
    this.providers = options.providers ?? [];
    this.now = options.now ?? (() => new Date());
    this.getUptimeSeconds = options.getUptimeSeconds ?? (() => process.uptime());
    this.onProviderError = options.onProviderError;
  }

  getLiveness(): LivenessReport {
    return {
      status: 'ok',
      service: this.serviceName,
      timestamp: this.now().toISOString(),
    };
  }

  async getReadiness(): Promise<SystemHealthReport> {
    const checks = await Promise.all(
      this.providers.map((provider) => this.runProviderCheck(provider)),
    );

    return {
      status: resolveOverallStatus(checks),
      service: this.serviceName,
      version: this.version,
      environment: this.environment,
      uptimeSeconds: Number(this.getUptimeSeconds().toFixed(2)),
      timestamp: this.now().toISOString(),
      checks,
    };
  }

  private async runProviderCheck(provider: HealthCheckProvider): Promise<DependencyCheckResult> {
    try {
      return await provider.check();
    } catch (error) {
      this.onProviderError?.(provider.name, error);
      return {
        name: provider.name,
        status: 'down',
        message: 'Dependency check failed',
      };
    }
  }
}

function resolveOverallStatus(checks: DependencyCheckResult[]): HealthStatus {
  if (checks.some((check) => check.status === 'down')) {
    return 'down';
  }
  if (checks.some((check) => check.status === 'degraded')) {
    return 'degraded';
  }
  return 'ok';
}
