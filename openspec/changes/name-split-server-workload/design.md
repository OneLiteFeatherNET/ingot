# Design

## Naming

A helper `ingot.serverFullname` returns `<fullname>-server` when `mode` is `split` and `<fullname>` otherwise. The
Deployment template uses it for the role-less server, and the HorizontalPodAutoscaler and the PodDisruptionBudget of the
server use it as their name and as the scale target. The role-based helper `ingot.workloadFullname` is not changed, so the
scalable names stay as they are.

## Selectors

The Deployment selector stays `app.kubernetes.io/name` and `app.kubernetes.io/instance`. The split pod template adds
`app.kubernetes.io/component: server`, which is not part of the selector, so the all-in-one selector still matches the split
pods. The Service `<fullname>` selector is unchanged. It cannot select the dashboard pods, because their instance is
`<release>-dashboard`.

## Upgrade

Helm treats the renamed Deployment as a new object. It creates `<fullname>-server` and prunes `<fullname>`. The Service keeps
selecting the labels that both generations carry, so endpoints remain during the replacement. No release has to be
uninstalled.
