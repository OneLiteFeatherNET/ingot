#!/usr/bin/env python3
"""Refuses a pull request that merges a release branch into main.

A change reaches main first and is cherry-picked to a release branch, never the other way round
(openspec/changes/add-release-branches-and-backports/specs/backports/spec.md). A pull request opened with the wrong base,
or a backport that was pushed as a branch, would otherwise carry a release line's history into main and bypass the
release process.

The decision takes only the base and head branch names. GitHub reports the head ref of a pull request from a fork as the
fork's branch name, so the rule covers a fork as well. The command line reads BASE_REF and HEAD_REF from the environment,
prints the refusal as a workflow error and exits 1 when the pull request is refused. It uses the standard library only.
"""

import os
import re
import sys
from typing import Optional

RELEASE_BRANCH_PATTERN = re.compile(r"^release/.+$")


def refusal(base_ref: str, head_ref: str) -> Optional[str]:
    """Returns the message that refuses the pull request, or None when it may be merged."""
    if base_ref != "main" or not RELEASE_BRANCH_PATTERN.match(head_ref or ""):
        return None
    return (
        f"A pull request from {head_ref} into {base_ref} is refused: a release branch is never merged into main. "
        "Backports go from main to the release branch. Open the pull request against the release branch, or "
        "cherry-pick the change from main."
    )


if __name__ == "__main__":
    message = refusal(os.environ.get("BASE_REF", ""), os.environ.get("HEAD_REF", ""))
    if message is not None:
        print(f"::error::{message}")
        sys.exit(1)
    print("The head branch may be merged into the base branch.")
