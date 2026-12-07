import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import { getStatus, putChaos, startLoad, stopLoad, type ControlStatus, type ServiceChaosStatus } from "./api";
import {
  SERVICES,
  SERVICE_COPY,
  activePreset,
  cleared,
  draftWithErrorRate,
  draftWithLatency,
  percentLabel,
  presets,
  sameChaos,
  type ChaosSettings,
  type ServiceName,
} from "./model";

const grafanaUrl = import.meta.env.VITE_GRAFANA_URL ?? "http://localhost:3000/d/pulseops-red";

const emptyDrafts = (): Record<ServiceName, ChaosSettings> => ({
  "payment-api": cleared(),
  "fraud-check": cleared(),
  ledger: cleared(),
});

export default function App() {
  const [status, setStatus] = useState<ControlStatus | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [drafts, setDrafts] = useState(emptyDrafts);
  const seeded = useRef(false);
  const [busy, setBusy] = useState(false);
  const [rps, setRps] = useState(8);
  const [duration, setDuration] = useState(180);

  const refresh = useCallback(async () => {
    try {
      const next = await getStatus();
      setStatus(next);
      setError(null);
      if (!seeded.current) {
        const initial = emptyDrafts();
        for (const service of next.services) {
          if (SERVICES.includes(service.service)) {
            initial[service.service] = service.chaos;
          }
        }
        setDrafts(initial);
        seeded.current = true;
      }
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "payment-api is unreachable");
    }
  }, []);

  useEffect(() => {
    void refresh();
    const timer = window.setInterval(() => void refresh(), 2000);
    return () => window.clearInterval(timer);
  }, [refresh]);

  const applied = useMemo(() => {
    const map = new Map<ServiceName, ServiceChaosStatus>();
    for (const service of status?.services ?? []) {
      map.set(service.service, service);
    }
    return map;
  }, [status]);

  const selectedPreset = activePreset(drafts);

  async function run(action: () => Promise<unknown>) {
    setBusy(true);
    setError(null);
    try {
      await action();
      await refresh();
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Request failed");
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="lattice min-h-screen">
      <header className="border-b border-line/80">
        <div className="mx-auto flex max-w-6xl flex-wrap items-end justify-between gap-4 px-5 py-5">
          <div>
            <p className="font-mono text-[11px] uppercase tracking-[0.22em] text-saffron">Chaos control</p>
            <h1 className="mt-1 text-4xl text-cream">
              <span className="font-display italic">Pulse</span>
              <span className="font-sans font-medium">Ops</span>
            </h1>
            <p className="mt-1 max-w-xl text-sm text-mist">
              Drive the payments path, then inject latency or errors and watch the RED board, the error budget, and the trace.
            </p>
          </div>
          <div className="text-right font-mono text-[11px] uppercase tracking-[0.16em] text-mist">
            <div>demo · casablanca</div>
            <div className="mt-1 text-cream">project 3 / 6</div>
          </div>
        </div>
        <svg viewBox="0 0 1200 36" className="h-9 w-full" aria-hidden="true">
          <path
            className="pulse-line"
            d="M0 20 H180 l20 -12 18 22 16 -10 H460 l24 -14 20 24 14 -10 H1200"
            fill="none"
            stroke="#e8a317"
            strokeWidth="1.4"
          />
        </svg>
      </header>

      <main className="mx-auto grid max-w-6xl gap-5 px-5 py-6 lg:grid-cols-12">
        {error && (
          <p role="alert" className="lg:col-span-12 rounded-md border border-clay/50 bg-clay/10 px-4 py-3 text-sm text-cream">
            {error}
          </p>
        )}

        <section className="space-y-5 lg:col-span-5">
          <article className="rounded-xl border border-line bg-panel p-5">
            <div className="flex items-center justify-between">
              <h2 className="text-lg font-medium">Load</h2>
              <span
                className={`font-mono text-[11px] uppercase tracking-widest ${status?.load.running ? "text-mint" : "text-mist"}`}
                data-testid="load-state"
              >
                {status?.load.running ? "running" : "idle"}
              </span>
            </div>
            <label className="mt-4 block text-sm text-mist">
              Requests / second
              <span className="float-right font-mono text-cream">{rps}</span>
              <input
                className="mt-2"
                type="range"
                min={1}
                max={30}
                value={rps}
                onChange={(event) => setRps(Number(event.target.value))}
              />
            </label>
            <label className="mt-3 block text-sm text-mist">
              Duration
              <span className="float-right font-mono text-cream">{duration}s</span>
              <input
                className="mt-2"
                type="range"
                min={30}
                max={300}
                step={10}
                value={duration}
                onChange={(event) => setDuration(Number(event.target.value))}
              />
            </label>
            <div className="mt-4 grid grid-cols-3 gap-2 font-mono text-xs">
              <Metric label="sent" value={status?.load.sent ?? 0} testId="load-sent" />
              <Metric label="ok" value={status?.load.succeeded ?? 0} />
              <Metric label="failed" value={status?.load.failed ?? 0} />
            </div>
            <div className="mt-4 flex gap-2">
              <button
                type="button"
                data-testid="start-load"
                disabled={busy}
                onClick={() => void run(() => startLoad(rps, duration))}
                className="rounded-md bg-saffron px-4 py-2 text-sm font-medium text-ink disabled:opacity-50"
              >
                Start load
              </button>
              <button
                type="button"
                data-testid="stop-load"
                disabled={busy}
                onClick={() => void run(() => stopLoad())}
                className="rounded-md border border-line px-4 py-2 text-sm text-cream disabled:opacity-50"
              >
                Stop
              </button>
            </div>
          </article>

          <article className="rounded-xl border border-line bg-panel p-5">
            <h2 className="text-lg font-medium">Presets</h2>
            <p className="mt-1 text-sm text-mist">Each preset writes all three services, so a previous fault does not linger.</p>
            <div className="mt-4 grid gap-2">
              {presets.map((preset) => {
                const active = selectedPreset === preset.id;
                return (
                  <button
                    key={preset.id}
                    type="button"
                    data-testid={`preset-${preset.id}`}
                    disabled={busy}
                    onClick={() =>
                      void run(async () => {
                        for (const name of SERVICES) {
                          await putChaos(name, preset.faults[name]);
                        }
                        setDrafts(preset.faults);
                      })
                    }
                    className={`rounded-lg border px-3 py-2 text-left disabled:opacity-50 ${
                      active ? "border-saffron bg-saffron/10" : "border-line bg-panel-2"
                    }`}
                  >
                    <span className="block text-sm font-medium">{preset.label}</span>
                    <span className="block text-xs text-mist">{preset.detail}</span>
                  </button>
                );
              })}
            </div>
          </article>

          <article className="rounded-xl border border-line bg-panel p-5 text-sm">
            <h2 className="text-lg font-medium">Watch</h2>
            <ul className="mt-3 space-y-2 text-mist">
              <li>
                <a className="text-mint underline decoration-mint/40 underline-offset-4" href={grafanaUrl}>
                  Grafana RED dashboard
                </a>
              </li>
              <li>
                <a className="text-mint underline decoration-mint/40 underline-offset-4" href="http://localhost:9090/alerts">
                  Prometheus alerts
                </a>
              </li>
              <li>
                <a className="text-mint underline decoration-mint/40 underline-offset-4" href="http://localhost:9093">
                  Alertmanager
                </a>
              </li>
            </ul>
          </article>
        </section>

        <section className="space-y-4 lg:col-span-7">
          {SERVICES.map((name) => {
            const live = applied.get(name);
            const draft = drafts[name];
            const dirty = live ? !sameChaos(draft, live.chaos) : true;
            return (
              <article key={name} data-testid={`service-${name}`} className="rounded-xl border border-line bg-panel p-5">
                <div className="flex items-start justify-between gap-3">
                  <div>
                    <p className="font-mono text-[11px] uppercase tracking-[0.18em] text-saffron">{SERVICE_COPY[name].role}</p>
                    <h2 className="text-xl font-medium">{name}</h2>
                    <p className="mt-1 text-sm text-mist">{SERVICE_COPY[name].hint}</p>
                  </div>
                  <button
                    type="button"
                    aria-pressed={draft.enabled}
                    onClick={() =>
                      setDrafts((current) => ({
                        ...current,
                        [name]: { ...current[name], enabled: !current[name].enabled },
                      }))
                    }
                    className={`rounded-full px-3 py-1 font-mono text-[11px] uppercase tracking-widest ${
                      draft.enabled ? "bg-mint text-ink" : "border border-line text-mist"
                    }`}
                  >
                    {draft.enabled ? "armed" : "idle"}
                  </button>
                </div>

                <label className="mt-4 block text-sm text-mist">
                  Latency
                  <span className="float-right font-mono text-cream">{draft.latencyMs} ms</span>
                  <input
                    className="mt-2"
                    type="range"
                    min={0}
                    max={2000}
                    step={50}
                    value={draft.latencyMs}
                    aria-label={`${name} latency`}
                    onChange={(event) =>
                      setDrafts((current) => ({
                        ...current,
                        [name]: draftWithLatency(current[name], Number(event.target.value)),
                      }))
                    }
                  />
                </label>
                <label className="mt-3 block text-sm text-mist">
                  Error rate
                  <span className="float-right font-mono text-cream">{percentLabel(draft.errorRate)}</span>
                  <input
                    className="mt-2"
                    type="range"
                    min={0}
                    max={100}
                    step={5}
                    value={Math.round(draft.errorRate * 100)}
                    aria-label={`${name} error rate`}
                    onChange={(event) =>
                      setDrafts((current) => ({
                        ...current,
                        [name]: draftWithErrorRate(current[name], Number(event.target.value) / 100),
                      }))
                    }
                  />
                </label>

                <div className="mt-4 flex items-center justify-between gap-3">
                  <p className="font-mono text-[11px] text-mist" data-testid={`applied-${name}`}>
                    {live?.reachable === false
                      ? "unreachable"
                      : `applied ${live?.chaos.enabled ? "on" : "off"} · ${live?.chaos.latencyMs ?? 0} ms · ${percentLabel(live?.chaos.errorRate ?? 0)}`}
                    {dirty ? " · unsaved" : ""}
                  </p>
                  <button
                    type="button"
                    data-testid={`apply-${name}`}
                    disabled={busy || live?.reachable === false}
                    onClick={() => void run(() => putChaos(name, draft))}
                    className="rounded-md border border-saffron/70 px-3 py-1.5 text-sm text-saffron disabled:opacity-40"
                  >
                    Apply
                  </button>
                </div>
              </article>
            );
          })}
        </section>
      </main>
      <footer className="mx-auto max-w-6xl px-5 pb-8 font-mono text-[11px] uppercase tracking-[0.16em] text-mist">
        Sanaa Ouachhal · Casablanca
      </footer>
    </div>
  );
}

function Metric({ label, value, testId }: { label: string; value: number; testId?: string }) {
  return (
    <div className="rounded-md bg-panel-2 px-3 py-2" data-testid={testId}>
      <div className="text-mist">{label}</div>
      <div className="mt-1 text-base text-cream">{value}</div>
    </div>
  );
}
