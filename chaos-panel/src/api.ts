import type { ChaosSettings, ServiceName } from "./model";

export type LoadStatus = {
  running: boolean;
  targetRps: number;
  durationSeconds: number;
  sent: number;
  succeeded: number;
  failed: number;
  dropped: number;
  startedAt: string | null;
};

export type ServiceChaosStatus = {
  service: ServiceName;
  reachable: boolean;
  chaos: ChaosSettings;
  error?: string | null;
};

export type ControlStatus = {
  load: LoadStatus;
  services: ServiceChaosStatus[];
};

async function request<T>(path: string, init?: RequestInit): Promise<T> {
  const response = await fetch(path, {
    ...init,
    headers: {
      "content-type": "application/json",
      ...(init?.headers ?? {}),
    },
  });
  if (!response.ok) {
    const text = await response.text();
    throw new Error(text || `${response.status} ${response.statusText}`);
  }
  return (await response.json()) as T;
}

export function getStatus(): Promise<ControlStatus> {
  return request<ControlStatus>("/api/control/status");
}

export function putChaos(service: ServiceName, settings: ChaosSettings): Promise<ChaosSettings> {
  return request<ChaosSettings>(`/api/control/chaos/${service}`, {
    method: "PUT",
    body: JSON.stringify(settings),
  });
}

export function startLoad(rps: number, durationSeconds: number): Promise<LoadStatus> {
  return request<LoadStatus>("/api/control/load", {
    method: "POST",
    body: JSON.stringify({ rps, durationSeconds }),
  });
}

export function stopLoad(): Promise<LoadStatus> {
  return request<LoadStatus>("/api/control/load", { method: "DELETE" });
}
