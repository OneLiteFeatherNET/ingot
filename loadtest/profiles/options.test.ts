import assert from 'node:assert/strict';
import { test } from 'node:test';
import { profileOptions } from './options.ts';

test('the breakpoint profile ramps the scenario and aborts on its p95 limit', () => {
  const options = profileOptions({ LOADTEST_PROFILE: 'breakpoint' }, 'resolve', 150);

  assert.equal(options.scenarios?.resolve?.executor, 'ramping-arrival-rate');
  assert.deepEqual(options.thresholds?.['http_req_duration{phase:ramp}'], [
    { threshold: 'p(95)<150', abortOnFail: true, delayAbortEval: '150s' },
  ]);
});

test('the breakpoint profile runs a warm-up scenario before the ramp', () => {
  const options = profileOptions({ LOADTEST_PROFILE: 'breakpoint' }, 'resolve', 150);

  assert.deepEqual(Object.keys(options.scenarios ?? {}), ['resolve-warmup', 'resolve']);
  assert.equal(options.scenarios?.['resolve-warmup']?.executor, 'constant-arrival-rate');
});

test('the breakpoint profile takes its ceiling and ramp minutes from the script variables', () => {
  const options = profileOptions(
    { LOADTEST_PROFILE: 'breakpoint', LOADTEST_CEILING: '300', LOADTEST_RAMP_MINUTES: '4' },
    'resolve',
    150,
  );

  const scenario = options.scenarios?.resolve;
  assert.ok(scenario?.executor === 'ramping-arrival-rate');
  assert.deepEqual(scenario.stages, [{ target: 300, duration: '4m' }]);
});

test('the plateau profile runs its five steps from the breakpoint in LOADTEST_BREAKPOINT', () => {
  const options = profileOptions({ LOADTEST_PROFILE: 'plateau', LOADTEST_BREAKPOINT: '100' }, 'resolve', 150);

  assert.deepEqual(Object.keys(options.scenarios ?? {}), [
    'plateau-1',
    'plateau-2',
    'plateau-3',
    'plateau-4',
    'plateau-5',
    'verdict-1',
    'verdict-2',
    'verdict-3',
    'verdict-4',
    'verdict-5',
  ]);
});

test('the plateau verdicts carry the p95 limit and the name of the scenario', () => {
  const options = profileOptions({ LOADTEST_PROFILE: 'plateau', LOADTEST_BREAKPOINT: '100' }, 'resolve', 150);

  const verdict = options.scenarios?.['verdict-1'];
  assert.equal(verdict?.env?.LOADTEST_STEP_P95_MS, '150');
  assert.equal(verdict?.env?.LOADTEST_STEP_SCENARIO, 'resolve');
});

test('the plateau profile is refused without a breakpoint, and the refusal names the variable', () => {
  assert.throws(() => profileOptions({ LOADTEST_PROFILE: 'plateau' }, 'resolve', 150), /LOADTEST_BREAKPOINT/);
});

test('the soak profile holds the rate in LOADTEST_RATE', () => {
  const options = profileOptions({ LOADTEST_PROFILE: 'soak', LOADTEST_RATE: '40' }, 'resolve', 150);

  const scenario = options.scenarios?.resolve;
  assert.ok(scenario?.executor === 'constant-arrival-rate');
  assert.equal(scenario.rate, 40);
});

test('the soak profile is refused without a rate, and the refusal names the variable', () => {
  assert.throws(() => profileOptions({ LOADTEST_PROFILE: 'soak' }, 'resolve', 150), /LOADTEST_RATE/);
});

test('a missing or unknown profile is refused, so the script never falls back to one iteration', () => {
  assert.throws(() => profileOptions({}, 'resolve', 150), /LOADTEST_PROFILE/);
  assert.throws(() => profileOptions({ LOADTEST_PROFILE: 'spike' }, 'resolve', 150), /spike/);
});

test('a number variable that is not a number is refused with its name', () => {
  assert.throws(
    () => profileOptions({ LOADTEST_PROFILE: 'breakpoint', LOADTEST_CEILING: 'many' }, 'resolve', 150),
    /LOADTEST_CEILING/,
  );
});

test('the breakpoint profile runs the whole ramp when LOADTEST_ABORT_ON_FAIL is false', () => {
  const options = profileOptions({ LOADTEST_PROFILE: 'breakpoint', LOADTEST_ABORT_ON_FAIL: 'false' }, 'resolve', 150);

  assert.deepEqual(options.thresholds?.['http_req_duration{phase:ramp}'], [
    { threshold: 'p(95)<150', abortOnFail: false, delayAbortEval: '150s' },
  ]);
});

