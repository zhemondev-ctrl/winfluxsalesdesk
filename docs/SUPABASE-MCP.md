# Supabase MCP setup
Run the local script with the authorized target project ref:
```bash
bash scripts/configure-supabase-mcp.sh PROJECT_REF
codex mcp login supabase
codex mcp list
```
Inside Codex, use /mcp. Select the correct account during OAuth. The read-only configuration is intentional for initial audit. Confirm the project identity before running catalog queries from the skill's references/audit.sql. Do not store tokens, passwords or service-role keys in the repository. Enable write-capable development tooling only in an authorized isolated environment after review. Optional: npx skills add supabase/agent-skills.
