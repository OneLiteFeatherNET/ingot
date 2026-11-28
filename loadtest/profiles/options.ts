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
// The k6 options of a scenario script for the profile the runner chose. The runner passes LOADTEST_PROFILE and the
// profile inputs as script variables, and a scenario exports what this returns as its `options`. Without it k6 runs a
// single iteration. Pure: the caller hands in __ENV, so the unit tests pass a plain object.

import type { Options } from 'k6/options';
import { checkDeployCap, deployCapFor } from '../lib/body-cap.ts';
import { K6_GENERATOR_HEADROOM, K6_GENERATOR_MEMORY_LIMIT, PROFILES, type Profile } from '../lib/config.ts';
import { overriddenP95Ms } from '../lib/thresholds.ts';
import { BREAKPOINT_DEFAULT_CEILING, breakpointScenario } from './breakpoint.ts';
import { plateauScenarios, plateauSteps } from './plateau.ts';
import { soakScenario } from './soak.ts';
import { plateauVerdictScenarios } from './step-verdict.ts';

export type ScriptVariables = Readonly<Record<string, string | undefined>>;

/** The function of the scenario module that each iteration runs. */
const EXEC = 'default';
/** The function that runs the 200 MB deploy alone, see scenarios/deploy.ts. */
export const LARGE_DEPLOY_EXEC = 'largeDeploy';
/** The deploy cycles through four sizes, so the 200 MB size takes a quarter of the arrival rate, as it did in one executor. */
const LARGE_DEPLOY_SHARE = 1 / 4;
const DEPLOY_SCENARIO = 'deploy';
/** The rate variables that split between the two deploy executors. */
const RATE_VARIABLES = ['LOADTEST_RATE', 'LOADTEST_BREAKPOINT', 'LOADTEST_CEILING'] as const;

type Scenarios = NonNullable<Options['scenarios']>;

export function profileOptions(env: ScriptVariables, scenario: string, declaredP95Ms: number): Options {
  const p95Ms = overriddenP95Ms(env, scenario, declaredP95Ms);
  if (scenario !== DEPLOY_SCENARIO) {
    return singleProfile(env, scenario, p95Ms, EXEC, true);
  }
  // The 200 MB size runs in its own executor, whose maxVUs is the cap that fits the memory of the generator (design D10).
  // Each executor takes its share of every rate, so the total rate of the profile does not change.
  const cap = deployCapOf(env);
  const rest = singleProfile(scaledRates(env, 1 - LARGE_DEPLOY_SHARE), scenario, p95Ms, EXEC, true);
  const large = singleProfile(scaledRates(env, LARGE_DEPLOY_SHARE), scenario, p95Ms, LARGE_DEPLOY_EXEC, false);
  return {
    scenarios: { ...rest.scenarios, ...suffixedCapped(large.scenarios ?? {}, '-200mb', cap) },
    thresholds: rest.thresholds,
  };
}

function singleProfile(
  env: ScriptVariables,
  scenario: string,
  p95Ms: number,
  exec: string,
  verdicts: boolean,
): Options {
  switch (profileOf(env)) {
    case 'breakpoint': {
      const breakpoint = breakpointScenario({
        exec,
        p95Ms,
        ceiling: optionalNumber(env, 'LOADTEST_CEILING'),
        minutes: optionalNumber(env, 'LOADTEST_RAMP_MINUTES'),
        abortOnFail: env.LOADTEST_ABORT_ON_FAIL !== 'false',
      });
      return {
        scenarios: { [`${scenario}-warmup`]: breakpoint.warmup, [scenario]: breakpoint.scenario },
        thresholds: breakpoint.thresholds,
      };
    }
    case 'plateau': {
      const steps = plateauSteps(
        requiredNumber(env, 'LOADTEST_BREAKPOINT'),
        optionalNumber(env, 'LOADTEST_HOLD_MINUTES'),
      );
      const verdictScenarios = verdicts ? plateauVerdictScenarios(steps, scenario, p95Ms) : {};
      return { scenarios: { ...plateauScenarios(steps, exec), ...verdictScenarios } };
    }
    case 'soak':
      return {
        scenarios: {
          [scenario]: soakScenario({
            exec,
            rate: requiredNumber(env, 'LOADTEST_RATE'),
            minutes: optionalNumber(env, 'LOADTEST_SOAK_MINUTES'),
          }),
        },
      };
  }
}

/** The cap of the 200 MB deploy: the override of LOADTEST_DEPLOY_CAP, or the largest cap the generator memory fits. */
function deployCapOf(env: ScriptVariables): number {
  const override = env.LOADTEST_DEPLOY_CAP;
  const cap =
    override === undefined || override === ''
      ? deployCapFor(K6_GENERATOR_MEMORY_LIMIT, K6_GENERATOR_HEADROOM)
      : Number(override);
  return checkDeployCap(cap, K6_GENERATOR_MEMORY_LIMIT, K6_GENERATOR_HEADROOM);
}

/**
 * Returns the variables with each rate multiplied by a share, at least one request per second. The ceiling of the
 * breakpoint is written out when it is left to its default, so the share applies to the default as well.
 */
function scaledRates(env: ScriptVariables, share: number): ScriptVariables {
  const scaled: Record<string, string | undefined> = { ...env };
  for (const name of RATE_VARIABLES) {
    const raw = env[name] ?? (name === 'LOADTEST_CEILING' ? String(BREAKPOINT_DEFAULT_CEILING) : undefined);
    const value = Number(raw);
    // A value that is not a number stays as it is, so the profile refuses it with the name of the variable.
    if (raw !== undefined && raw !== '' && Number.isFinite(value)) {
      scaled[name] = String(Math.max(1, Math.round(value * share)));
    }
  }
  return scaled;
}

/** Renames the scenarios of the 200 MB executor and caps their virtual users. */
function suffixedCapped(scenarios: Scenarios, suffix: string, cap: number): Scenarios {
  return Object.fromEntries(
    Object.entries(scenarios).map(([name, scenario]) => {
      if (scenario.executor === 'constant-arrival-rate' || scenario.executor === 'ramping-arrival-rate') {
        return [`${name}${suffix}`, { ...scenario, maxVUs: cap, preAllocatedVUs: Math.min(scenario.preAllocatedVUs, cap) }];
      }
      return [`${name}${suffix}`, scenario];
    }),
  );
}

function profileOf(env: ScriptVariables): Profile {
  const value = env.LOADTEST_PROFILE;
  const profile = PROFILES.find((candidate) => candidate === value);
  if (profile === undefined) {
    throw new Error(`set LOADTEST_PROFILE to one of ${PROFILES.join(', ')}, got "${value ?? ''}"`);
  }
  return profile;
}

function optionalNumber(env: ScriptVariables, name: string): number | undefined {
  const value = env[name];
  if (value === undefined || value === '') {
    return undefined;
  }
  const number = Number(value);
  if (!Number.isFinite(number)) {
    throw new Error(`${name} must be a number, got "${value}"`);
  }
  return number;
}

function requiredNumber(env: ScriptVariables, name: string): number {
  const number = optionalNumber(env, name);
  if (number === undefined) {
    throw new Error(`set ${name}: the profile ${env.LOADTEST_PROFILE ?? ''} needs it`);
  }
  return number;
}
