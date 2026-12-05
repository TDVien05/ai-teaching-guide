# Architecture

This document describes the system **as implemented**. The original decisions are in PROJECT.md §7 and §17–18; where the two differ, PROJECT.md §17–19 takes precedence. Approved change relative to PROJECT.md: **one embedding model** and **pgvector** were added for document ingest.

## Overview

```text
Browser (React SPA, Vietnamese)
   │  http://localhost:8080   (same origin, SG_SESSION + XSRF-TOKEN cookies)
   ▼
frontend (nginx:alpine)
   ├── /            → dist/ (SPA fallback)
   ├── /api/        → proxy_pass http://backend:8080   (keeps /api/v1/..., body ≤ 12 MB)
   └── /actuator    → 404
   │
   ▼
backend (Spring Boot 3.5, Java 25, synchronous Spring MVC)
   ├── RequestIdFilter → Spring Security (session, CSRF, JSON 401/403)
   ├── auth / assignment / roadmap / progress / tutoring / analytics
   ├── attachment  ── upload → storage → [extractionExecutor] PDF/image → vision → attachment_pages
   ├── retrieval   ── content_chunks (tsvector + pgvector) ← [embeddingExecutor] background embedding; hybrid search
   ├── llm         ── OpenRouterChatClient (main model, vision) · usage/quota · versioned prompts
   └── storage     ── LocalFileStorageService (/app/uploads, private)
   │                                         │ HTTPS (only with a key)
   ▼                                         ▼
db (pgvector/pgvector:0.8.7-pg17)        OpenRouter: /chat/completions (OPENROUTER_MODEL)
   postgres_data volume                              /embeddings       (EMBEDDING_MODEL)
backend uploads_data volume → /app/uploads                /models           (vision check)
```

Compose: [compose.yaml](../compose.yaml). Only `frontend` publishes a port. `backend` waits for a healthy `db`, and `frontend` waits for a healthy `backend` (`/actuator/health/readiness`). Readiness does **not** depend on OpenRouter.

The app supports one subject, lower-secondary Literature (Ngữ văn). The scope is enforced in two places: `Subjects` rejects any other `subject` value, and the prompts (`roadmap.txt` and the system prompts in `StepChatWorker` and `GeneralChatService`) tell the model to decline other subjects. The server does not classify assignment text itself.

## Backend

### Layers

Code in `backend/src/main/java/com/aistudyguide/` is grouped by layer, and dependencies go one way: `controller` → `services` → `repo`. Inside `controller/`, `services/`, `repo/` and `entity/`, classes are grouped by feature.

| Package | Responsibility |
|---|---|
| `controller/<feature>` | REST endpoints: read the request, call a service, return the response. No repositories, SQL or transactions |
| `services/<feature>` | Business logic, background workers and helpers; transaction boundaries |
| `repo/<feature>` | Spring Data repositories and JDBC data access |
| `entity/<feature>` | JPA entities |
| `dto/request`, `dto/response` | API records, one per file |
| `security` | `SecurityConfig`, `SpaCsrfTokenRequestHandler`, `JsonSecurityHandlers`, principal |
| `common/exception` | `ApiException`, `ErrorResponse`, `GlobalExceptionHandler` |
| `common/filter`, `common/lib` | `RequestIdFilter`; `TextNormalizer` (NFC), `TextFolding` (removes diacritics) |
| `common/config`, `common/event` | `BackgroundConfig` (thread pools + scheduling); `JobEventHub` (SSE job events) |

### Features

| Feature | Main classes |
|---|---|
| `auth` | `AuthService`, `AccountService`, `LoginAttemptLimiter`, `User`, `ConsentRecord` |
| `assignment` | `AssignmentService` (ownership, idempotency, prompt confirmation → index PROMPT chunks), `Subjects` |
| `attachment` | `AttachmentService` (validate + store uploads), `FileTypeSniffer`, `BasicMalwareScanner`, `PdfInspector`, `PageClassifier`, `ImagePreparer`, `VisionExtractor`, `AttachmentProcessor` (worker), `AttachmentDrafts`, `AttachmentMaintenance` (job), `InjectionHeuristics` |
| `retrieval` | `TextChunker`, `ContentChunkStore` (JDBC, tsvector + pgvector), `EmbeddingClient`, `EmbeddingService` (backfill), `SearchService` (hybrid + `retrieveContext`) |
| `llm` | `LlmProperties`, `OpenAiCompatibleHttp` (retry/backoff), `OpenRouterChatClient`, `ModelCapabilities`, `LlmUsageRecorder` (usage + quota), `PromptTemplates`, `LlmAvailability` |
| `storage` | `StorageService`, `LocalFileStorageService`, `StorageCleanup` (deletes files after commit) |
| `roadmap` / `progress` / `tutoring` / `analytics` / `health` | roadmaps, step progress, chat, statistics and feedback, system status |

