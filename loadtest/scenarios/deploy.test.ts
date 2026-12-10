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
import { createHash } from 'node:crypto';
import { readFileSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { test } from 'node:test';
import { ARTIFACT_SIZES, type ArtifactSize, generateArtifact } from '../lib/artifacts.ts';
import { thresholdFor } from '../lib/thresholds.ts';
import {
  DEPLOY_EXPECTED_STATUSES,
  DEPLOY_LARGE_SIZE,
  DEPLOY_P95_MS,
  DEPLOY_SIZES,
  DEPLOY_SMALL_SIZES,
  deployPath,
  deployRequestTags,
  deploySeed,
  sendGeneratedBody,
} from './deploy-plan.ts';

const SCENARIO_DIRECTORY = dirname(fileURLToPath(import.meta.url));

const COORDINATE = { groupId: 'net.onelitefeather.loadtest', artifactId: 'deploy-fixture' } as const;

test('the deploy scenario uploads 1 KB, 1 MB, 50 MB and 200 MB artifacts', () => {
  assert.deepEqual([...DEPLOY_SIZES], ['1KB', '1MB', '50MB', '200MB']);
  assert.equal(ARTIFACT_SIZES[DEPLOY_SIZES[3]!], 209_715_200);
});

test('a deploy writes the jar under a version of its own sequence number', () => {
  assert.equal(
    deployPath('snapshots', COORDINATE, 3),
    '/snapshots/net/onelitefeather/loadtest/deploy-fixture/1.0.3/deploy-fixture-1.0.3.jar',
  );
});

test('two deploys in one run never share a path', () => {
  assert.notEqual(deployPath('releases', COORDINATE, 1), deployPath('releases', COORDINATE, 2));
});

test('an accepted deploy answers 200 OK', () => {
  assert.deepEqual([...DEPLOY_EXPECTED_STATUSES], [200]);
});

test('the deploy script runs the profile the runner chose instead of a single iteration', () => {
  // The script imports k6 modules and cannot load under node, so its exports are read from the source.
  const source = readFileSync(join(SCENARIO_DIRECTORY, 'deploy.ts'), 'utf8');

  assert.match(source, /export const options = profileOptions\(__ENV, 'deploy', DEPLOY_P95_MS\);/);
  assert.match(source, /export \{ stepVerdict \} from '\.\.\/profiles\/step-verdict-k6\.ts';/);
});

test('the deploy profile is held to the p95 limit of its largest size, which dominates the p95 of the cycle', () => {
  assert.equal(DEPLOY_P95_MS, thresholdFor('deploy', '200MB').p95Ms);
});

const sha1 = (bytes: ArrayBufferLike): string => createHash('sha1').update(new Uint8Array(bytes)).digest('hex');
const SMALL = ARTIFACT_SIZES['1KB'];

/** A generator that records its calls in the log and returns the seeded bytes of the small artifact. */
function fakeGenerator(log: string[]) {
  const calls: { seed: number; size: number }[] = [];
  const generate = (seed: number, size: number): Uint8Array => {
    calls.push({ seed, size });
    log.push('generate');
    return generateArtifact(seed, SMALL);
  };
  return { generate, calls };
}

test('the 200 MB body is generated before the request is sent', () => {
  const log: string[] = [];
  const { generate } = fakeGenerator(log);

  sendGeneratedBody(generate, deploySeed('200MB'), ARTIFACT_SIZES['200MB'], () => {
    log.push('send');
  });

  assert.deepEqual(log, ['generate', 'send']);
});

test('the 200 MB body is generated again on the next call, so no body is kept between calls', () => {
  const log: string[] = [];
  const { generate, calls } = fakeGenerator(log);
  const send = () => {
    log.push('send');
  };

  sendGeneratedBody(generate, deploySeed('200MB'), ARTIFACT_SIZES['200MB'], send);
  sendGeneratedBody(generate, deploySeed('200MB'), ARTIFACT_SIZES['200MB'], send);

  assert.equal(calls.length, 2, 'the generator runs once per call');
});

test('the 200 MB body is generated at the size of 200 MB from the seed of that size', () => {
  const log: string[] = [];
  const { generate, calls } = fakeGenerator(log);

  sendGeneratedBody(generate, deploySeed('200MB'), ARTIFACT_SIZES['200MB'], () => undefined);

  assert.deepEqual(calls, [{ seed: deploySeed('200MB'), size: ARTIFACT_SIZES['200MB'] }]);
});

test('the bytes sent have the seeded SHA-1 that the generator produces for their seed', () => {
  const log: string[] = [];
  const { generate } = fakeGenerator(log);
  let sent = '';

  sendGeneratedBody(generate, 4, ARTIFACT_SIZES['200MB'], (body) => {
    sent = sha1(body);
  });

  assert.equal(sent, sha1(generateArtifact(4, SMALL).buffer));
});

test('the sender answers the value that sendGeneratedBody returns', () => {
  const log: string[] = [];
  const { generate } = fakeGenerator(log);

  const answer = sendGeneratedBody(generate, deploySeed('200MB'), ARTIFACT_SIZES['200MB'], () => 200);

  assert.equal(answer, 200);
});

test('each size of the deploy has its own seed, and the 200 MB size is the fourth', () => {
  assert.equal(deploySeed('200MB'), 4);
  const sizes: readonly ArtifactSize[] = ['1KB', '1MB', '50MB', '200MB'];
  assert.equal(new Set(sizes.map(deploySeed)).size, 4);
});

test('the deploy requests carry the artifact size under their own key, so the pod size tag of the run is kept', () => {
  const tags = deployRequestTags('1MB');

  assert.deepEqual(tags, { scenario: 'deploy', artifact_size: '1MB' });
  assert.equal('size' in tags, false, 'size is the pod size tag of the run');
});
