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

// The paths and the bodies of the deploy scenario. Pure: the k6 script passes the generator and the sender in, so the
// unit tests need no k6 runtime.

import type { ArtifactSize } from '../lib/artifacts.ts';
import { thresholdFor } from '../lib/thresholds.ts';

export const DEPLOY_SIZES: readonly ArtifactSize[] = ['1KB', '1MB', '50MB', '200MB'];
/** The sizes the default executor cycles through. The 200 MB size runs in its own executor (profiles/options.ts). */
export const DEPLOY_SMALL_SIZES: readonly ArtifactSize[] = ['1KB', '1MB', '50MB'];
export const DEPLOY_LARGE_SIZE: ArtifactSize = '200MB';

/** The seed of a size's artifact: its one-based position in DEPLOY_SIZES, so the bytes of a size never change. */
export function deploySeed(size: ArtifactSize): number {
  return DEPLOY_SIZES.indexOf(size) + 1;
}

/**
 * Generates the body of one deploy, hands it to the sender and returns what the sender returns. Nothing keeps the body,
 * so it is released when the call returns: a virtual user holds one body per request in flight and no more (design D10).
 */
export function sendGeneratedBody<R>(
  generate: (seed: number, size: number) => Uint8Array,
  seed: number,
  size: number,
  send: (body: ArrayBuffer) => R,
): R {
  const bytes = generate(seed, size);
  // generateArtifact returns an array that owns its whole buffer, so the buffer is exactly the body.
  return send(bytes.buffer as ArrayBuffer);
}
/**
 * The p95 limit of the deploy profile. The iterations cycle through every size, so a quarter of the requests carry the
 * largest artifact and the p95 of the run falls among them: only the limit of the largest size can hold.
 */
export const DEPLOY_P95_MS = Math.max(...DEPLOY_SIZES.map((size) => thresholdFor('deploy', size).p95Ms));
/** A successful Maven deploy answers 200 OK, measured against Ingot 1.1.1. */
export const DEPLOY_EXPECTED_STATUSES: readonly number[] = [200];

/**
 * The tags of one deploy request. The artifact size has its own key: `size` is the pod size of the run, which the runner
 * tags every sample with, and a request tag of the same key would replace it on the deploy samples.
 */
export function deployRequestTags(size: ArtifactSize): Record<string, string> {
  return { scenario: 'deploy', artifact_size: size };
}

/**
 * The path of one deploy. The sequence number must be unique within a run, so that concurrent deploys never write the
 * same file and a release repository never refuses a redeploy.
 */
export function deployPath(
  repository: string,
  coordinate: { readonly groupId: string; readonly artifactId: string },
  sequence: number,
): string {
  const version = `1.0.${sequence}`;
  const directory = coordinate.groupId.split('.').join('/');
  return `/${repository}/${directory}/${coordinate.artifactId}/${version}/${coordinate.artifactId}-${version}.jar`;
}
