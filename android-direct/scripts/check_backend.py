#!/usr/bin/env python3
"""Verify the authorized native backend without network or database credentials."""
from pathlib import Path
import re
import sys
import tomllib
import unittest

AUTHORIZED = "mrenouavnsftksxoljvq"
ROOT = Path(__file__).resolve().parents[2]
CONFIG = ROOT / "android-direct/app/src/main/java/space/trendflux/winflux/agent/Config.kt"

def verify(config: str, project_id: str) -> None:
    urls = re.findall(r'^\s*const\s+val\s+DATA_URL\s*=\s*"([^"]+)"\s*$', config, re.M)
    if urls != [f"https://{AUTHORIZED}.supabase.co"] or project_id != AUTHORIZED:
        raise ValueError("WinFlux backend project mismatch")

class BoundaryTests(unittest.TestCase):
    def test_expected(self):
        verify(f'const val DATA_URL = "https://{AUTHORIZED}.supabase.co"', AUTHORIZED)

    def test_wrong_endpoint(self):
        with self.assertRaises(ValueError):
            verify('const val DATA_URL = "https://other.supabase.co"', AUTHORIZED)

    def test_wrong_project(self):
        with self.assertRaises(ValueError):
            verify(f'const val DATA_URL = "https://{AUTHORIZED}.supabase.co"', "other")

    def test_missing_or_duplicate(self):
        with self.assertRaises(ValueError):
            verify("", AUTHORIZED)
        with self.assertRaises(ValueError):
            verify(f'const val DATA_URL = "https://{AUTHORIZED}.supabase.co"\n' * 2, AUTHORIZED)

if __name__ == "__main__":
    if not unittest.TextTestRunner().run(unittest.defaultTestLoader.loadTestsFromTestCase(BoundaryTests)).wasSuccessful():
        sys.exit(1)
    try:
        with (ROOT / "supabase/config.toml").open("rb") as file:
            project_id = tomllib.load(file).get("project_id", "")
        verify(CONFIG.read_text(encoding="utf-8"), project_id)
    except (OSError, ValueError) as error:
        print(f"Backend guard failed: {type(error).__name__}", file=sys.stderr)
        sys.exit(1)
    print("WinFlux backend project boundary verified.")
