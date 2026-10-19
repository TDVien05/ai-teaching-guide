# Deploy frontend to Vercel and backend to Railway

## Vercel

Create a Vercel project from this GitHub repository and set **Root Directory** to `frontend`.
Use the Vite defaults (`npm run build`, output `dist`). Set the project environment variable
`RAILWAY_BACKEND_ORIGIN` to the Railway backend's public origin, for example
`https://<backend-domain>.up.railway.app` (no trailing slash). `frontend/vercel.mjs` proxies `/api/*`
to that origin and sends other paths to the SPA entry point. This keeps browser requests same-origin,
so the existing session and CSRF cookies continue to work.

## Railway

Create a Railway project from the same GitHub repository and add a PostgreSQL service based on the
Railway marketplace **pgvector** template. The built-in vanilla PostgreSQL template does not bundle
extensions; this app's migration requires both `vector` and `unaccent`.

Create a backend service from the repo with **Root Directory** `/backend`; Railway will detect
`backend/Dockerfile`. Attach a persistent volume at `/app/uploads` so uploaded originals survive
deployments. Set the following service variables, using Railway's variable references for the
PostgreSQL service:

```text
DATABASE_URL=jdbc:postgresql://${{Postgres.PGHOST}}:${{Postgres.PGPORT}}/${{Postgres.PGDATABASE}}
DATABASE_USERNAME=${{Postgres.PGUSER}}
DATABASE_PASSWORD=${{Postgres.PGPASSWORD}}
SESSION_COOKIE_SECURE=true
UPLOAD_DIR=/app/uploads
OPENROUTER_API_KEY=<secret>
OPENROUTER_MODEL=<provider/model-slug>
LLM_PROVIDER_DATA_COLLECTION=deny
```

Railway supplies `PORT`; Spring now listens on that port. Configure the Railway healthcheck path as
`/actuator/health/readiness`, then generate a public domain for the backend. Copy its origin into
Vercel's `RAILWAY_BACKEND_ORIGIN` and redeploy the frontend.

The GitHub repository must be private unless the owner explicitly wants the source public. Never add
`.env` or provider/database credentials to Git; `.env` is excluded by `.gitignore`.
