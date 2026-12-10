## MODIFIED Requirements

### Requirement: Modes of the chart

The value `mode` SHALL accept `allInOne` (the default) or `split`, and the schema SHALL reject any other value. In `allInOne`
the chart SHALL render one workload of the all-in-one image, named with the fullname. In `split` it SHALL render a server
workload with `INGOT_TARGET=server`, named `<fullname>-server`, and a dashboard workload of the dashboard image, with a
Service for each. The Service named with the fullname SHALL select the split server pods.

#### Scenario: The default renders one workload

- **WHEN** the chart is rendered with no mode set
- **THEN** exactly one Deployment and one Service are rendered, with the all-in-one image, and the Deployment is named with
  the fullname

#### Scenario: Split renders two workloads

- **WHEN** the chart is rendered with `mode: split`
- **THEN** two Deployments and two Services are rendered, the server Deployment is named `<fullname>-server` and sets
  `INGOT_TARGET=server`, and the dashboard Deployment sets `INGOT_BACKEND` to the server Service

#### Scenario: Split server pods carry the component label

- **WHEN** the chart is rendered with `mode: split`
- **THEN** the pod template of the server Deployment has the label `app.kubernetes.io/component: server`, and the Deployment
  selector is the same as in `allInOne`

#### Scenario: The autoscaler and the disruption budget follow the split server name

- **WHEN** the chart is rendered with `mode: split` and autoscaling enabled
- **THEN** the HorizontalPodAutoscaler scales the Deployment `<fullname>-server`, and the PodDisruptionBudget of the server is
  named `<fullname>-server`

#### Scenario: An unknown mode is rejected

- **WHEN** the chart is installed with `mode: both`
- **THEN** the schema validation fails before anything is rendered
