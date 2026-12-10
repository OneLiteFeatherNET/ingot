"""Golden renders of the defaults.

Three inputs are rendered with `helm template`: the all-in-one default with no values, the split mode and the staging
fixture with the migration overrides. Each render is reduced to its parsed manifests sorted by kind and name, and the
result must equal the stored golden under fixtures/golden/. A change that alters a default fails here, so it has to be
made on purpose by regenerating the golden in the same commit.

The chart version and the appVersion are read from Chart.yaml and replaced by placeholders in the render, so a release
bump does not touch the goldens. Only a whole-token match counts, and a render that uses the wrong value still fails.

No cluster, no network, no clock: each test runs helm in a subprocess and reads one file.

Run from the repository root:

    python3 -m unittest discover -s charts/ingot/tests -t charts/ingot/tests -v
"""

import os
import re
import subprocess
import unittest

import yaml

TESTS_DIR = os.path.dirname(os.path.abspath(__file__))
CHART_DIR = os.path.dirname(TESTS_DIR)
HELM = os.environ.get("HELM", "helm")
GOLDEN_DIR = os.path.join(TESTS_DIR, "fixtures", "golden")
STAGING_VALUES = os.path.join(TESTS_DIR, "fixtures", "staging-values.yaml")
MIGRATION_OVERRIDES = ["--set", "nameOverride=reposilite", "--set", "fullnameOverride=reposilite"]
CHART_VERSION_PLACEHOLDER = "<chart-version>"
APP_VERSION_PLACEHOLDER = "<app-version>"


def canonical(manifests):
    """Sorts the parsed manifests by kind and name, so that the order of helm output does not matter."""
    return sorted(manifests, key=lambda doc: (doc.get("kind", ""), doc["metadata"]["name"]))


def chart_metadata():
    """Returns the chart name, the chart version and the appVersion declared in Chart.yaml."""
    with open(os.path.join(CHART_DIR, "Chart.yaml"), encoding="utf-8") as handle:
        chart = yaml.safe_load(handle)
    return str(chart["name"]), str(chart["version"]), str(chart["appVersion"])


def normalize(node, chart_name, chart_version, app_version):
    """Replaces the version values derived from Chart.yaml by placeholders.

    The helm.sh/chart label is name-version, so only that exact label value gets the chart version placeholder. Every
    other whole-token occurrence of the appVersion (the app.kubernetes.io/version labels and the default image tags)
    gets the appVersion placeholder. Anything that does not match these is compared as it is, so a render that uses a
    wrong tag or a wrong port still fails.
    """
    if isinstance(node, dict):
        normalized = {}
        for key, value in node.items():
            if key == "helm.sh/chart" and value == f"{chart_name}-{chart_version}":
                value = f"{chart_name}-{CHART_VERSION_PLACEHOLDER}"
            normalized[key] = normalize(value, chart_name, chart_version, app_version)
        return normalized
    if isinstance(node, list):
        return [normalize(item, chart_name, chart_version, app_version) for item in node]
    if isinstance(node, str):
        return re.sub(r"(?<![0-9A-Za-z.])" + re.escape(app_version) + r"(?![0-9A-Za-z.])", APP_VERSION_PLACEHOLDER, node)
    return node


def render(args):
    """Runs helm template with the given arguments and returns the canonical, version-normalized manifests."""
    command = [HELM, "template"] + args
    result = subprocess.run(command, capture_output=True, text=True, check=False)
    if result.returncode != 0:
        raise AssertionError(f"helm template failed with exit code {result.returncode}: {result.stderr}")
    chart_name, chart_version, app_version = chart_metadata()
    manifests = [doc for doc in yaml.safe_load_all(result.stdout) if doc]
    return canonical([normalize(doc, chart_name, chart_version, app_version) for doc in manifests])


def load_golden(name):
    with open(os.path.join(GOLDEN_DIR, name), encoding="utf-8") as handle:
        return list(yaml.safe_load_all(handle))


class GoldenRenderTest(unittest.TestCase):

    def test_all_in_one_defaults_match_the_golden(self):
        rendered = render(["ingot", CHART_DIR, "--namespace", "reposilite-staging"])
        self.assertEqual(
            load_golden("allinone.yaml"), rendered,
            "the all-in-one defaults changed; regenerate the golden only when the change is intended",
        )

    def test_explicit_all_in_one_mode_matches_the_golden(self):
        rendered = render(["ingot", CHART_DIR, "--namespace", "reposilite-staging", "--set", "mode=allInOne"])
        self.assertEqual(
            load_golden("allinone.yaml"), rendered,
            "the explicit allInOne mode differs from the all-in-one defaults; regenerate the golden only when intended",
        )

    def test_split_mode_defaults_match_the_golden(self):
        rendered = render(["ingot", CHART_DIR, "--namespace", "reposilite-staging", "--set", "mode=split"])
        self.assertEqual(
            load_golden("split.yaml"), rendered,
            "the split defaults changed; regenerate the golden only when the change is intended",
        )

    def test_staging_migration_render_matches_the_golden(self):
        rendered = render([
            "reposilite", CHART_DIR, "--namespace", "reposilite-staging",
            "-f", STAGING_VALUES, "--set", "persistence.enabled=true",
        ] + MIGRATION_OVERRIDES)
        self.assertEqual(
            load_golden("staging-migration.yaml"), rendered,
            "the staging migration render changed; regenerate the golden only when the change is intended",
        )


if __name__ == "__main__":
    unittest.main()
