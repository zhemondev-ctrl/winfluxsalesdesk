#!/usr/bin/env bash
set -euo pipefail
if ! command -v codex >/dev/null 2>&1; then
  printf '%s\n' 'Codex CLI is required. Install from official documentation.' >&2
  exit 1
fi
ref="${1:-}"
if [[ ! "$ref" =~ ^[a-z0-9]{20}$ ]]; then
  printf '%s\n' 'Usage: bash scripts/configure-supabase-mcp.sh PROJECT_REF' >&2
  exit 2
fi
# Audit first: scoped project, read-only and minimal features.
codex mcp add supabase --url "https://mcp.supabase.com/mcp?project_ref=${ref}&read_only=true&features=docs%2Caccount%2Cdatabase%2Cdebugging"
printf '%s\n' 'Complete OAuth: codex mcp login supabase' 'Verify: codex mcp list; inside Codex: /mcp'
