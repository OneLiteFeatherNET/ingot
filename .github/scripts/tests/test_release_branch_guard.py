"""Tests for .github/scripts/release_branch_guard.py and the release branch guard job in ci.yml.

The guard refuses a pull request that merges a release branch into main. The decision is a pure function of the base
and head branch names, so it also covers a pull request from a fork whose branch is called release/...: GitHub reports
the fork's branch name as the head ref. Each test builds its own inputs. No network, no clock, no files, except the
reading of ci.yml in the workflow test, which only reads.

Run from the repository root:

    python3 -m unittest discover -s .github/scripts/tests -t .github/scripts/tests -v
"""

import importlib.util
import os
import unittest

import yaml

TESTS_DIR = os.path.dirname(os.path.abspath(__file__))
SCRIPTS_DIR = os.path.dirname(TESTS_DIR)
CI_WORKFLOW = os.path.join(os.path.dirname(SCRIPTS_DIR), "workflows", "ci.yml")

spec = importlib.util.spec_from_file_location(
    "release_branch_guard", os.path.join(SCRIPTS_DIR, "release_branch_guard.py")
)
release_branch_guard = importlib.util.module_from_spec(spec)
spec.loader.exec_module(release_branch_guard)


class RefusalTest(unittest.TestCase):

    def test_release_branch_into_main_is_refused(self):
        self.assertIsNotNone(release_branch_guard.refusal("main", "release/1.1.x"), "a release branch never goes to main")

    def test_refusal_message_names_both_branches(self):
        message = release_branch_guard.refusal("main", "release/1.1.x")
        self.assertIn("release/1.1.x", message, "the message names the release branch")
        self.assertIn("main", message, "the message names main")

    def test_release_branch_from_a_fork_into_main_is_refused(self):
        # GitHub reports the head ref of a fork pull request as the fork's branch name, so the rule matches the name only.
        self.assertIsNotNone(release_branch_guard.refusal("main", "release/2.0.x"), "the fork branch name is what counts")

    def test_release_branch_into_release_branch_is_allowed(self):
        self.assertIsNone(release_branch_guard.refusal("release/1.1.x", "release/1.1.x"), "a change on the line itself")

    def test_feature_branch_into_main_is_allowed(self):
        self.assertIsNone(release_branch_guard.refusal("main", "feat/search-index"), "an ordinary change to main")

    def test_main_into_release_branch_is_allowed(self):
        self.assertIsNone(release_branch_guard.refusal("release/1.1.x", "main"), "a fix goes from main to the line")

    def test_branch_named_like_a_release_without_the_slash_is_allowed(self):
        self.assertIsNone(release_branch_guard.refusal("main", "releases-notes"), "only release/ is a release branch")

    def test_bare_release_prefix_is_allowed(self):
        self.assertIsNone(release_branch_guard.refusal("main", "release/"), "a branch needs a name after release/")


class WorkflowWiringTest(unittest.TestCase):

    def setUp(self):
        with open(CI_WORKFLOW, encoding="utf-8") as handle:
            self.workflow = yaml.safe_load(handle)
        self.jobs = self.workflow["jobs"]

    def test_guard_job_runs_on_pull_requests_with_read_only_contents(self):
        job = self.jobs["release-branch-guard"]
        self.assertIn("pull_request", str(job.get("if", "")), "the guard only checks pull requests")
        self.assertEqual({"contents": "read"}, job["permissions"], "the guard needs no more than read access")

    def test_light_checks_waits_for_the_guard_job(self):
        needs = self.jobs["light-checks"]["needs"]
        self.assertIn("release-branch-guard", needs, "a refused pull request turns the required check red")


if __name__ == "__main__":
    unittest.main()