Entities declare no JPA relations; they only store `UUID` foreign keys. The table with `vector`/`tsvector` columns (`content_chunks`) is accessed with `JdbcClient`, not mapped with JPA. Data deletion relies on `ON DELETE CASCADE`; physical files are deleted **after commit**.

## Attachment ingest

```text
POST /assignments/{id}/attachments (multipart)
  │ ownership · DRAFT · ≤5 files · ≤10 MB · magic bytes (PDF/JPEG/PNG/WEBP)
  │ BasicMalwareScanner (EICAR, /JavaScript, /Launch...) + PdfInspector.hasActiveContent() (walks every COS object)
  │ PDF: opens, no password, ≤10 pages · image: dimensions read from the header, ≤50 MP
  │ StorageService.store → attachments(PENDING, expires_at = now + 7 days)
  └─ 202  ──afterCommit──► extractionExecutor (2 threads, queue of 200)

AttachmentProcessor.process(id)
  claim PENDING→PROCESSING (UPDATE … WHERE status='PENDING', prevents duplicate processing)
  PDF, per page:
     PdfInspector.analyze → text layer, embedded image count + area by CTM, line/curve operator count
     PageClassifier:
       text < 25 chars + has image / has "ink" ─► SCANNED → render at 150 DPI (≤2000 px) → vision TRANSCRIBE
       has text + (images ≥ 4% of page | ≥4 curves | ≥12 line segments) ─► MIXED → text layer + vision DESCRIBE_FIGURES
       has text ─► TEXT (no AI call)        blank ─► EMPTY
  Image: downscale to ≤2000 px → vision TRANSCRIBE
  VisionGate: missing key / model without vision / quota exhausted / auth error → stop calling vision, record a warning
  ──► 1 transaction: attachment_pages · attachments.extracted_text · content_chunks (ATTACHMENT) · draft prompt
  ──► EmbeddingService.requestBackfill()
```

**Why classify per page:** Literature assignments in PDF form often mix text pages (exported from Word) with scanned pages, illustrations, infographics and tables. Calling vision on every page wastes quota and money; reading only the text layer loses everything in the figures. The classifier calls vision only where needed, and for pages with text it only asks for **figure descriptions**, so the prompt is shorter and less likely to invent text.

**Vision never solves problems:** the [`extract-page.txt`](../backend/src/main/resources/prompts/extract-page.txt) and [`describe-figures.txt`](../backend/src/main/resources/prompts/describe-figures.txt) prompts require verbatim transcription and objective description, and tell the model to ignore personal information and commands inside images. Output is JSON parsed strictly (truncating long values, dropping fields of the wrong type, never returning the raw completion). `InjectionHeuristics` warns when file content looks like instructions to the AI.

**No invented assignments:** unreadable pages are left empty with a warning. If a whole file has no content, it becomes `NEEDS_MANUAL_INPUT`. The student always has to confirm the prompt before the AI uses it.

**Durability:** the `AttachmentMaintenance` job runs every minute, picks up `PENDING` files and returns `PROCESSING` files stuck for more than 15 minutes to the queue (e.g. the container restarted mid-way). Every hour, it deletes expired originals and orphan files.

## Retrieval: chunking, embedding, search

```text
content_chunks
  source       PROMPT (title + confirmed prompt) | ATTACHMENT (page)
  content_type TEXT | FIGURE (figure description)
  content      ~900 characters, 150 overlap, split by paragraph → sentence
  search_vector tsvector GENERATED (to_tsvector('simple', f_unaccent(content)))  → GIN
  embedding    vector (no fixed dimension) + embedding_model + embedding_dimensions
               → HNSW (cosine) expression index per dimension, created at runtime:
                 CREATE INDEX ix_content_chunks_embedding_d<N> ON content_chunks
                   USING hnsw ((embedding::vector(N)) vector_cosine_ops) WHERE embedding_dimensions = N
```