test('the deploy profile runs the 200 MB size in its own constant-arrival-rate executor capped at the derived cap', () => {
  const options = profileOptions({ LOADTEST_PROFILE: 'soak', LOADTEST_RATE: '40' }, 'deploy', 150);

  const large = Object.values(options.scenarios ?? {}).filter((scenario) => scenario.exec === 'largeDeploy');
  assert.equal(large.length, 1, 'exactly one executor runs the 200 MB size');
  assert.equal(large[0]?.executor, 'constant-arrival-rate');
  assert.equal(large[0]?.maxVUs, 7, 'the derived cap of a 2Gi generator with 512Mi headroom');
});

test('the 200 MB executor runs only the 200 MB size and the other sizes keep their own executor', () => {
  const options = profileOptions({ LOADTEST_PROFILE: 'soak', LOADTEST_RATE: '40' }, 'deploy', 150);

  const scenarios = options.scenarios ?? {};
  assert.deepEqual(Object.keys(scenarios), ['deploy', 'deploy-200mb']);
  assert.equal(scenarios.deploy?.exec, 'default', 'the other sizes keep the default function');
  assert.equal(scenarios.deploy?.executor, 'constant-arrival-rate');
});

test('the two deploy executors together hold the rate of the profile', () => {
  const options = profileOptions({ LOADTEST_PROFILE: 'soak', LOADTEST_RATE: '40' }, 'deploy', 150);

  const scenarios = options.scenarios ?? {};
  assert.equal(scenarios.deploy?.executor === 'constant-arrival-rate' ? scenarios.deploy.rate : 0, 30);
  assert.equal(scenarios['deploy-200mb']?.executor === 'constant-arrival-rate' ? scenarios['deploy-200mb'].rate : 0, 10);
});

test('the 200 MB executor takes the cap given in LOADTEST_DEPLOY_CAP', () => {
  const options = profileOptions(
    { LOADTEST_PROFILE: 'soak', LOADTEST_RATE: '40', LOADTEST_DEPLOY_CAP: '4' },
    'deploy',
    150,
  );

  const large = options.scenarios?.['deploy-200mb'];
  assert.ok(large?.executor === 'constant-arrival-rate');
  assert.equal(large.maxVUs, 4);
});

test('a LOADTEST_DEPLOY_CAP over the memory rule is refused, and the refusal names the cap and the limit', () => {
  assert.throws(
    () => profileOptions({ LOADTEST_PROFILE: 'soak', LOADTEST_RATE: '40', LOADTEST_DEPLOY_CAP: '9' }, 'deploy', 150),
    /deploy cap 9 needs 2312Mi, more than the generator memory limit 2Gi/,
  );
});

test('a scenario other than deploy gets no 200 MB executor', () => {
  const options = profileOptions({ LOADTEST_PROFILE: 'soak', LOADTEST_RATE: '40' }, 'resolve', 150);

  assert.deepEqual(Object.keys(options.scenarios ?? {}), ['resolve']);
});

test('the plateau verdicts use the overridden p95 limit of the run scenario', () => {
  const options = profileOptions(
    {
      LOADTEST_PROFILE: 'plateau',
      LOADTEST_BREAKPOINT: '100',
      LOADTEST_THRESHOLD_SCENARIO: 'resolve',
      LOADTEST_THRESHOLD_P95_MS: '200',
    },
    'resolve',
    150,
  );

  assert.equal(options.scenarios?.['verdict-1']?.env?.LOADTEST_STEP_P95_MS, '200');
  assert.equal(options.scenarios?.['verdict-5']?.env?.LOADTEST_STEP_P95_MS, '200');
});

test('the breakpoint aborts at the overridden p95 limit of the run scenario', () => {
  const options = profileOptions(
    { LOADTEST_PROFILE: 'breakpoint', LOADTEST_THRESHOLD_SCENARIO: 'resolve', LOADTEST_THRESHOLD_P95_MS: '200' },
    'resolve',
    150,
  );

  assert.deepEqual(options.thresholds?.['http_req_duration{phase:ramp}'], [
    { threshold: 'p(95)<200', abortOnFail: true, delayAbortEval: '150s' },
  ]);
});

test('an override for another scenario leaves the declared p95 limit of this scenario', () => {
  const options = profileOptions(
    { LOADTEST_PROFILE: 'plateau', LOADTEST_BREAKPOINT: '100', LOADTEST_THRESHOLD_SCENARIO: 'resolve', LOADTEST_THRESHOLD_P95_MS: '200' },
    'mix',
    500,
  );

  assert.equal(options.scenarios?.['verdict-1']?.env?.LOADTEST_STEP_P95_MS, '500');
});

