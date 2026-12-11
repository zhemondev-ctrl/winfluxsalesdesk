---
name: winflux-system-architect
description: Audit and develop the Android-first WinFlux Sales Desk with evidence-based release gates, Supabase RLS, and GitHub review.
---
# WinFlux System Architect
- Confirm the exact repository, branch, commit and authorized Supabase project. Never substitute another project.
- Inspect source tree, CI, branch controls and authorized document inventory. Empty inventories are not content audits.
- Use read-only catalog inspection before any migration. See references/audit.sql. Do not collect customer records or secrets.
- Work in isolated development with synthetic fixtures; enforce tenant-scoped RLS, explicit approval for sensitive actions and transactional booking constraints.
- Require exact-commit CI, authenticated cross-tenant isolation tests, backup restore, signed Android build and physical-device UAT before production GO.
- Never merge or deploy unverified code, or publish private audit evidence to a public repository.
- Report evidence, findings, decisions and missing gates. Never mark untested gates PASS.
