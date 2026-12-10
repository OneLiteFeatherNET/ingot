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
// The concurrency cap of the 200 MB deploy (design D10). Each in-flight 200 MB request holds one body in the memory of the
// load generator pod, so the cap is the largest whole number of bodies that fits that memory next to the headroom of the
// runtime. Pure: the limit and the headroom are passed in, so the unit tests need no cluster and no environment.

import { ARTIFACT_SIZES } from './artifacts.ts';

const BODY_BYTES = ARTIFACT_SIZES['200MB'];
const MIB = 1024 * 1024;

const QUANTITY = /^(\d+)(Ki|Mi|Gi|Ti|k|M|G|T)?$/;
const SUFFIX_FACTORS: Readonly<Record<string, number>> = {
  Ki: 1024,
  Mi: 1024 ** 2,
  Gi: 1024 ** 3,
  Ti: 1024 ** 4,
  k: 1_000,
  M: 1_000_000,
  G: 1_000_000_000,
  T: 1_000_000_000_000,
};

/** Reads a Kubernetes memory quantity such as `2Gi` or `512Mi` as a number of bytes. */
export function memoryQuantityBytes(quantity: string): number {
  const match = QUANTITY.exec(quantity);
  if (match === null) {
    throw new Error(`refusing memory quantity "${quantity}": use a Kubernetes quantity such as 512Mi or 2Gi`);
  }
  const factor = match[2] === undefined ? 1 : SUFFIX_FACTORS[match[2]];
  return Number(match[1]) * (factor ?? 1);
}

/** The largest cap that satisfies cap x 200 MiB + headroom <= limit. Zero when not even one body fits. */
export function deployCapFor(memoryLimit: string, headroom: string): number {
  const spare = memoryQuantityBytes(memoryLimit) - memoryQuantityBytes(headroom);
  return Math.max(0, Math.floor(spare / BODY_BYTES));
}

/** Refuses a cap that is not a whole number of at least one, or whose bodies and headroom exceed the memory limit. */
export function checkDeployCap(cap: number, memoryLimit: string, headroom: string): number {
  if (!Number.isInteger(cap)) {
    throw new Error(`refusing deploy cap ${cap}: a cap is a whole number`);
  }
  if (cap < 1) {
    throw new Error(
      `refusing deploy cap ${cap}: one 200 MB body and the ${headroom} headroom do not fit the generator memory limit ${memoryLimit}`,
    );
  }
  const neededMiB = Math.ceil((cap * BODY_BYTES + memoryQuantityBytes(headroom)) / MIB);
  if (neededMiB * MIB > memoryQuantityBytes(memoryLimit)) {
    throw new Error(`deploy cap ${cap} needs ${neededMiB}Mi, more than the generator memory limit ${memoryLimit}`);
  }
  return cap;
}

/** Reads `--deploy-cap`, an override of the derived cap. Without it the cap is derived from the memory limit. */
export function parseDeployCapOption(argv: readonly string[]): number | undefined {
  const index = argv.indexOf('--deploy-cap');
  if (index === -1) {
    return undefined;
  }
  const value = argv[index + 1];
  if (value === undefined || value.startsWith('--')) {
    throw new Error('--deploy-cap needs a value; expected a whole number of at least 1');
  }
  if (!/^\d+$/.test(value)) {
    throw new Error(`refusing --deploy-cap "${value}": expected a whole number`);
  }
  return Number(value);
}
