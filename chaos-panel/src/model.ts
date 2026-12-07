export type ServiceName = "payment-api" | "fraud-check" | "ledger";

export type ChaosSettings = {
  enabled: boolean;
  latencyMs: number;
  errorRate: number;
};

export const SERVICES: ServiceName[] = ["payment-api", "fraud-check", "ledger"];

export const SERVICE_COPY: Record<ServiceName, { role: string; hint: string }> = {
  "payment-api": {
    role: "Entrypoint",
    hint: "Delay or fail the charge before fraud and the ledger run.",
  },
  "fraud-check": {
    role: "Decision",
    hint: "A 503 here comes back to payment-api as a 502. Latency shows up as a slow child span.",
  },
  ledger: {
    role: "Journal",
    hint: "Faults land after the fraud decision, on the capture or the hold.",
  },
};

export function cleared(): ChaosSettings {
  return { enabled: false, latencyMs: 0, errorRate: 0 };
}

export type Preset = {
  id: string;
  label: string;
  detail: string;
  faults: Record<ServiceName, ChaosSettings>;
};

export const presets: Preset[] = [
  {
    id: "clean",
    label: "Clean",
    detail: "No injected faults",
    faults: {
      "payment-api": cleared(),
      "fraud-check": cleared(),
      ledger: cleared(),
    },
  },
  {
    id: "slow-fraud",
    label: "Slow fraud",
    detail: "800 ms on fraud-check",
    faults: {
      "payment-api": cleared(),
      "fraud-check": { enabled: true, latencyMs: 800, errorRate: 0 },
      ledger: cleared(),
    },
  },
  {
    id: "incident",
    label: "Incident",
    detail: "35% errors and 700 ms on fraud-check",
    faults: {
      "payment-api": cleared(),
      "fraud-check": { enabled: true, latencyMs: 700, errorRate: 0.35 },
      ledger: cleared(),
    },
  },
  {
    id: "ledger-meltdown",
    label: "Ledger meltdown",
    detail: "50% errors and 300 ms on the ledger",
    faults: {
      "payment-api": cleared(),
      "fraud-check": cleared(),
      ledger: { enabled: true, latencyMs: 300, errorRate: 0.5 },
    },
  },
];

export function clamp(value: number, min: number, max: number): number {
  return Math.min(max, Math.max(min, value));
}

export function percentLabel(rate: number): string {
  return `${Math.round(rate * 100)}%`;
}

export function sameChaos(left: ChaosSettings, right: ChaosSettings): boolean {
  return (
    left.enabled === right.enabled &&
    left.latencyMs === right.latencyMs &&
    Math.abs(left.errorRate - right.errorRate) < 0.001
  );
}

export function activePreset(drafts: Record<ServiceName, ChaosSettings>): string | null {
  const match = presets.find((preset) =>
    SERVICES.every((name) => sameChaos(drafts[name], preset.faults[name])),
  );
  return match ? match.id : null;
}

export function draftWithLatency(current: ChaosSettings, latencyMs: number): ChaosSettings {
  const next = clamp(latencyMs, 0, 2000);
  return {
    ...current,
    latencyMs: next,
    enabled: current.enabled || next > 0 || current.errorRate > 0,
  };
}

export function draftWithErrorRate(current: ChaosSettings, errorRate: number): ChaosSettings {
  const next = clamp(errorRate, 0, 1);
  return {
    ...current,
    errorRate: next,
    enabled: current.enabled || next > 0 || current.latencyMs > 0,
  };
}
