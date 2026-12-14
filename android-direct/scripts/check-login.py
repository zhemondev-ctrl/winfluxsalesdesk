"""Smoke-test accessibility semantics on a fresh CI emulator without credentials."""

import os
import re
import subprocess
import time
import xml.etree.ElementTree as ET

PACKAGE = "space.trendflux.winflux.agent.debug"


def adb(*args):
    return subprocess.check_output(
        [
            os.environ["ANDROID_HOME"] + "/platform-tools/adb",
            "-s",
            "emulator-5554",
            *args,
        ],
        timeout=25,
    )


def screen(label):
    for _ in range(12):
        time.sleep(1)
        try:
            adb("shell", "uiautomator", "dump", "/data/local/tmp/winflux.xml")
            tree = ET.fromstring(adb("exec-out", "cat", "/data/local/tmp/winflux.xml"))
        except (ET.ParseError, subprocess.CalledProcessError):
            continue
        nodes = [n for n in tree.iter("node") if n.get("package") == PACKAGE]
        if any(n.get("text") == label for n in nodes):
            return nodes
    raise RuntimeError("Missing login control: " + label)


if __name__ == "__main__":
    if os.getenv("RUNNER_ENVIRONMENT") != "github-hosted":
        raise RuntimeError("Requires the synthetic CI emulator")
    toggle = next(n for n in screen("English") if n.get("text") == "English")
    x1, y1, x2, y2 = map(int, re.findall(r"\d+", toggle.get("bounds")))
    adb("shell", "input", "tap", str((x1 + x2) // 2), str((y1 + y2) // 2))
    nodes = screen("Sign in")
    fields = [n for n in nodes if n.get("class") == "android.widget.EditText"]
    if len(fields) != 2 or fields[1].get("password") != "true":
        raise RuntimeError("Expected employee ID and protected password controls")
    if not any(
        n.get("enabled") == "false"
        and any(child.get("text") == "Sign in" for child in n.iter("node"))
        for n in nodes
    ):
        raise RuntimeError("Empty credentials must not allow sign-in")
    adb("shell", "am", "force-stop", PACKAGE)
    adb(
        "shell",
        "am",
        "start",
        "-W",
        "-n",
        PACKAGE + "/space.trendflux.winflux.agent.MainActivity",
    )
    screen("English")
    print(
        "PASS: Bengali default, English switch, password masking, disabled empty sign-in, relaunch"
    )
