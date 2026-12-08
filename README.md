# AI Study Guide: Literature (Ngữ văn)

A **Literature (Ngữ văn)** study assistant for lower-secondary students (grades 6–9). It covers this one subject only and helps students **do the work themselves** with step-by-step roadmaps, guiding questions and progressive hints, and **never gives away the answer or writes the essay for them**. The full specification is in [PROJECT.md](PROJECT.md). The product UI and AI replies are in Vietnamese.

> **Current status: Phase 1 is done, plus the document ingest part of Phase 2.** The stack runs with a single Docker Compose command. Available: accounts, assignments (typed **or uploaded as image/PDF**), reading scanned PDFs and describing figures with a vision model, **ingest into PostgreSQL + pgvector**, hybrid search, prompt confirmation, progress, statistics, and the full Vietnamese UI. **Roadmap generation and per-step chat are not implemented yet**; see [Implementation status](#implementation-status).
>
> This repo is **not ready for real students**. Running under Compose does not mean it is production-ready or compliant with children's data regulations; see [Children's data and security](#childrens-data-and-security).

## Contents

- [Requirements](#requirements)
- [Quick start](#quick-start)
- [Configuring OpenRouter and embeddings](#configuring-openrouter-and-embeddings)
- [Image/PDF upload and search](#imagepdf-upload-and-search)
- [Environment variables](#environment-variables)
- [Common commands](#common-commands)
- [Testing](#testing)
- [Troubleshooting](#troubleshooting)
- [Repository layout](#repository-layout)
- [Implementation status](#implementation-status)
- [Children's data and security](#childrens-data-and-security)
- [Other documents](#other-documents)

## Requirements

You only need:

- **Git**
- **Docker Engine or Docker Desktop** with **Docker Compose v2** (`docker compose version`)

There is no need to install Java, Maven, Node.js or PostgreSQL on the host: building, migrating and running all happen in containers. The first build downloads images and dependencies, so it takes a few minutes.

## Quick start

```bash
git clone <repository-url>
cd ai-study-guide
cp .env.example .env
# (Optional) set OPENROUTER_API_KEY, OPENROUTER_MODEL, EMBEDDING_MODEL in .env
docker compose up --build -d
docker compose ps                                   # all 3 services must be "healthy"
curl -f http://localhost:8080/
curl -f http://localhost:8080/api/v1/system/status
# {"status":"ok","llmConfigured":false,"embeddingConfigured":false,"language":"vi-VN"}
```

Open **http://localhost:8080** → *Tạo tài khoản* (create an account) → *Thêm bài tập* (add an assignment).

| Service    | Image / build                     | Port                    | Notes |
|------------|-----------------------------------|-------------------------|---------|
| `frontend` | `frontend/Dockerfile` (Nginx)     | `8080` on host → `80`   | SPA + proxies `/api/` to the backend |
| `backend`  | `backend/Dockerfile` (JRE 25)     | not published           | Spring Boot, runs Flyway on startup; uploads go to the `uploads_data` volume |
| `db`       | `pgvector/pgvector:0.8.7-pg17`    | not published           | PostgreSQL 17 + pgvector + unaccent; data in the `postgres_data` volume |

**No key is needed to start.** Without keys, every non-AI feature works: text-based PDFs are still read, ingested and searchable by keyword. Features that need AI (reading images, generating roadmaps) return an error in Vietnamese instead of producing fake content.

## Configuring OpenRouter and embeddings

The system uses **two fixed models**, both read from `.env`; the client can never choose a model:

| Role | Variable | Used for | Requirements |
|---|---|---|---|
| Main model (chat + vision) | `OPENROUTER_MODEL` | Reading images/scanned PDFs, describing figures; later, generating roadmaps and guidance | Writes good Vietnamese; **has vision (image input)** if images must be read |
| Embedding model | `EMBEDDING_MODEL` | Turning assignment/file content into vectors for semantic search | Supports Vietnamese; dimensions ≤ 2000 to get an HNSW index |

1. Create a key at <https://openrouter.ai/keys> and add credit if the model requires it.
2. Pick the main model at <https://openrouter.ai/models>. The backend checks whether the model accepts images (`architecture.input_modalities`); without vision, image pages are marked "cần em gõ lại" (please type it yourself).
3. Pick an embedding model: list them with `curl https://openrouter.ai/api/v1/embeddings/models` (e.g. `openai/text-embedding-3-small`, 1536 dimensions).
4. Fill in `.env`:

   ```dotenv
   OPENROUTER_API_KEY=<your key>
   OPENROUTER_MODEL=<provider>/<model-with-vision>
   EMBEDDING_MODEL=<provider>/<embedding-model>
   # EMBEDDING_API_KEY / EMBEDDING_BASE_URL: leave empty to reuse OpenRouter
   # EMBEDDING_DIMENSIONS=0: use the model's default dimensions
   ```

5. Apply: `docker compose up -d backend`. Check that `curl http://localhost:8080/api/v1/system/status` returns `"llmConfigured":true,"embeddingConfigured":true`.

If you enable embeddings later, or switch to another embedding model, the backend **backfills embeddings** for all existing content in the background (the job runs every minute). No extra command is needed.

By default every request includes `provider.data_collection = "deny"` (`LLM_PROVIDER_DATA_COLLECTION`): OpenRouter only routes to providers that **do not store or train on** the data. Some models have no provider that meets this and will fail. In that case, choose another model rather than relaxing the policy.

Keys are only passed to the **backend** container: they are not in the frontend, responses or logs.

> Roadmap generation and per-step chat still return `503 LLM_NOT_IMPLEMENTED` even with a key, because that part has not been written.

## Image/PDF upload and search

Processing flow (details in [docs/architecture.md](docs/architecture.md#attachment-ingest)):

1. **Add assignment → Upload image or PDF** (JPG/PNG/WEBP/PDF, at most 5 files × 10 MB, PDF ≤ 10 pages).
2. The backend checks the real file type by magic bytes, blocks PDFs with JavaScript, Launch or embedded files (even inside compressed object streams), blocks oversized images, then saves the file to a private volume. The response is an immediate `202`; reading happens in the background.
3. Each PDF page is classified:
   - **text** → use the text layer, no AI call;
   - **scanned page / photo** → render to an image; the vision model **transcribes the assignment** and describes figures;
   - **text + drawings/diagrams/tables** (embedded images ≥ 4% of the page, or many vector paths) → keep the text layer; the vision model **only describes the figures** (labels, measurements, data) and does not solve the problem;
   - **blank page** → skipped.
4. Page content is stored in `attachment_pages` and chunked into `content_chunks`: **full-text indexed immediately**, with embeddings (pgvector) created in the background.
5. The *Kiểm tra lại đề bài* (review the assignment) screen updates itself when reading finishes. The student corrects text and figure descriptions if needed, then confirms. Without AI, or if the image is too blurry → it reports "please type it yourself" and **never invents content**.
6. The **Tìm trong bài tập của em** (search my assignments) box on the Dashboard searches confirmed prompts, file content and figure descriptions. Queries typed without diacritics also match. With embeddings it also searches by meaning (hybrid, merged with Reciprocal Rank Fusion).

Original image/PDF files are deleted automatically after `UPLOAD_RETENTION_DAYS` (default 7). Extracted content, chunks and vectors follow the assignment's lifecycle and are deleted with the assignment or account.

## Teacher workspace and classes

Set `TEACHER_SEED_USERNAME` and `TEACHER_SEED_PASSWORD` (6 to 72 characters) in `.env`, then run `docker compose up -d`. The account is created at startup if it does not exist; changing the password in `.env` later does not reset it. Signing in with it opens `/teacher`, where the teacher creates classes (name and join password) and sees each class's join code and member list. Students join under **Lớp học của em** with the code and the password. A teacher sees only members' display names and join dates, and can remove a member, change the class password or delete the class. Students can leave a class.

From a class's **Bài tập** page the teacher hands out work (typed, or read from `.txt`, Word, PDF or image files), with an optional deadline, and reads submissions. Students answer under **Bài tập lớp giao**. The marking matrix upload and the AI auto-grading switch are **interface only**: nothing is sent or graded.

## Admin workspace

Set `ADMIN_SEED_USERNAME` and `ADMIN_SEED_PASSWORD` (6 to 72 characters) in `.env`, then run `docker compose up -d`. The account is created at startup if it does not exist. Signing in with it opens `/admin`, where admins upload, list and delete PDF documents. Students cannot see or open this workspace.

- Each upload is processed in the background as listed tasks (receive, check type, safety scan, read PDF, store). The workspace shows `done/total` and the state of every task. The backend logs each task with the document id and duration: `docker compose logs -f backend | grep "Library upload"`.
- After a file is stored (same safety checks as student uploads), it is built into the **knowledge graph** in a second queue: the AI reads every page (`OPENROUTER_MODEL`, vision), extracts lessons, texts and exercises, and the checked result is written to Neo4j. That is 8 tasks in total, with page progress. Students cannot open or download documents; tutor chat uses graph entries as model input (see **Tutor chat context** below). Documents have no retention period.
- **Every page is a paid AI call** and its image is sent to the provider (`data_collection` follows `LLM_PROVIDER_DATA_COLLECTION`). In one six-page test this took about 6 s and $0.0004 per page, including extraction. Only upload material you may process this way.
- Page transcriptions are saved, so **Thử lại** after a failure only reads the missing pages, and jobs interrupted by a restart resume by themselves. Documents uploaded before this feature are not ingested until you press **Đưa vào đồ thị tri thức**.
- The graph needs lesson headings like “Bài 1” with exercises (the layout of a Literature workbook). Answer guides (`Hướng dẫn làm bài tập`) are excluded. Extraction only keeps items verified against the page text, but **transcriptions can contain mistakes** (one test misread a diacritic in a text title), so check results.
- Browse the graph at <http://localhost:7474> (user `neo4j`, password `NEO4J_PASSWORD`). Example: `MATCH (a)-[r]->(b) RETURN a, r, b LIMIT 300`. Logs: `docker compose logs -f backend | grep "Knowledge graph"`.
- An existing account is never changed: editing the password in `.env` does not reset it, and a student account with the same username is not promoted.
- A lecturer workspace is planned but not implemented.

## Tutor chat context

Before step chat and free chat call the model, the backend looks up material about the message and sends it as a `<tham_khao>` data block:

- the student's own passages (`content_chunks`): the files of that assignment in step chat, all of the student's assignments in free chat. File passages are the text read **before** the student confirmed the prompt;
- matching knowledge graph entries from any grade. Matching uses text titles, the wording of exercise questions and references such as “bài 1 câu 2”.

If several items fit equally well, the tutor is told to ask which one the student means. Without Neo4j or embeddings, chat still works. The matching thresholds are heuristics that have not been tuned on real data, and whether a real model follows the rules has not been measured. Logs show only counts: `docker compose logs -f backend | grep -E "Chat passages|Knowledge graph lookup"`.

## Environment variables

All have defaults in [`.env.example`](.env.example) and [`compose.yaml`](compose.yaml).

| Variable | Default | Meaning |
|---|---|---|
| `OPENROUTER_API_KEY` | *(empty)* | OpenRouter key. Empty disables vision and AI features. |
| `OPENROUTER_MODEL` | *(empty)* | Fixed main model slug (should have vision). |
| `OPENROUTER_BASE_URL` | `https://openrouter.ai/api/v1` | API endpoint. |
| `LLM_PROVIDER_DATA_COLLECTION` | `deny` | `deny` = only providers that do not store/train on data. |
| `LLM_REQUEST_TIMEOUT_SECONDS` | `45` | Timeout of each LLM/embedding request. |
| `LLM_MAX_OUTPUT_TOKENS` | `1200` | Default output token limit. |
| `LLM_MAX_REQUESTS_PER_USER_PER_DAY` | `30` | AI quota per student per day. **Each page that needs vision counts as one request.** |
| `EMBEDDING_MODEL` | *(empty)* | Embedding model slug. Empty means keyword search only. |
| `EMBEDDING_API_KEY` / `EMBEDDING_BASE_URL` | *(empty)* | Empty reuses OpenRouter. May point to another OpenAI-compatible API. |
| `EMBEDDING_DIMENSIONS` | `0` | `0` = the model's default dimensions; > 0 sends the `dimensions` parameter. |
| `EMBEDDING_MAX_SEARCHES_PER_USER_PER_DAY` | `200` | Semantic searches per day. Above it, search falls back to keywords. |
| `UPLOAD_MAX_FILE_MB` | `10` | Maximum size per file. If raised, also change `client_max_body_size` in [frontend/nginx.conf](frontend/nginx.conf). |
| `UPLOAD_MAX_PDF_PAGES` | `10` | Maximum PDF pages. |
| `UPLOAD_MAX_FILES_PER_ASSIGNMENT` | `5` | Maximum files per assignment. |
| `UPLOAD_RETENTION_DAYS` | `7` | Days to keep original files. |
| `LIBRARY_MAX_FILE_MB` | `50` | Maximum size of an admin document (at most 50). |
| `LIBRARY_MAX_PDF_PAGES` | `300` | Maximum pages of an admin document. |
| `NEO4J_PASSWORD` | `local-dev-only-change-me` | Neo4j password (at least 8 characters), applied when the volume is first created. |
| `NEO4J_URI` | `bolt://neo4j:7687` | Set to empty to turn the knowledge graph off. |
| `KNOWLEDGE_MAX_PAGES` | `150` | Maximum pages of one document sent to the AI. |
| `NEO4J_HTTP_PORT` / `NEO4J_BOLT_PORT` | `7474` / `7687` | Local-only Neo4j ports. |
| `ADMIN_SEED_USERNAME` / `ADMIN_SEED_PASSWORD` | *(empty)* | Admin account to create at startup. Empty creates none. |
| `TEACHER_SEED_USERNAME` / `TEACHER_SEED_PASSWORD` | *(empty)* | Teacher account to create at startup. Empty creates none. |
| `DATABASE_PASSWORD` | `local-dev-only-change-me` | PostgreSQL password (shared by `db` and `backend`). |
| `APP_PORT` | `8080` | Public port on the host. |
| `SESSION_COOKIE_SECURE` | `false` | `true` behind HTTPS. `false` only for `http://localhost`. |
| `APP_DEFAULT_LOCALE` | `vi-VN` | Default language. |

These limits are **suggested defaults** and need tuning through testing and real load.

## Common commands

```bash
docker compose up --build -d      # build and run (or restart; data is kept)
docker compose ps                 # status + health
docker compose logs -f backend    # backend logs
docker compose down               # stop, KEEPING the database and uploads
docker compose down -v            # ⚠️ DELETES ALL local data (database + uploads), not recoverable
```

If you have `make`: `make up`, `make down`, `make logs`, `make smoke`, `make reset` (= `down -v`). `make` is a convenience, not a requirement.

## Testing

| Type | Command | Needs |
|---|---|---|
| Compose stack smoke test | `sh infra/scripts/smoke.sh` | running stack, `curl` |
| Check data survives a restart | follow the instructions the smoke test prints at the end | same as above |
| Backend unit + integration (Testcontainers pgvector/PG17) | `cd backend && ./mvnw verify` | JDK 25 + Docker |
| Frontend typecheck + Vitest | `docker run --rm -v "$PWD/frontend:/app" -v /app/node_modules -w /app node:22-alpine sh -c "npm ci && npm run typecheck && npm test"` | Docker |

The smoke test checks: the `/` page, SPA fallback, `/api/v1/system/status` through Nginx, actuator not public, Vietnamese 401/403 JSON, CSRF, HttpOnly session cookie, register → create assignment → confirm prompt → roadmap returns 503, **upload PDF → per-page ingest → found by a query with diacritics**, spoofed file rejected with 415, image without AI → "please type it yourself", logout. When AI is configured, the smoke test does **not** upload images, to avoid costs.

The vision + embedding flow is tested automatically with a **fake OpenRouter** over real HTTP (`FakeOpenRouter`, tests only). Covered cases: scanned PDF → transcription, PDF with figures → figure description, embeddings → pgvector + HNSW index, hybrid search, `llm_usage`, requests sent with `data_collection=deny` and without student personal data. For real models, see [docs/llm-evaluation.md](docs/llm-evaluation.md).

Last verification (2026-10-19, Docker 29.8 / Compose v5.5): 3 services `healthy`; smoke 27/27; 51 backend tests (22 unit + 29 integration) and 13 frontend tests all passing; PDF rendering in the container (DejaVu font) works. **Not** verified against a real OpenRouter because there was no key.

CI ([.github/workflows/ci.yml](.github/workflows/ci.yml)) runs backend `verify` and frontend tests/build. The Compose smoke test is not part of CI; run `sh infra/scripts/smoke.sh` locally.

## Troubleshooting

| Symptom | Fix |
|---|---|
| `port is already allocated` / port 8080 does not open | Set `APP_PORT=8081` in `.env`, run `docker compose up -d` again, open `http://localhost:8081`. |
| Upgrading from an older version (image `postgres:17-alpine`) → backend fails with `extension "vector" is not available` or a collation warning | The DB image changed to `pgvector/pgvector` (Debian). On a dev machine: `docker compose down -v` (**loses local data**), then `up` again. To keep data: `pg_dump` from the old container, then restore into the new one. |
| `backend` stays `starting`/`unhealthy` | `docker compose logs backend`. Usually the DB is not ready or `DATABASE_PASSWORD` is wrong. |
| Changed `DATABASE_PASSWORD` after the first run → backend cannot connect to the DB | PostgreSQL only sets the password when the volume is initialized. Restore the old password, **or** `docker compose down -v` (loses data). |
| Flyway `checksum mismatch` error | An applied migration was edited. Do not edit old migrations; create a new `V<n>__...sql`. On a dev machine you can reset with `down -v`. |
| A file shows "Cần em gõ lại" with "AI đọc ảnh chưa được cấu hình" (image reading is not configured) | `OPENROUTER_API_KEY`/`OPENROUTER_MODEL` are missing. Set them in `.env`, run `docker compose up -d backend`, then upload again. |
| "Mô hình AI đang dùng không đọc được ảnh" (the model cannot read images) | The chosen model has no vision. Pick a model with `image` input. |
| "Dịch vụ AI tạm thời không dùng được" (AI service unavailable) while reading a file | Wrong key, no credit, or no provider satisfies `data_collection=deny` for that model. See `docker compose logs backend` (logs only record the error type, e.g. `AUTH_ERROR`, `MODEL_UNAVAILABLE`). |
| Search results say keyword search although embeddings are configured | Check `embeddingConfigured` in `/system/status` and wait for the backfill job (≤ 1 minute). Students over `EMBEDDING_MAX_SEARCHES_PER_USER_PER_DAY` are also downgraded to keywords. |
| Log says `Embedding has N dimensions (> 2000)` | The embedding model has too many dimensions for an HNSW index; search still works but scans sequentially. Set `EMBEDDING_DIMENSIONS` (if the model supports it) or pick another model. |
| Upload returns 413 | File > 10 MB (or > 12 MB at Nginx). |
| `CSRF_INVALID` / "Phiên làm việc đã thay đổi" (your session changed) | Reload the page. The client fetches a new token and retries once. |
| Login locked for 15 minutes | Wrong password 5 times in a row. Wait 15 minutes or restart the backend. |
| Logged out after a backend restart | Sessions are kept in backend memory. No data is lost; half-read files are processed again automatically. |
| Git Bash on Windows: `mvnw` complains about `\r` | The repo uses `.gitattributes` with `eol=lf`. Re-clone or run `git add --renormalize .`. |

## Repository layout

```text
.
├── PROJECT.md              # Product + technical specification (source of truth)
├── compose.yaml            # The only Docker Compose file (db pgvector, backend, frontend)
├── .env.example            # Sample configuration, no secrets
├── backend/                # Java 25, Spring Boot 3.5.16, Maven Wrapper
│   ├── src/main/java/com/aistudyguide/
│   │   ├── controller/<feature>/  # REST endpoints
│   │   ├── services/<feature>/    # business logic, grouped by feature
│   │   │   ├── assignment/        # assignments, prompt confirmation, ownership
│   │   │   ├── attachment/        # upload, file scanning, PDF analysis, vision, per-page ingest
│   │   │   ├── retrieval/         # chunking, embedding, hybrid search
│   │   │   ├── llm/               # OpenRouter client, usage/quota, versioned prompts
│   │   │   ├── storage/           # private file storage, post-commit file cleanup
│   │   │   └── auth/ roadmap/ progress/ tutoring/ analytics/
│   │   ├── repo/<feature>/        # data access: JPA, JdbcClient, pgvector
│   │   ├── dto/request/ response/ # request/response records
│   │   ├── entity/<feature>/      # JPA entities
│   │   ├── security/              # session cookie, CSRF
│   │   └── common/                # config/ event/ exception/ filter/ lib/
│   └── src/main/resources/        # application*.yml, Flyway migrations, prompts/
├── frontend/               # React 19, TypeScript, Vite 7, Tailwind 4, TanStack Query, GSAP, Lenis, React Bits
├── infra/scripts/          # smoke.sh + fixtures (generated PDF/PNG)
├── docs/                   # api, architecture, data-retention, llm-evaluation
└── tests/ai-safety-cases/  # test cases against answer leaks / prompt injection / file reading
```

## Implementation status

| Item (PROJECT.md §15) | Status |
|---|---|
| Monorepo, one-command Compose, multi-stage Dockerfiles, healthchecks | ✅ verified |
| Spring Boot + PostgreSQL 17 + pgvector + Flyway, `ddl-auto=validate` | ✅ |
| Display name/username registration, HttpOnly session, CSRF, temporary lockout on failed logins | ✅ |
| `/me` view/update/delete account (cascade deletes files, chunks, vectors) | ✅ |
| Typed assignments: create (idempotency), list, detail, confirm prompt, delete | ✅ |
| **Admin workspace**: seeded admin account, role-based access, PDF document upload/list/delete (storage only) | ✅ |
| **Knowledge graph** of admin documents (Neo4j): page reading, verified extraction, resume/retry | ✅ tested with a fake provider and a real Neo4j; one 6-page real-model run |
| **Tutor chat context**: the student's own passages and knowledge graph entries sent with chat messages | ✅ tested with a fake provider and a real Neo4j, **not** with a real model |
| **Teacher classes**: seeded teacher account, create class, join with code and password, member list, leave, remove member, change password, delete class | ✅ |
| **Classwork**: hand out, submit before the deadline, read submissions | ✅ AI image reading checked once with a real model, on a printed sample without diacritics |
| Marking matrix and AI auto grading | ⏳ interface only |
| Further lecturer features (progress) | ⏳ not started |
| **Image/PDF upload**: magic bytes, active content blocking, size/page/dimension limits, private storage, background processing | ✅ |
| **PDFs with figures**: page classification, render + vision transcription of scanned pages, vision description of drawings/diagrams/tables | ✅ (tested with a fake OpenRouter, **not** with a real model) |
| **Ingest**: `attachment_pages` → `content_chunks` (tsvector + pgvector), embedding backfill, re-embed on model change | ✅ |
| **Hybrid search** (accent-insensitive + semantic, RRF), `retrieveContext` for Phase 2 | ✅ |
| Delete originals after 7 days, clean up orphan files, reprocess unfinished work after restart | ✅ |
| Ownership on every endpoint (404, other users' resources are never revealed) | ✅ tested |
| Self-marked step progress, statistics, feedback reports | ✅ |
| Vietnamese UI for all MVP screens + upload + search | ✅ |
| **Roadmap generation** (`roadmap.txt` prompt + `retrieveContext`, schema + leakage validation) | ⏳ Phase 2: currently returns 503 |
| **Per-step chat**, hints 1→3, safety redirect | ⏳ Phase 3: currently returns 503 |
| Real antivirus (ClamAV) replacing `BasicMalwareScanner`, EXIF image orientation fix | ⏳ before production |
| AI safety case runner, Playwright E2E, accessibility audit, data export | ⏳ Phase 3–4 |

Suggested next step: `services/roadmap/RoadmapGenerator` uses `OpenRouterChatClient` + `SearchService.retrieveContext(userId, assignmentId, ...)` to put the relevant prompt passages and figure descriptions into the prompt.

## Children's data and security

- **Not legally compliant yet.** The "read with a parent" checkbox at registration is only a **placeholder** (`consent_records.verified_at = NULL`). Before any pilot with real students, a qualified person must review Vietnam's current regulations on personal and children's data. See [docs/data-retention.md](docs/data-retention.md).
- Only minimal data is collected: display name, username, grade, password (BCrypt), optional email. **Original file names are not stored** (they often contain real names). The vision prompt instructs the model to skip names, classes and schools visible in images.
- **Third parties:** when AI is enabled, images of assignment pages are sent to the vision model, and extracted assignment/file content is sent to the embedding model (through OpenRouter, `data_collection=deny` by default). Usernames, emails and passwords are not sent. Users are told on the registration page and the privacy page.
- Uploads live on a private volume, there is no endpoint to download originals, and storage keys are random UUIDs.
- The `SG_SESSION` session cookie is `HttpOnly` and `SameSite=Lax`; CSRF is required for every write. No JWT.
- Logs only record requestId, error type and status. They never record assignments, file content, chat or passwords.
- Running locally over HTTP (`SESSION_COOKIE_SECURE=false`) is for development only. A real environment needs HTTPS, a secrets manager, encrypted backups and a real antivirus.

## Other documents

- [docs/api.md](docs/api.md): REST API v1, error codes, examples.
- [docs/architecture.md](docs/architecture.md): architecture, ingest pipeline, pgvector, technical decisions.
- [docs/data-retention.md](docs/data-retention.md): data collected, retention periods, deletion procedures (draft).
- [docs/llm-evaluation.md](docs/llm-evaluation.md): choosing the main and embedding models, release gate.
- [docs/deploy-vercel-railway.md](docs/deploy-vercel-railway.md): deploying the frontend to Vercel and the backend to Railway.
- [tests/ai-safety-cases/README.md](tests/ai-safety-cases/README.md): AI test cases.
- [CLAUDE.md](CLAUDE.md): guidance for coding agents working on this repo.
