# Deploy frontend to Vercel and backend to Railway

## Vercel

Create a Vercel project from this GitHub repository and set **Root Directory** to `frontend`.
`frontend/vercel.json` configures the Vite build, serves the SPA entry point for client-side routes,
and proxies `/api/*` to the Railway backend. This keeps browser requests same-origin, so the existing
session and CSRF cookies continue to work. If the Railway domain changes, update the API rewrite
destination in `frontend/vercel.json` and redeploy.

## Railway

Create a Railway project from the same GitHub repository and add a PostgreSQL service based on the
Railway marketplace **pgvector** template. The built-in vanilla PostgreSQL template does not bundle
extensions; this app's migration requires both `vector` and `unaccent`.

Create a backend service from the repo with **Root Directory** `/backend`; Railway will detect
`backend/Dockerfile`. Attach a persistent volume at `/app/uploads` so uploaded originals survive
deployments. Railway mounts volumes owned by `root`. The container entrypoint therefore starts as `root`, gives the
upload directory to the `app` user and then runs Java as `app`; `RAILWAY_RUN_UID` is not needed. If uploads fail with
`STORAGE_UNAVAILABLE`, look for `File storage failed:` in the backend log (`AccessDeniedException` means the directory
is not writable) and check the volume's mount path and free space. Set the following service variables, using Railway's
variable references for the `pgvector` service:

```text
DATABASE_URL=jdbc:postgresql://${{pgvector.PGHOST_PRIVATE}}:5432/${{pgvector.PGDATABASE}}
DATABASE_USERNAME=${{pgvector.PGUSER}}
DATABASE_PASSWORD=${{pgvector.POSTGRES_PASSWORD}}
SESSION_COOKIE_SECURE=true
UPLOAD_DIR=/app/uploads
OPENROUTER_API_KEY=<secret>
OPENROUTER_MODEL=<provider/model-slug>
LLM_PROVIDER_DATA_COLLECTION=deny
```

Railway supplies `PORT`; Spring now listens on that port. Configure the Railway healthcheck path as
`/actuator/health/readiness`, then generate a public domain for the backend. Update the API rewrite
destination in `frontend/vercel.json` to that domain and redeploy the frontend.

The GitHub repository must be private unless the owner explicitly wants the source public. Never add
`.env` or provider/database credentials to Git; `.env` is excluded by `.gitignore`.
