#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
npm install --save-exact @prisma/client@7 @prisma/adapter-pg@7 pg dotenv @supabase/supabase-js @supabase/ssr @supabase/server
npm install --save-dev --save-exact prisma@7 typescript @types/node @types/pg
printf '%s\n' 'Review package.json and package-lock.json; confirm Prisma client/CLI/adapter versions agree.' 'Copy .env.example to .env.local and configure authorized credentials locally.' 'Do not apply migrations until the database audit and staging approval are complete.'