- **Dimensions are detected automatically:** they are not declared in migrations. After changing `EMBEDDING_MODEL`, the backfill re-embeds chunks with a different `embedding_model`, and a new index is created for the new dimension. pgvector only allows HNSW up to 2000 dimensions; above that, search is an exact per-user scan (each student's data is small, so it is still fast).
- **Embedding does not block ingest:** chunks are saved and searchable by keyword immediately. Vectors are added in the background in batches (`EMBEDDING_BATCH_SIZE`); a provider error only stops that run.
- **Hybrid search** (`SearchService`): keyword (prefix tsquery, AND then falling back to OR) and vector (`SET LOCAL hnsw.iterative_scan = strict_order` so filtering by `user_id` does not lose results) are merged with RRF. Every query has `WHERE user_id = :me`.
- **`retrieveContext(userId, assignmentId, query, k)`**: the integration point for Phases 2–3, used to put the most relevant prompt passages and figure descriptions into the roadmap/guidance prompt.

## Tutor chat context

`ChatContextService` runs inside the chat job, before the model call, and adds one `user` message with a `<tham_khao>` block just before the student's message. It is not stored in `messages`. The rules for it are in both tutor system prompts (`PROMPT_RULES`).

| Part | Source | Selection | Limit |
|---|---|---|---|
| `<tai_lieu_cua_em>` | `SearchService.chatCandidates` (hybrid, filtered by `user_id`) | Step chat: `ATTACHMENT` chunks of that assignment, topped up by keyword with the step's title and objective. Free chat: all assignments; Vietnamese filler words are dropped and a chunk must share at least 2 words with the message | 4 chunks, 3000 characters |
| `<sach>` | `KnowledgeLookup` → `KnowledgeGraphStore.readCatalog` | `KnowledgeMatcher`: text title, exercise wording, “bài N câu M”; every grade, own grade wins a tie | 5 entries; the whole block is at most 5000 characters |

- `trang_thai="mo_ho"` means several candidates fit; the tutor asks one short question.
- Matching runs in Java, so no student text is sent to Neo4j. The whole catalog is read for each message (no cache); revisit when the library grows.
- Genres, authors and concepts are removed unless the student's text already contains them.
- Each source fails on its own. After a Neo4j error the graph is skipped for 60 s.
- Chat embeds the message under the same daily limit as search (`EMBEDDING_MAX_SEARCHES_PER_USER_PER_DAY`), then falls back to keywords.

## Logging

Every line carries the `requestId`; background executors copy it from the request that started the work (`BackgroundConfig.MDC_TASKS`), so `docker compose logs backend | grep <X-Request-Id>` shows one request from start to end. Scheduled jobs have no requestId. Embedding backfill runs are merged, so their lines carry the requestId of the request that started the run, even while embedding other chunks. Logs hold metadata only (counts, sizes, status, latency, tokens, cost, temporary chat job ids and admin document ids), never content or the ids of students and their data; `ChatKnowledgeIT` checks content for both chats.

| Prefix | What it shows |
|---|---|
| `AI chat call` / `AI chat result` / `AI chat call failed` | task, model, request size, image count, tokens, cost, finish reason, latency |
| `AI embedding call` / `result` / `failed` | model, number of inputs, dimensions, tokens, latency |
| `AI HTTP request` / `response` / `failed` | path, attempt, HTTP status, response size, whether it will retry (also `GET /models`) |
| `Neo4j call` / `Neo4j result` / `Neo4j failed` | operation (`readCatalog`, `replace`, `delete`), row count, latency, Neo4j error code |
| `Chat job`, `Step chat job`, `Chat context`, `Content search`, `Knowledge graph lookup` | the steps of one tutor reply |
| `Extraction`, `Vision`, `File`, `Roadmap`, `Assignment`, `Attachment`, `Library`, `Knowledge graph` | ingest, files, roadmaps and admin documents |

Plain reads (lists, details) are not logged. A few low-value lines (storage reads and writes) are `DEBUG`.

## LLM calls

- `OpenAiCompatibleHttp`: JDK HttpClient, 10 s connect timeout, read timeout `LLM_REQUEST_TIMEOUT_SECONDS`. At most 2 retries with 1 s → 2 s backoff, **only** for 429/5xx/408 from the provider; no retry on our own timeout. Errors are classified (`AUTH_ERROR`, `INSUFFICIENT_CREDITS`, `MODEL_UNAVAILABLE`...), and logs only record the error type.
- Every request has `provider.data_collection = LLM_PROVIDER_DATA_COLLECTION` (default `deny`).
- `llm_usage` records each call: task (`EXTRACTION`, `EMBEDDING`...), model, outcome, tokens, latency, `usage.cost`. No content.
- Quota: `LLM_MAX_REQUESTS_PER_USER_PER_DAY` counts generation/vision calls per day (Vietnam time); embedding has its own search limit.
- Image support is checked via `GET /models` (cached 6 hours). If it cannot be looked up, the call is still attempted.

## Database

| Migration | Content |
|---|---|
| [V1](../backend/src/main/resources/db/migration/V1__init.sql) | All tables from PROJECT.md §10 + `username`, idempotency, `feedback_reports` |
| [V2](../backend/src/main/resources/db/migration/V2__attachment_ingestion_and_search.sql) | `vector` + `unaccent` extensions, `f_unaccent` function (IMMUTABLE), status columns on `attachments`, `attachment_pages` and `content_chunks` (tsvector + vector) tables, new `EMBEDDING` task |
| [V3](../backend/src/main/resources/db/migration/V3__general_chat_usage.sql) | Usage task for general chat |

`ddl-auto=validate` only checks tables that have entities. Every schema change goes through a new migration; applied migrations are never edited (their comments are still in Vietnamese for that reason: any edit changes the Flyway checksum).

## Frontend

- `src/lib/api/client.ts`: base `/api/v1`, automatic CSRF, supports `FormData` (does not force a JSON Content-Type).
- Upload: `CreateAssignmentPage` creates an `IMAGE`/`PDF` assignment and then uploads each file. `ConfirmPromptPage` polls `/extraction` every 2 seconds while `processing`, shows each page's status ("chữ + hình" text + figures, "ảnh scan" scanned image, "AI đã đọc N trang ảnh" AI read N image pages) and warnings, allows adding/removing files, and only allows confirmation once reading is done.
- Search: the Dashboard search box (300 ms debounce) → `SearchResults` shows the snippet, page and a "Mô tả hình" (figure description) label.
- Content from the AI or users is always rendered as text.

## Layered security

| Layer | Measures |
|---|---|
| Nginx | CSP, `X-Frame-Options: DENY`, `nosniff`, blocks `/actuator`, `client_max_body_size 12m`, JSON 413/502 errors |
| Session/CSRF | `HttpOnly`, `SameSite=Lax`, session id rotation at login, cookie-to-header CSRF for every write |
| Upload | magic bytes, allowlist, size/page/pixel limits, PDF active content blocking, PDFBox runs no scripts, UUID keys against path traversal, no download endpoint, file names not stored |
| LLM | student data is marked as DATA in prompts, strict output parsing, injection warnings, `data_collection=deny`, no username/email sent |
| Data | ownership at the query layer (404 instead of 403), cascade deletion of chunks/vectors/files |
| Containers | the backend's Java process runs as non-root (the entrypoint starts as root only to give the upload directory to `app`, so `docker compose exec backend` opens a root shell unless `--user app` is given), db/backend publish no ports |

## Known limitations

- `BasicMalwareScanner` is not an antivirus. Before production, add ClamAV (a separate container) through the `MalwareScanner` interface.
- EXIF image orientation is not applied automatically (vision models usually handle rotated images).
- Sessions, the failed login counter and the in-memory part of the extraction queue assume a single backend instance. The queue is still safe across restarts because state is in the DB.
- The classifier uses fixed thresholds: a page with a heavily ruled table may be treated as MIXED, costing one extra vision call to describe the table.
- No Playwright E2E or automated accessibility tests yet (Phase 4).
