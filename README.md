# PulseOps

[![Java 17](https://img.shields.io/badge/Java-17-d97706?logo=openjdk&logoColor=white)](https://openjdk.org/)
[![Spring Boot 3.5](https://img.shields.io/badge/Spring%20Boot-3.5-6db33f?logo=springboot&logoColor=white)](https://spring.io/projects/spring-boot)
[![OpenTelemetry](https://img.shields.io/badge/OpenTelemetry-Java%20agent%202.34-f5a800?logo=opentelemetry&logoColor=white)](https://opentelemetry.io/)
[![Prometheus](https://img.shields.io/badge/Prometheus-3.15-e6522c?logo=prometheus&logoColor=white)](https://prometheus.io/)
[![Grafana](https://img.shields.io/badge/Grafana-12.4-f46800?logo=grafana&logoColor=white)](https://grafana.com/)
[![Tempo](https://img.shields.io/badge/Tempo-2.10-f46800)](https://grafana.com/oss/tempo/)
[![Loki](https://img.shields.io/badge/Loki-3.6-f46800)](https://grafana.com/oss/loki/)
[![Docker](https://img.shields.io/badge/Docker-Compose-2496ed?logo=docker&logoColor=white)](https://docs.docker.com/compose/)

PulseOps is a small payments platform you can run on a laptop and break on purpose. Three Spring Boot services take a charge through fraud and a ledger. An OpenTelemetry Java agent ships traces, metrics, and logs to the Grafana LGTM stack. A chaos panel starts the traffic and injects latency or errors, so the RED dashboard, the 99% error budget, and the alerts move while you watch.

This is project 3 of 6 in the portfolio of **Sanaa Ouachhal**, a Casablanca-based software and DevOps engineer. Java 17 OCP certified. Spring Boot, Spring Cloud, and systems integration.

## What the demo shows

- RED for each service: rate, error ratio, p95 and p99.
- JVM heap, thread count, and GC time on the same board.
- A 99% availability objective for `payment-api`, with the error budget that objective implies.
- Prometheus alerts for a high error rate, a high p95, and a burning error budget, routed to Alertmanager and visible from Grafana.
- Exemplars from a latency point into Tempo, and from a trace into the Loki line that carries the same `traceId`.

Business declines stay on HTTP 200 with status `DECLINED`. The error budget measures availability. Injected faults are HTTP 503, and a failed downstream call surfaces on `payment-api` as HTTP 502.

## Architecture

```mermaid
flowchart LR
  subgraph edge [Edge]
    Panel[Chaos panel]
  end
  subgraph apps [Payments path]
    Pay[payment-api]
    Fraud[fraud-check]
    Ledger[ledger]
  end
  subgraph telemetry [OpenTelemetry]
    Agent[Java agent]
    Collector[OTel Collector]
  end
  subgraph lgtm [Grafana LGTM]
    Prom[Prometheus]
    Tempo[Tempo]
    Loki[Loki]
    AM[Alertmanager]
    Graf[Grafana]
  end

  Panel -->|load and faults| Pay
  Pay --> Fraud
  Pay --> Ledger
  Pay --> Agent
  Fraud --> Agent
  Ledger --> Agent
  Agent -->|OTLP| Collector
  Collector -->|metrics and span metrics| Prom
  Collector -->|traces| Tempo
  Collector -->|logs| Loki
  Prom -->|alerts| AM
  Prom --> Graf
  Tempo --> Graf
  Loki --> Graf
  AM --> Graf
```

`payment-api` calls `fraud-check`, then posts a `CAPTURE` or a `HOLD` to `ledger`. The collector keeps exemplars on the histograms and derives RED span metrics alongside the HTTP server metrics the agent already emits. Sampling is `parentbased_always_on` so a walkthrough can open every request.

## Run

Docker Compose is the whole demo. The first build compiles the services and downloads the Java agent, so give it a few minutes and about 4 GB of RAM.

```bash
docker compose up --build
```

| Surface | URL |
| --- | --- |
| Chaos panel | http://localhost:8080 |
| Grafana (home is the RED board) | http://localhost:3000 |
| payment-api | http://localhost:8081 |
| fraud-check | http://localhost:8082 |
| ledger | http://localhost:8083 |
| Prometheus alerts | http://localhost:9090/alerts |
| Alertmanager | http://localhost:9093 |

The dashboard opens without a login. Exemplars and Explore need an editor: sign in as `admin` / `pulseops`. That password is for the demo.

A single charge, in dirhams:

```bash
curl -s localhost:8081/api/payments \
  -H 'content-type: application/json' \
  -d '{"amount":120.00,"currency":"MAD","cardToken":"tok_live_4242","merchantId":"mch_atlas","description":"Cafe Clock"}'
```

`tok_stolen_…` declines before the ledger. An amount above 5000 MAD is held for review. Above 20000 MAD it declines.

## Walkthrough

1. Open the chaos panel and start the load at 8 requests per second. Or run `scripts/demo.sh`.
2. Apply **Slow fraud** (800 ms on `fraud-check`). Within about a minute the p95 chart climbs and `PulseOpsHighP95Latency` fires.
3. On the latency panel, click an exemplar. Tempo shows `payment-api` calling `fraud-check`, with the fraud span taking most of the time. The span attributes include `pulseops.payment_id` and `fraud.decision`.
4. In the trace view, use **Logs for this span**. Loki shows the same id in `traceId=`. From a log line, the derived field opens the trace again.
5. Apply **Incident** (35% errors and 700 ms on `fraud-check`). Error ratio jumps on both `fraud-check` and `payment-api`, because the 503 becomes a 502 upstream. `PulseOpsHighErrorRate` fires, then `PulseOpsErrorBudgetBurn` once the 5 minute availability slips under 99%.
6. Apply **Clean** and let the budget recover. **Ledger meltdown** is the same story one hop later, after the fraud decision.

The chaos and control routes are outside the RED queries, so the panel stays fast while the business path is on fire.

## Signals

| Signal | How it is produced | Where it lands |
| --- | --- | --- |
| Traces | Java agent on Spring MVC and the JDK HTTP client. W3C `traceparent` crosses the three services. | Tempo |
| Metrics | Agent HTTP and JVM metrics, Micrometer counter `pulseops.payments`, collector span metrics with exemplars. | Prometheus, scraped from the collector |
| Logs | Agent log bridge. Each business line includes `traceId=`. | Loki over OTLP |

Resource attributes `service.name`, `service.namespace=pulseops`, and `deployment.environment=demo` become Prometheus labels.

## SLO and alerts

The objective is **99% availability** of business routes (`/api/payments`, `/api/checks`, `/api/entries`) over a 5 minute window. Recording rules in `ops/prometheus/alerts.yml` publish the ratio and the remaining error budget. The windows are short so a walkthrough can see them move. A production burn-rate alert would use a longer pair of windows.

| Alert | Fires when |
| --- | --- |
| `PulseOpsHighErrorRate` | 5xx ratio above 5% for 30s, with traffic |
| `PulseOpsHighP95Latency` | p95 above 400 ms for 30s, with traffic |
| `PulseOpsErrorBudgetBurn` | 5 minute availability under 99%, with traffic |

Alertmanager groups them. The RED board lists whatever is pending or firing.

## Tests and CI

```bash
./mvnw -B verify
cd chaos-panel && npm ci && npm test && npm run build
```

The backend tests cover the fraud rules, the chaos filter (a 100% error rate returns 503 and the control route still answers), the ledger post, and the payment flow against downstream stubs: capture, decline with no ledger write, a 503 turned into a 502, and the control plane forwarding a fault. The panel tests cover the presets and the slider bounds.

GitHub Actions runs both, and checks that `docker compose config` parses.

## Layout

```
payment-api/          charge orchestration, load generator, control API
fraud-check/          deterministic fraud policy
ledger/               in-memory journal
pulseops-platform/    chaos filter shared by the three services
chaos-panel/          React, Vite, TypeScript, Tailwind
ops/                  collector, Prometheus rules, Tempo, Loki, Grafana provisioning
ops/Dockerfile        one multi-stage build for the jars and the panel
```

The services depend on the OpenTelemetry API only. The agent, attached in the image, is what exports. Tests run without it.

## Screenshots

Chaos control, with the incident preset armed:

![Chaos panel](docs/screenshots/chaos-panel.png)

RED dashboard after the fault, with the error budget and firing alerts:

![Grafana RED dashboard](docs/screenshots/grafana-red.png)

A trace opened from an exemplar, with the fraud span on the critical path:

![Trace from an exemplar](docs/screenshots/grafana-trace.png)

## Roadmap

- Kubernetes and a Helm chart that keeps this same topology: three deployments, the collector as a DaemonSet or gateway, and Grafana provisioning as a config map.
- Grafana Pyroscope next to the trace, so a slow fraud span can open a profile.
- Spring Cloud Gateway in front of the three services, still on the same agent.
- Multi-window burn rates (the SRE workbook's 2% / 1 hour and 5% / 6 hours) in place of the demo's short windows.
- Tail sampling in the collector once the traffic is larger than a laptop can usefully keep.
- An Alertmanager receiver that pages, in place of the demo's silent route.

## License

MIT. See [LICENSE](LICENSE).
