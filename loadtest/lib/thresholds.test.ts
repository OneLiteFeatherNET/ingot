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
import assert from 'node:assert/strict';
import { test } from 'node:test';
import { SCENARIOS } from './config.ts';
import {
  MAX_ERROR_RATE,
  THRESHOLDS,
  overriddenP95Ms,
  parseThresholdOverride,
  thresholdFor,
  thresholdOverrideVariables,
} from './thresholds.ts';

const DESIGN_SCENARIOS = [
  'resolve',
  'resolve-miss',
  'metadata',
  'deploy',
  'mirror',
  'auth',
  'search-browse',
  'dashboard',
  'mix',
] as const;

test('every scenario named in the design has a threshold entry', () => {
  for (const scenario of DESIGN_SCENARIOS) {
    assert.ok(
      THRESHOLDS.some((entry) => entry.scenario === scenario),
      `no threshold for scenario ${scenario}`,
    );
  }
});

test('the scenario list of the config matches the scenarios of the design', () => {
  assert.deepEqual([...SCENARIOS].sort(), [...DESIGN_SCENARIOS].sort());
});

test('the resolve p95 threshold is 150 ms as the design states', () => {
  assert.equal(thresholdFor('resolve').p95Ms, 150);
});

test('the deploy p95 threshold for the 1 MB upload is 2 seconds as the design states', () => {
  assert.equal(thresholdFor('deploy', '1MB').p95Ms, 2_000);
});

test('the error rate limit of a passing step is one percent', () => {
  assert.equal(MAX_ERROR_RATE, 0.01);
});

test('thresholdFor refuses a deploy without a size', () => {
  assert.throws(() => thresholdFor('deploy'), /deploy/);
});

test('a threshold override names a scenario and a whole number of milliseconds', () => {
  assert.deepEqual(parseThresholdOverride('resolve=200'), { scenario: 'resolve', p95Ms: 200 });
  assert.deepEqual(parseThresholdOverride('search-browse=800'), { scenario: 'search-browse', p95Ms: 800 });
});

test('a threshold override refuses a value that is not a positive whole number of milliseconds', () => {
  for (const value of ['resolve=0', 'resolve=-5', 'resolve=1.5', 'resolve=200ms', 'resolve=', 'resolve=abc']) {
    assert.throws(() => parseThresholdOverride(value), /positive whole number of milliseconds/, value);
  }
});

test('a threshold override refuses a scenario that does not exist, and names the known ones', () => {
  assert.throws(() => parseThresholdOverride('spike=200'), /spike.*expected one of.*resolve/);
});

test('a threshold override refuses a text without the equals sign', () => {
  assert.throws(() => parseThresholdOverride('resolve'), /scenario=milliseconds/);
});

test('a threshold override refuses deploy, whose threshold depends on the artifact size', () => {
  assert.throws(() => parseThresholdOverride('deploy=200'), /deploy.*size/);
});

test('the run passes the override of its own scenario to the scripts', () => {
  assert.deepEqual(thresholdOverrideVariables(['--scenario', 'resolve', '--threshold', 'resolve=200'], 'resolve'), {
    LOADTEST_THRESHOLD_SCENARIO: 'resolve',
    LOADTEST_THRESHOLD_P95_MS: '200',
  });
});

test('a run without a threshold flag passes no override', () => {
  assert.deepEqual(thresholdOverrideVariables(['--scenario', 'resolve'], 'resolve'), {});
});

test('a run refuses an override that names another scenario than its own', () => {
  assert.throws(
    () => thresholdOverrideVariables(['--threshold', 'resolve=200'], 'mix'),
    /resolve.*mix/,
  );
});

test('a run refuses a second threshold flag instead of silently keeping one', () => {
  assert.throws(
    () => thresholdOverrideVariables(['--threshold', 'resolve=200', '--threshold', 'resolve=300'], 'resolve'),
    /once/,
  );
});

test('a script uses the overridden p95 limit for the named scenario only', () => {
  const env = { LOADTEST_THRESHOLD_SCENARIO: 'resolve', LOADTEST_THRESHOLD_P95_MS: '200' };

  assert.equal(overriddenP95Ms(env, 'resolve', 150), 200);
  assert.equal(overriddenP95Ms(env, 'mix', 500), 500);
});

test('a script keeps the declared p95 limit when no override is set', () => {
  assert.equal(overriddenP95Ms({}, 'resolve', 150), 150);
});

test('a script refuses an override in its environment that is not a positive whole number', () => {
  const env = { LOADTEST_THRESHOLD_SCENARIO: 'resolve', LOADTEST_THRESHOLD_P95_MS: '0' };

  assert.throws(() => overriddenP95Ms(env, 'resolve', 150), /LOADTEST_THRESHOLD_P95_MS/);
});

