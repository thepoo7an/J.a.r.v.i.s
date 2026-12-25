import type { BenchmarkTarget, LocalModelSpec } from '../types';

export interface CompatibilityReport {
  fitsRam: boolean;
  fitsStorage: boolean;
  status: 'compatible' | 'tight' | 'incompatible';
  totalInstalledGb: number;
  remainingStorageGb: number;
}

export function evaluateModelCompatibility(
  model: LocalModelSpec,
  allModels: LocalModelSpec[],
  benchmark: BenchmarkTarget
): CompatibilityReport {
  const totalInstalledGb = Number(
    allModels
      .filter((m) => m.installed)
      .reduce((acc, m) => acc + m.sizeGb, 0)
      .toFixed(2)
  );

  const deltaGb = model.installed ? 0 : model.sizeGb;
  const remainingStorageGb = Number((benchmark.freeStorageGb - deltaGb).toFixed(2));
  const fitsStorage = remainingStorageGb >= 1.5;
  const ramBudgetGb = benchmark.ramGb * 0.55; // leave headroom for Android OS + UI + STT/TTS
  const fitsRam = model.ramRequiredGb <= ramBudgetGb;

  let status: CompatibilityReport['status'] = 'compatible';
  if (!fitsStorage || model.ramRequiredGb > benchmark.ramGb * 0.72) {
    status = 'incompatible';
  } else if (!fitsRam || remainingStorageGb < 6) {
    status = 'tight';
  }

  return {
    fitsRam,
    fitsStorage,
    status,
    totalInstalledGb,
    remainingStorageGb,
  };
}

export function evaluateBenchmarkTargets(benchmark: BenchmarkTarget): {
  latencyMeetsTarget: boolean;
  speedMeetsTarget: boolean;
  ramHealthy: boolean;
} {
  return {
    latencyMeetsTarget: benchmark.firstTokenLatencySec < 5,
    speedMeetsTarget: benchmark.generationTokPerSec >= 8,
    ramHealthy: benchmark.peakRamGb <= benchmark.ramGb * 0.65,
  };
}
