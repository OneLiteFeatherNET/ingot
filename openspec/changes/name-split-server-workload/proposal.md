# Proposal

## Why

In `mode: split` the chart names the server Deployment `<fullname>`, the same name the Service `<fullname>` has and the
name the all-in-one Deployment uses. An operator who runs `kubectl get deploy` sees one Deployment called `ingot` next to
`ingot-dashboard`, and cannot tell from the name which one serves the API and which one serves the dashboard. The
scalable mode already names its workloads by role (`-read`, `-write`, `-worker`), so the two split shapes name the same
kind of workload in two different ways.

## What Changes

- **Split server Deployment named by role.** In `mode: split` the server Deployment is named `<fullname>-server`, for
  example `ingot-server`. The all-in-one Deployment keeps `<fullname>`, so the drop-in contract and upstream adoption are
  unchanged, and the scalable Deployments keep `-read`, `-write` and `-worker`.
- **Split server pods carry the component label.** The pod template of the split server gets
  `app.kubernetes.io/component: server`. The Deployment selector does not change, because the selector of a Deployment is
  immutable and the all-in-one selector must keep matching the split pods.
- **Services keep their names and selectors.** The Service `<fullname>` keeps selecting the split server pods, so the
  Ingress, the HTTPRoute and the dashboard's `INGOT_BACKEND` stay as they are.
- **Objects that target the split server follow the new name.** The HorizontalPodAutoscaler and the PodDisruptionBudget of
  the split server use `<fullname>-server`. The ServiceMonitor selects Services and keeps its selector.

**BREAKING** for operators in `mode: split`: the Deployment `<fullname>` is replaced by `<fullname>-server`. Helm creates the
new Deployment and prunes the old one, so the server pods are replaced once during the upgrade. The Service keeps selecting
both generations of pods during the overlap, so endpoints stay available. Operators who run `kubectl rollout status
deployment/<fullname>` or refer to the old name in their own automation must switch to `<fullname>-server`.

### Out of scope

- The all-in-one and the scalable render. Their output must stay byte-identical to the render of the current chart.
- Renaming the Services, the dashboard Deployment, the claim or the ServiceAccount.
- Adding the component label to the Service selector. It is not needed to tell the pods apart, because the dashboard
  already differs by instance, and a changed Service selector would drop the old pods from the endpoints during the upgrade.
- Any change to the environment variables, the images or the probes.

## Capabilities

### Modified Capabilities

- `helm-chart`: the requirement "Modes of the chart" names the split server Deployment by its role.

## Impact

- `charts/ingot/templates/deployment.yaml`, `charts/ingot/templates/hpa.yaml`,
  `charts/ingot/templates/poddisruptionbudget.yaml` and `charts/ingot/templates/_helpers.tpl`: the name and the pod labels of
  the split server.
- `charts/ingot/tests/`: the split assertions use the new name.
- `charts/ingot/README.md` and the pages under `docs/gitbook/` that name the split Deployment.
- Commit and pull request: the code pull request ships as `feat(chart): name the split server workload after its role`
  (type `feat`, scope `chart`). It is a breaking change for split operators and carries a `BREAKING CHANGE:` footer.
