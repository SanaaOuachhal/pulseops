import { describe, expect, it } from "vitest";
import {
  activePreset,
  clamp,
  draftWithErrorRate,
  draftWithLatency,
  percentLabel,
  presets,
  type ChaosSettings,
} from "./model";

const clean = presets.find((preset) => preset.id === "clean");
const incident = presets.find((preset) => preset.id === "incident");

describe("chaos presets", () => {
  it("clears every service on the clean preset", () => {
    expect(clean).toBeDefined();
    const faults = Object.values(clean!.faults);
    expect(faults.every((settings) => settings.enabled === false && settings.errorRate === 0)).toBe(true);
  });

  it("puts the incident on fraud-check and leaves the others quiet", () => {
    expect(incident).toBeDefined();
    expect(incident!.faults["fraud-check"]).toEqual<ChaosSettings>({
      enabled: true,
      latencyMs: 700,
      errorRate: 0.35,
    });
    expect(incident!.faults["payment-api"].enabled).toBe(false);
    expect(incident!.faults.ledger.enabled).toBe(false);
    expect(activePreset(incident!.faults)).toBe("incident");
  });

  it("formats rates and clamps slider input", () => {
    expect(percentLabel(0.35)).toBe("35%");
    expect(clamp(2400, 0, 2000)).toBe(2000);
    expect(clamp(-4, 0, 2000)).toBe(0);
  });

  it("arms a fault when the slider leaves zero", () => {
    const idle: ChaosSettings = { enabled: false, latencyMs: 0, errorRate: 0 };
    expect(draftWithLatency(idle, 800).enabled).toBe(true);
    expect(draftWithErrorRate(idle, 0.4).errorRate).toBe(0.4);
    expect(draftWithErrorRate(idle, 1.4).errorRate).toBe(1);
  });
});
