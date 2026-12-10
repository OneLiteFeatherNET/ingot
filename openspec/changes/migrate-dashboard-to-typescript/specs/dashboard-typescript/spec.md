# Spec Delta

## Purpose

The dashboard source under `reposilite-frontend/` is TypeScript under a strict compiler setting, its response shapes come from the committed OpenAPI description, and the number of explicit `any` values only falls. The served dashboard does not change: its routes, its placeholders, its extension points and its anchors behave as they did before the migration.

## ADDED Requirements

### Requirement: Strict type checking of dashboard source

The dashboard SHALL type-check with `vue-tsc` under `strict: true` for every `.ts` file and every `.vue` file with `lang="ts"`, and the frontend CI job SHALL run `npm run typecheck`. A `.js` file under `src/` SHALL NOT be type-checked until the transition ends, and at the end of the transition no `.js` file under `src/` SHALL remain outside the files listed as vendored or generated.

#### Scenario: A new typed component fails on a type error

- **WHEN** a `.vue` file with `lang="ts"` passes a string to a prop declared as a number
- **THEN** `npm run typecheck` fails and the frontend CI job is red

#### Scenario: JavaScript is not checked during the transition

- **WHEN** a `.js` module under `src/` contains a type error and the transition is not finished
- **THEN** `npm run typecheck` still passes, because `checkJs` is off

#### Scenario: The transition ends

- **WHEN** the final migration pull request is merged
- **THEN** no `.js` file remains under `src/`, `server/`, `e2e/` or `fake-api/` except those listed as vendored or generated, and `allowJs` is off

### Requirement: API shapes come from the OpenAPI description

The dashboard SHALL declare its API response and request shapes in `src/types/api.ts`, generated from `docs/openapi/ingot-openapi.json` by the committed generator and committed without manual edits. A unit test SHALL fail when the committed file differs from a fresh generation from the committed description.

#### Scenario: The description changes without the generated file

- **WHEN** a change to `docs/openapi/ingot-openapi.json` is not followed by a regeneration of `src/types/api.ts`
- **THEN** the freshness test fails with a message that names the regeneration command

#### Scenario: The generated file is used by stores

- **WHEN** a store module reads a response shape
- **THEN** it imports the named type from `src/types/api.ts`, and does not declare a copy of the shape

### Requirement: Explicit any values are rejected by lint

The `reposilite-frontend/eslint.config.ts` configuration SHALL set the rule `@typescript-eslint/no-explicit-any` to `error` for the `**/*.ts` and `**/*.vue` files, so every explicit `any` in those files is a lint error that fails the run. The dashboard SHALL NOT keep a per-file budget of explicit `any` values: no `src/types/any-budget.json` file and no test for it exist, and an explicit `any` SHALL be replaced by a typed shape rather than recorded in a file or excused by a comment.

#### Scenario: A new any fails lint

- **WHEN** a pull request adds an explicit `any` to a `.ts` or `.vue` file under `src/`
- **THEN** the `@typescript-eslint/no-explicit-any` rule reports it as an error and the lint run fails

#### Scenario: No budget file exists

- **WHEN** the dashboard source is checked out
- **THEN** `src/types/any-budget.json` and `src/types/any-budget.test.ts` do not exist

### Requirement: Dashboard behaviour and contracts are unchanged by the migration

A migration pull request SHALL NOT change the rendered behaviour of the dashboard, and the built stylesheet SHALL stay byte-identical to the baseline of its phase, apart from the content hash in its file name.

#### Scenario: The stylesheet differs after a conversion

- **WHEN** a slice changes the built CSS apart from the hash in its file name
- **THEN** the slice is not ready to merge

#### Scenario: The contract names keep their values

- **WHEN** any migration pull request is built
- **THEN** the routes, the `{{REPOSILITE.*}}` placeholders, the `data-ingot-*` attributes, the plugin extension points, the anchor registry and `src/router/dashboard-segments.json` are unchanged, and the segment file is byte-identical to `charts/ingot/files/dashboard-segments.json`

#### Scenario: The smoke set passes

- **WHEN** a pull request runs the end-to-end smoke set of its slice
- **THEN** every spec passes without a changed snapshot

#### Scenario: A chunk grows

- **WHEN** a built JavaScript chunk grows by more than 2 percent
- **THEN** the pull request states the growth and its reason in its description
