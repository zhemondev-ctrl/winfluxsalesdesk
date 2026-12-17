"""Test the production workflow guards against synthetic GitHub responses only."""

import contextlib
import io
import json
import os
import runpy
import subprocess
import tempfile
import textwrap
from pathlib import Path
from unittest.mock import patch

workflow = (
    Path(__file__).resolve().parents[2] / ".github/workflows/company-release.yml"
).read_text()
s = textwrap.dedent(
    workflow.split("  VERIFY_RELEASE: |\n", 1)[1].split("\njobs:", 1)[0]
)
assert "  build:\n    needs: preflight" in workflow
assert "    environment: production" in workflow.split("\n  release:", 1)[1]
assert workflow.count('python3 -I -c "$VERIFY_RELEASE"') == 3
assert workflow.index("Require production approval") < workflow.index(
    "secrets.WINFLUX_KEYSTORE_BASE64"
)
assert workflow.index("Recheck repository visibility") < workflow.index(
    "uses: actions/upload-artifact"
)
verified = []
sha = "1" * 40


def check(case, expected=False):
    env = {
        "GITHUB_JOB": "release",
        "GITHUB_REPOSITORY": "org/test",
        "GITHUB_REF": "refs/heads/main",
        "GITHUB_SHA": sha,
        "EVIDENCE": "https://test.invalid/review",
        "GITHUB_RUN_ID": "301",
    }
    rule = {
        "type": "required_reviewers",
        "prevent_self_review": True,
        "reviewers": [{"type": "Team"}],
    }
    run = {
        "head_sha": sha,
        "head_branch": "main",
        "event": "workflow_dispatch",
        "actor": {"id": 12},
    }
    native = {
        "id": 302,
        "head_sha": sha,
        "head_branch": "main",
        "event": "push",
        "status": "completed",
        "conclusion": "success",
    }
    smoke = {
        "name": "Test clean install and sign-in screen on Android 15",
        "conclusion": "success",
    }
    approval = {"state": "approved", "user": {"id": 23}, "environments": [{"id": 29}]}
    data = {
        "": {"visibility": "private"},
        "/git/ref/heads/main": {"object": {"sha": sha}},
        "/environments/production": {
            "id": 29,
            "name": "production",
            "protection_rules": [rule],
        },
        "/actions/runs/301": run,
        "/actions/runs/301/approvals": [approval],
        "/actions/runs/302/jobs": {"jobs": [{"steps": [smoke]}]},
        "/actions/workflows/android-native.yml/runs": {"workflow_runs": [native]},
    }
    if case == "preflight":
        env["GITHUB_JOB"] = "preflight"
        del data["/actions/runs/301/approvals"]
    if case == "public":
        data[""]["visibility"] = "public"
    if case == "internal":
        data[""]["visibility"] = "internal"
    if case == "nonmain":
        env["GITHUB_REF"] = "refs/heads/ci"
    if case == "changed_head":
        data["/git/ref/heads/main"]["object"]["sha"] = "2" * 40
    if case == "missing_env":
        del data["/environments/production"]
    if case == "unknown_rule":
        rule["type"] = "wait_timer"
    if case == "no_reviewers":
        rule["reviewers"] = []
    if case == "self_review":
        rule["prevent_self_review"] = False
    if case == "missing_flag":
        del rule["prevent_self_review"]
    if case == "bad_evidence":
        env["EVIDENCE"] = "http://example.org/insecure"
    if case == "expired_evidence":
        env["EVIDENCE"] = "https://example.org/review?token=unapproved"
    if case == "missing_native":
        data["/actions/workflows/android-native.yml/runs"]["workflow_runs"] = []
    if case == "different_sha":
        native["head_sha"] = "2" * 40
    if case == "pr_native":
        native["event"] = "pull_request"
    if case == "failure_native":
        native["conclusion"] = "failure"
    if case == "skipped_smoke":
        smoke["conclusion"] = "skipped"
    if case == "missing_smoke":
        smoke["name"] = "Other"
    if case == "wrong_release_sha":
        run["head_sha"] = "2" * 40
    if case == "wrong_release_branch":
        run["head_branch"] = "ci"
    if case == "no_approvals":
        data["/actions/runs/301/approvals"] = []
    if case == "self_approval":
        approval["user"]["id"] = 12
    if case == "approval_for_other_environment":
        approval["environments"][0]["id"] = 99
    if case == "rejected":
        approval["state"] = "rejected"
    if case == "manual_native":
        native["event"] = "workflow_dispatch"

    def get(cmd):
        assert (
            cmd[:2] == ["gh", "api"]
            and len(cmd) == 3
            and cmd[2].startswith("repos/org/test")
        )
        path = cmd[2].removeprefix("repos/org/test").split("?")[0]
        if path not in data:
            raise subprocess.CalledProcessError(1, cmd)
        return json.dumps(data[path]).encode()

    with (
        patch.dict(os.environ, env, clear=True),
        patch.object(subprocess, "check_output", side_effect=get),
        contextlib.redirect_stdout(io.StringIO()),
    ):
        try:
            with tempfile.TemporaryDirectory() as temp:
                guard = Path(temp) / "guard.py"
                guard.write_text(s)
                runpy.run_path(str(guard))
            result = True
        except (SystemExit, subprocess.CalledProcessError):
            result = False
    assert result is expected, (case, result)
    verified.append(case)


for case in ["preflight", "approved_team", "manual_native"]:
    check(case, True)
for case in [
    "public",
    "internal",
    "nonmain",
    "changed_head",
    "missing_env",
    "unknown_rule",
    "no_reviewers",
    "self_review",
    "missing_flag",
    "bad_evidence",
    "expired_evidence",
    "missing_native",
    "different_sha",
    "pr_native",
    "failure_native",
    "skipped_smoke",
    "missing_smoke",
    "wrong_release_sha",
    "wrong_release_branch",
    "no_approvals",
    "self_approval",
    "approval_for_other_environment",
    "rejected",
]:
    check(case)
print("PASS", len(verified), "local mocked metadata and review cases")
