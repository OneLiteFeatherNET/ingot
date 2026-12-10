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
import { checkDeployCap, deployCapFor, memoryQuantityBytes, parseDeployCapOption } from './body-cap.ts';

const MIB = 1024 * 1024;
const GIB = 1024 * MIB;

test('the derived cap is the largest whole number whose bodies and headroom fit the memory limit', () => {
  // 7 x 200 MiB + 512 MiB = 1912 MiB fits 2 GiB; 8 x 200 MiB + 512 MiB = 2112 MiB does not.
  assert.equal(deployCapFor('2Gi', '512Mi'), 7);
});

test('the derived cap is zero when the memory limit is too small for one body and the headroom', () => {
  assert.equal(deployCapFor('256Mi', '512Mi'), 0);
});

test('a checked cap that fits the limit is returned unchanged', () => {
  assert.equal(checkDeployCap(7, '2Gi', '512Mi'), 7);
});

test('an override over the rule is refused, and the message names the cap and the memory limit', () => {
  assert.throws(
    () => checkDeployCap(9, '2Gi', '512Mi'),
    /deploy cap 9 needs 2312Mi, more than the generator memory limit 2Gi/,
  );
});

test('a cap of zero is refused, because a deploy needs at least one body in memory', () => {
  assert.throws(() => checkDeployCap(0, '2Gi', '512Mi'), /deploy cap 0/);
});

test('a limit too small for one body refuses the derived cap and names the limit', () => {
  assert.throws(() => checkDeployCap(deployCapFor('256Mi', '512Mi'), '256Mi', '512Mi'), /256Mi/);
});

test('a non-integer cap is refused', () => {
  assert.throws(() => checkDeployCap(2.5, '2Gi', '512Mi'), /whole number/);
});

test('memory quantities in binary suffixes are read in bytes', () => {
  assert.equal(memoryQuantityBytes('2Gi'), 2 * GIB);
  assert.equal(memoryQuantityBytes('512Mi'), 512 * MIB);
  assert.equal(memoryQuantityBytes('1Ki'), 1024);
});

test('a memory quantity that is not a Kubernetes quantity is refused and named', () => {
  assert.throws(() => memoryQuantityBytes('two gigabytes'), /two gigabytes/);
});

test('parseDeployCapOption returns undefined when --deploy-cap is absent', () => {
  assert.equal(parseDeployCapOption(['--topology', 'ha']), undefined);
});

test('parseDeployCapOption returns the whole number given after --deploy-cap', () => {
  assert.equal(parseDeployCapOption(['--scenario', 'deploy', '--deploy-cap', '4']), 4);
});

test('parseDeployCapOption refuses a value that is not a whole number and names it', () => {
  assert.throws(() => parseDeployCapOption(['--deploy-cap', 'many']), /"many"/);
});

test('parseDeployCapOption refuses a --deploy-cap without a value', () => {
  assert.throws(() => parseDeployCapOption(['--deploy-cap']), /--deploy-cap needs a value/);
});
