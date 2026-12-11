# Backend integration — v0.2 (configuration scaffold)
This Android-first CRM may use Next.js for a separate staff web console and API.
The repository does not yet contain a web or Android application. No dependencies or live credentials are committed by this change.
## Local setup
1. Use Node 22.12+ (compatible LTS), then run bash scripts/install-backend-deps.sh. Review resolved versions, commit the lockfile and run npm ci in CI.
2. Copy .env.example to .env.local. Use the exact target project's Connect dashboard for host, database user and pooler parameters. Never commit credentials or use the postgres admin role as the end-user runtime role. Require TLS and configure certificate verification in production.
3. After access approval, npm run db:validate. For read-only introspection use npm run db:introspect (prints schema; do not publish the output). Use an authorized read-only DB role. Review application models before adding them to prisma/schema.prisma and running npm run db:generate.
4. Never run db push, migrate dev, or migrate deploy on the target before baseline review and staging approval. SQL migrations are canonical for Supabase RLS, grants, triggers and constraints. Do not use competing migration histories.
## SDK boundaries
- @supabase/ssr: cookie-based web auth; create browser and request-scoped server clients after Next.js app scaffold exists. Verify identity with getClaims or getUser; use the user token for RLS. Implement session refresh with the framework-supported proxy/middleware.
- @supabase/server: stateless Bearer JWT APIs for Android and integrations. Verify each request and use user-scoped context, not admin context for normal CRUD.
- Prisma v7: CLI uses DIRECT_URL in prisma.config.ts. Runtime adapter @prisma/adapter-pg uses DATABASE_URL; ensure transaction-mode pooler compatibility, no named prepared statements, and least-privilege roles. Direct SQL does not automatically inherit Supabase JWT/RLS context. Keep it for separately authorized trusted services only.
- Publishable keys can be used in clients; secret keys, DB passwords and migration URLs must stay server-side. Never use a secret key in Android or NEXT_PUBLIC_ variables.
- Install shadcn Supabase blocks only after a compatible Next.js application and shadcn setup exist; inspect generated changes before committing.
- Optional agent skills: npx skills add supabase/agent-skills and npx skills add supabase/server (review upstream first).
## Verification gates
Dependency installation, lockfile, schema validation, actual DB access, RLS/JWT tests, application build and production release are not verified by this scaffold.
References: https://www.prisma.io/docs/orm/v7/reference/prisma-config-reference ; https://supabase.com/docs/guides/auth/server-side ; https://supabase.com/docs/reference/server
