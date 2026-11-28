/*
 * Copyright (c) 2026 OneLiteFeather
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
// The thresholds of every scenario, declared in one place (design D3). The numbers are a starting point only:
// every value is marked "to be tuned by the maintainer" and changes after the first reference runs.
// A run may override the p95 limit of its scenario with `--threshold <scenario>=<ms>`. The runner passes the override to
// the scripts as two variables, and the override is never written into this file.

import type { ArtifactSize } from './artifacts.ts';
import { SCENARIOS, type Scenario } from './config.ts';

/** A plateau step passes only while its error rate stays under this limit. Applies to every scenario. */
export const MAX_ERROR_RATE = 0.01;

export interface ScenarioThreshold {
  readonly scenario: Scenario;
  /** Set for the deploy scenario, whose latency depends on the artifact size. */
  readonly size?: ArtifactSize;
  /** The p95 latency limit in milliseconds. */
  readonly p95Ms: number;
}

// to be tuned by the maintainer: every value below except resolve (150 ms) and the 1 MB deploy (2 s) is a placeholder.
export const THRESHOLDS: readonly ScenarioThreshold[] = [
  { scenario: 'resolve', p95Ms: 150 },
  { scenario: 'resolve-miss', p95Ms: 150 },
  { scenario: 'metadata', p95Ms: 150 },
  { scenario: 'deploy', size: '1KB', p95Ms: 1_000 },
  { scenario: 'deploy', size: '1MB', p95Ms: 2_000 },
  { scenario: 'deploy', size: '50MB', p95Ms: 15_000 },
  { scenario: 'deploy', size: '200MB', p95Ms: 60_000 },
  { scenario: 'mirror', p95Ms: 300 },
  { scenario: 'auth', p95Ms: 300 },
  { scenario: 'search-browse', p95Ms: 500 },
  { scenario: 'dashboard', p95Ms: 500 },
  { scenario: 'mix', p95Ms: 500 },
];

export function thresholdFor(scenario: Scenario, size?: ArtifactSize): ScenarioThreshold {
  const entry = THRESHOLDS.find((candidate) => candidate.scenario === scenario && candidate.size === size);
  if (entry === undefined) {
    throw new Error(
      size === undefined
        ? `no threshold for scenario ${scenario}; a scenario with sizes needs one of them`
        : `no threshold for scenario ${scenario} with size ${size}`,
    );
  }
  return entry;
}

/** The runner flag that overrides the p95 limit of the scenario of its run, as `--threshold resolve=200`. */
export const THRESHOLD_FLAG = '--threshold';
/** The script variables the runner sets for an override. A run has one scenario, so one pair is enough. */
export const THRESHOLD_SCENARIO_VARIABLE = 'LOADTEST_THRESHOLD_SCENARIO';
export const THRESHOLD_P95_VARIABLE = 'LOADTEST_THRESHOLD_P95_MS';

export interface ThresholdOverride {
  readonly scenario: Scenario;
  /** The p95 limit in milliseconds that replaces the declared one for the scenario. */
  readonly p95Ms: number;
}

/** Reads one `scenario=milliseconds` value. A deploy has one limit per artifact size, so the override cannot name it. */
export function parseThresholdOverride(text: string): ThresholdOverride {
  const separator = text.indexOf('=');
  if (separator === -1) {
    throw new Error(`${THRESHOLD_FLAG} takes scenario=milliseconds, for example resolve=200, got "${text}"`);
  }
  const name = text.slice(0, separator);
  const scenario = SCENARIOS.find((candidate) => candidate === name);
  if (scenario === undefined) {
    throw new Error(`unknown scenario "${name}" in ${THRESHOLD_FLAG}; expected one of: ${SCENARIOS.join(', ')}`);
  }
  if (scenario === 'deploy') {
    throw new Error(`${THRESHOLD_FLAG} cannot name deploy: its limit depends on the artifact size, and the override does not name a size`);
  }
  return { scenario, p95Ms: positiveMilliseconds(text.slice(separator + 1), THRESHOLD_FLAG) };
}

/**
 * The script variables of a run that carries a `--threshold` flag, empty when it carries none. The override must name the
 * scenario of the run: a run has one scenario, and an override for another one would silently change nothing.
 */
export function thresholdOverrideVariables(argv: readonly string[], runScenario: string): Record<string, string> {
  const values = argv.flatMap((argument, index) => (argument === THRESHOLD_FLAG ? [argv[index + 1] ?? ''] : []));
  if (values.length === 0) {
    return {};
  }
  if (values.length > 1) {
    throw new Error(`give ${THRESHOLD_FLAG} once: a run overrides the limit of its own scenario only`);
  }
  const override = parseThresholdOverride(values[0] ?? '');
  if (override.scenario !== runScenario) {
    throw new Error(
      `${THRESHOLD_FLAG} names ${override.scenario}, but this run uses ${runScenario}; give the scenario of the run`,
    );
  }
  return {
    [THRESHOLD_SCENARIO_VARIABLE]: override.scenario,
    [THRESHOLD_P95_VARIABLE]: String(override.p95Ms),
  };
}

/** The p95 limit a script uses: the override when the environment names its scenario, else the declared limit. */
export function overriddenP95Ms(
  env: Readonly<Record<string, string | undefined>>,
  scenario: string,
  declaredMs: number,
): number {
  if (env[THRESHOLD_SCENARIO_VARIABLE] !== scenario) {
    return declaredMs;
  }
  return positiveMilliseconds(env[THRESHOLD_P95_VARIABLE] ?? '', THRESHOLD_P95_VARIABLE);
}

function positiveMilliseconds(text: string, label: string): number {
  if (!/^[1-9]\d*$/.test(text)) {
    throw new Error(`${label} must be a positive whole number of milliseconds, got "${text}"`);
  }
  return Number(text);
}

