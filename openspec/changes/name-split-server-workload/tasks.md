# Tasks

## 1. Proposal

- [x] 1.1 `docs(openspec): propose name-split-server-workload`: this change and nothing else. Verify:
  `openspec validate name-split-server-workload --strict` passes and the dash grep from the proposal prints nothing.

## 2. Chart

- [ ] 2.1 `test(chart)`: write failing render tests for `mode: split`: the server Deployment is `<fullname>-server`, its pod
  template carries `app.kubernetes.io/component: server`, the Deployment selector equals the all-in-one selector, the Service
  `<fullname>` selects the server pods and not the dashboard pods, and the autoscaler and the disruption budget target
  `<fullname>-server`. Verify: they fail against the current chart.
- [ ] 2.2 `feat(chart)`: add the helper `ingot.serverFullname` and use it in `templates/deployment.yaml`, `templates/hpa.yaml`
  and `templates/poddisruptionbudget.yaml`. Verify: the tests of 2.1 pass, and the renders of `allInOne` and `scalable` are
  byte-identical to the render of the previous commit.
- [ ] 2.3 `docs(chart)`: update the split sections of `charts/ingot/README.md` and the pages under `docs/gitbook/` that name the
  split server Deployment, and state the one-time replacement on upgrade. Verify: the names in the docs match the render.

## 3. Pull request

- [ ] 3.1 Open the code pull request with the title `feat(chart): name the split server workload after its role`, with the
  footer `BREAKING CHANGE: in mode split the server Deployment is named <fullname>-server`. Verify: the title passes the commit
  style hook, and the CI `chart` job is green.
