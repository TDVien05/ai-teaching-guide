# AGENTS.md

Guidance for coding agents working on this repo. The product specification is [PROJECT.md](PROJECT.md); where they conflict, PROJECT.md §17–19 take precedence. The implementation status of each phase is in [README.md](README.md#implementation-status).

## Subagents

Delegate the work below to subagents. The main agent coordinates, reviews the results and runs the checks in the definition of done.

| Work | Model | `delegate_task` model | `Agent` model | Effort |
|---|---|---|---|---|
| Planning | Opus 5.5 | `claude-opus-5-5` | `opus` | `medium` |
| Writing code | Sonnet 5.5 | `claude-sonnet-5-5` | `sonnet` | `medium` |
| Frontend design | Opus 5.5 | `claude-opus-5-5` | `opus` | `medium` |
| Writing tests | Haiku 5.5 | `claude-haiku-5-5` | `haiku` | `medium` |

- **Normal work:** use T3 Code's `delegate_task`, with `target.providerInstanceId: "claudeAgent"`, `target.model` from the table and `target.options: {"effort": "medium"}`. Do not use Claude's `Agent` tool.
- **When the user's request uses `/goal`:** use Claude's `Agent` tool instead, with `model` from the table and `effort: "medium"`. Do not use `delegate_task`. Do not use `subagent_type: "fork"`, which ignores both settings.
- Always set the model and effort explicitly. If the tool or model is unavailable, tell the user; never switch silently.
- A subagent starts without this conversation: give it the goal, the files involved, the constraints and how to check the result.
- Subagents do the work themselves and never start other subagents.
- Do not let two subagents edit the same files at the same time.

## Product scope: one subject

**The app is only for lower-secondary Literature (Ngữ văn), grades 6–9** (PROJECT.md §3).

- Do not add subject pickers, per-subject features or content from other subjects. `Subjects.LITERATURE` (backend) and `SUBJECT` (`frontend/src/lib/constants.ts`) are the only subject values and must match.
- The `subject` column and API field remain and always hold `Ngữ văn`. Older rows may hold other values; do not rewrite or delete them without approval.
- Every prompt that talks to students must keep the same rules: Literature only (decline other subjects), never write a paragraph or essay to copy, no rewriting or scoring of the student's work, never invent or misquote literary texts. This covers `prompts/*.txt` and the system prompts in `StepChatWorker` and `GeneralChatService`.
- New test data and all user-facing and doc examples use Literature, with self-written or traditional public-domain texts (for example ca dao), not copyrighted works. Exempt: the existing generated PDF/vision pipeline fixtures (`PdfFixtures`, `FakeOpenRouter` and their assertions, `infra/scripts/fixtures` with the matching smoke test searches) and the test that rejects another subject.
- Adding another subject is a product decision: it requires changing the spec, prompts, safety cases and UI together.

## Language

- **Write all code comments, Javadoc and documentation in English.**
- **Everything students see stays in Vietnamese:** UI text, API `message`/`warnings`/`note` values, validation messages. AI prompts (`prompts/*.txt`) and test data (including AI safety case inputs) also stay in Vietnamese.
- Flyway migrations that have already been applied keep their original comments: any edit changes the checksum and breaks existing databases.

## Commands

```bash
docker compose up --build -d && docker compose ps     # full stack, http://localhost:8080
sh infra/scripts/smoke.sh                             # smoke test (the stack must be running)
cd backend && ./mvnw verify                           # unit (*Test) + integration (*IT, Testcontainers, needs Docker)
cd backend && ./mvnw -Dit.test=AssignmentFlowIT -Dtest=none -Dsurefire.failIfNoSpecifiedTests=false verify   # one IT
docker run --rm -v "$PWD/frontend:/app" -v /app/node_modules -w /app node:22-alpine \
  sh -c "npm ci && npm run typecheck && npm test && npm run build"
```

Generate/update `frontend/package-lock.json` **inside the `node:22-alpine` container** (not on the Windows host), so the lockfile has all optional dependencies for Linux musl.

## Backend source structure

**Always keep this structure.** Code is grouped **by layer first, then by feature**, under `backend/src/main/java/com/aistudyguide/`:

```text
com/aistudyguide/
├── AiStudyGuideApplication.java
├── controller/<feature>/     # REST endpoints
├── services/<feature>/       # business logic, workers, helpers
├── repo/<feature>/           # data access: Spring Data repositories, JdbcClient classes
├── entity/<feature>/         # JPA entities
├── dto/
│   ├── request/              # request records, one per file (flat)
│   └── response/             # response records, one per file (flat)
├── security/                 # Spring Security setup, principal, CSRF
└── common/
    ├── config/               # shared configuration (thread pools, scheduling)
    ├── event/                # JobEventHub (SSE job events)
    ├── exception/            # ApiException, ErrorResponse, GlobalExceptionHandler
    ├── filter/               # servlet filters
    └── lib/                  # pure utilities (text normalization/folding)
```

Features: `analytics`, `assignment`, `attachment`, `auth`, `calendar`, `classroom`, `classwork`, `health`, `job`, `library`, `llm`, `progress`, `retrieval`, `roadmap`, `storage`, `tutoring`. A layer only has folders for the features it needs. The folder names are `services` (plural) and `repo`.

### Where new code goes

| New class | Location | Example |
|---|---|---|
| REST controller | `controller/<feature>/XxxController` | `controller/auth/MeController` |
| Business logic, worker, client, helper, config properties | `services/<feature>/` | `services/attachment/PdfInspector`, `services/llm/LlmProperties` |
| Spring Data repository or `JdbcClient` data access | `repo/<feature>/` | `repo/retrieval/ContentChunkStore` |
| JPA entity | `entity/<feature>/` | `entity/roadmap/RoadmapStep` |
| API request body | `dto/request/XxxRequest` | `dto/request/LoginRequest` |
| API response body | `dto/response/` | `dto/response/UserResponse` |
| Code shared by many features | the matching `common/` subfolder | `common/lib/TextFolding` |

### Layer rules

- Dependencies go one way: `controller` → `services` → `repo`. `services`, `repo`, `entity`, `dto` and `common` never import from `controller`.
- **Controllers** only read the request, call a service and return the response (plus HTTP concerns such as status codes and cookies). No repositories, `JdbcClient`, SQL or `@Transactional`.
- **Services** hold the business logic; `@Transactional` belongs here. A service passes `userId`, not the security principal or servlet objects, wherever possible.
- **SQL** belongs in `repo/`.
- API DTOs are `record`s in `dto/`, not nested inside controllers. Existing exception: search results (`SearchService.SearchResponse` and its nested records) live in the service. Records used only internally (for example `RoadmapDraft`, the parsed LLM output) stay next to their feature.
- Entities declare no JPA relations; they only store `UUID` foreign keys. JPQL refers to entities by simple name.

### Tests

- Integration tests (`*IT`) and their helpers live in `src/test/java/com/aistudyguide/controller/<feature>/`.
- Unit tests live in the same package as the class under test (for example `services/retrieval/RetrievalUnitTest`).

## Mandatory rules

- **Do not change the stack** (PROJECT.md §7, §17): Spring MVC (no WebFlux), session cookie + CSRF (no JWT/localStorage), file system volume (no MinIO/S3), no Redis/Kafka. Exactly **two** models from ENV, no fallback: `OPENROUTER_MODEL` (chat + vision) and `EMBEDDING_MODEL` (vectors only, approved 2026-10-19). The DB is `pgvector/pgvector:*-pg17`. Neo4j and the knowledge graph were removed on 2026-12-15: do not add a graph database or a knowledge graph back without a spec change.
- **File ingest:** every file must go through `FileIntake` (magic bytes → scanner → PDF/image checks → storage). Any new table that stores a storage key must be added to the orphan sweep in `AttachmentMaintenance`, or its files get deleted. Do not add an endpoint that returns original files. Do not store original file names. Teacher assignment files (`DraftTextExtractor`) are turned into text and never stored: PDF and images pass the same checks; Word files get the safety scan and the `DocxText` limits (no macros, no DTDs, capped unpacked size). Vision may only transcribe/describe, never solve; unreadable pages are left empty with a warning, never invented.
- **Roles:** `/api/v1/admin/**` is `ADMIN` only and `/api/v1/teacher/**` is `TEACHER` only; other signed-in endpoints are `STUDENT` only, except `/me` and logout (`SecurityConfig`). Admin and teacher accounts come only from `AdminSeeder` and `TeacherSeeder`. Teacher queries are scoped by `teacherId`; a teacher sees only member display names and join dates, plus an opaque membership id used to remove a member, and current members' submissions to the teacher's own class assignments (PROJECT.md §1, 2026-12-08). No AI reads or scores submissions. The admin library is shared by all admins and is not scoped by user. Admins read teachers' system feedback (`GET /admin/feedback`) without the sender's name or id. A new role needs a migration, a `SecurityConfig` rule and an entry in `frontend/src/app/roles.ts`.
- **Google Calendar:** only `services/calendar` talks to Google, through `GoogleCalendarClient` (one attempt, timeouts, logs the start and the result of each call, never a token, code or body). The scope is only `calendar.events`. The refresh token is stored encrypted (`TokenCipher`, key `GOOGLE_TOKEN_KEY`) and never returned or logged. Events carry only the class name, room and note: never the join code, a password or anything about students. Google is called outside database transactions and a failure never loses the schedule (it stays "not synced"). The OAuth `state` lives in the session and is checked in the callback.
- **Retrieval:** read `content_chunks` only through `ContentChunkStore`/`SearchService`, always filtering by `user_id`. Embedding always runs in the background and never blocks ingest; without embeddings, fall back to keyword search.
- **Tutor chat context:** only `ChatContextService` adds retrieved material to chat. It goes in one `<tham_khao>` data message (size-limited, never stored or logged), fails open, and both tutor system prompts include `ChatContextService.PROMPT_RULES`.
- **Never return fake AI roadmaps/replies** in the running application. Mocks only in automated tests. When configuration is missing, use `LlmAvailability.unavailable()`.
- **No answers:** every LLM output must pass the schema validator + leakage check before being saved or shown. Do not log raw prompts/completions.
- **Ownership:** every resource query must include `userId` (`findByIdAndUserId`, `RoadmapStepRepository.findOwned`). Not found → `ApiException.notFound()` (404, not 403).
- **User-facing messages are in Vietnamese**, addressing the student as "em", short and encouraging. Error `code`s are uppercase `SNAKE_CASE` and stable across versions.
- **Schema:** only add new `V<n>__*.sql` migrations; never edit existing ones. `ddl-auto=validate`, so entities must match column types exactly (`integer` ↔ `Integer`, `text` ↔ `columnDefinition = "text"`).
- **Secrets:** read only from ENV. Never put `OPENROUTER_API_KEY` in the frontend. Never commit `.env`.
- **Logging:** only requestId, error type, status, latency and usage (PROJECT.md §12; counts, sizes and fixed reason codes count as usage and category). Never log assignments, chat, passwords or emails, nor prompts, replies, retrieved passages, usernames, API keys or the ids of students and their data. Every call to an outside service (the AI provider) logs its start and its result or failure; new services log their state changes. Background executors must use `BackgroundConfig.MDC_TASKS`, so the requestId follows the work.
- **Children's data:** do not add new PII fields (real name, school, phone number...) without a review. Consent is currently a placeholder; do not write code or docs claiming the system is legally compliant.
- The frontend renders user/AI content as text. If Markdown is needed, a sanitizer is required.

## Conventions

- Integration tests extend `IntegrationTestBase` (Testcontainers `pgvector/pgvector:0.8.7-pg17`, empty LLM + embedding config, temporary upload dir). Use `.with(csrf())` for write requests. Tests of the real CSRF flow must be in their own class with `@DirtiesContext` (see `SpaCsrfFlowIT`), because `csrf()` wraps the shared repository.
- Tests that need AI use `FakeOpenRouter` (a real HTTP server in the test) + `@DynamicPropertySource` + `@DirtiesContext`; see `VisionEmbeddingIngestionIT`. File processing runs in the background, so poll `/extraction` (`AttachmentTestSupport.awaitExtraction`). Sample PDFs are generated with `PdfFixtures` (standard PDF fonts only support ASCII).
- Tables with `vector`/`tsvector` columns are not mapped with JPA; use `JdbcClient`. The HNSW index is created at runtime per dimension (`ContentChunkStore.ensureVectorIndex`), not in migrations.
- When building strings with special Unicode characters in Java tests (NFD, zero-width...), build them from code points instead of `\uXXXX` escapes in literals: file writing tools may turn escapes into real characters.
- Frontend: `src/lib/api/client.ts` is the only place that calls `fetch` (it also supports `FormData`). TanStack Query hooks live in `src/features/<domain>/api.ts`, pages in `src/pages/<feature>/` (same folder names as `src/features/`; pages of no feature in `pages/common/`, cross-feature page tests in `pages/` itself), components in `src/components/<feature>/` with the same folder names (used by several features, or by a page in `pages/common/`: `components/common/`), UI primitives in `src/components/ui/` (shadcn-style: one primitive per file, re-exported through `index.ts`; composite wrappers such as `TextField` and `EmptyState` live in `composites.tsx`). The `cn()` utility is in `src/lib/utils.ts`.
- Motion lives in `src/components/motion/`: React Bits components (`SplitText`, `AnimatedContent`, `SpotlightCard`, added with the shadcn CLI and then owned by us) plus our wrappers (`Reveal`, `CountUp`, `ProgressBar`) and hooks (`useSmoothScroll`, `usePageEnter`). Rules:
  - Every animation must respect reduced motion (`prefersReducedMotion()`), and the app must work fully without it. Keep motion short and calm (PROJECT.md §12): no looping or background animation.
  - Do not animate forms, alerts, errors or `aria-live` regions with `Reveal`. Use `SplitText` only on static headings, never on user or AI text.
  - Signed-in pages scroll inside `<main>`, not the window. A `ScrollTrigger` there must set its `scroller`; `Reveal` plays on mount for this reason. Lenis is set up only in `useSmoothScroll` and is off on the chat home.
  - Read a React Bits component's source before adding it, and avoid WebGL/canvas backgrounds.
  - Approved exception (2026-12-10): `SpecularButton` (WebGL2, one canvas per button) is used for the buttons on the landing page only. Keep it to a handful of buttons per page (each owns a GL context), never use it in signed-in pages, and keep the `prefers-reduced-motion` handling. Our local change: the `to` prop renders a router `Link` instead of a `<button>`. `src/test/setup.ts` stubs `getContext`, so the buttons stay unlit in tests. Second approved exception (2026-12-10): `Lightfall` (WebGL2 light streaks) as the landing hero background only, loaded lazily (`React.lazy`) with mouse and hold-to-warp off; it pauses off screen and stays still under reduced motion. Do not add it to other pages.
  - `src/test/setup.ts` reports reduced motion, so tests run without animation. Check animated behaviour in a real browser.
- Sidebar (student, teacher, admin): all signed-in screens use `components/common/WorkspaceLayout.tsx`, written in the style of shadcn's Sidebar: a flat panel with a header, grouped menu buttons (`bg-active` for the current page, `bg-hover` on hover) and an account footer. It collapses to an icon rail (16rem to 3rem, 200 ms, Ctrl/Cmd+B, state kept in `localStorage`) and below `md` it is a drawer. Every entry keeps an accessible name (`aria-label`) in both states. `AdminLayout.tsx` and `TeacherLayout.tsx` only declare their groups. The student `Layout.tsx` also passes a "new chat" slot (`top`), a conversation-history group (`content`, hidden when collapsed) and its own `<main>` (`main`), because Lenis and the page transition need refs to the scroll container; the signed-out view stays in `Layout.tsx`. Do not add the sliding hover highlight back. The teacher's assignment section is `/teacher/assignments?class=<id>`; `/teacher/classes/:classId` remains as the older per-class route.
- Text inputs: build them from `components/ui/input-group.tsx` (shadcn's Input Group: one bordered box that owns border, focus ring, invalid and disabled states, with a borderless control and addons placed with `align`). `TextField` and `TextArea` already do: use `start`/`end` for an icon or text, a `type="password"` field gets its show/hide button by itself, and a textarea with `maxLength` shows `used/max` in its footer. A search box is a `TextField` with a `Search` icon as `start`. Selects, radios, checkboxes and file inputs stay native. Tailwind needs whole class names in the source, so never build the `has-[...]` classes from template strings.
- Light/dark theme: the `dark` class on `<html>` is set by `public/theme-init.js` (a classic script, because the CSP blocks inline scripts) and by `src/lib/theme.ts`; keep their storage key and logic in sync. `index.css` redefines the `gray-*`, `accent-50/100/200/800/900/950`, `surface`, `glass`, `hairline`, `fill`, `hover`, `active` and shadow tokens under `.dark`, so use these tokens and never hard-code a colour for a surface: use `bg-surface`, not `bg-white`. For a status colour written as hex, add a `dark:` variant. Areas that are dark in both themes (the auth screens; the landing page follows the theme like every other page, 2026-12-10) carry the `keep-light` class, which restores the light-theme token values inside them. The toggle is `ThemeToggle` (light, dark, system), in `SidebarAccount`, the landing header and the signed-out header.
- No pill-shaped labels: do not use fully rounded (`rounded-full`) badges, chips or eyebrow tags (with or without a dot) to label a section or a card. Use a small uppercase blue heading without an underline, centred, as in `SectionHeading` and `ColumnHeading` on the landing page (2026-12-10). Buttons, tabs, avatars and icon circles are not labels and may stay round.
- Fonts are self-hosted (`@fontsource/*`, imported in `main.tsx`) and never inlined: the CSP in `nginx.conf` and `vercel.json` blocks external and `data:` fonts. Do not add font CDN links.
- The subject name exists in two places that must stay in sync: `backend/.../services/assignment/Subjects.java` and `frontend/src/lib/constants.ts`.
- Prompts live in `backend/src/main/resources/prompts/*.txt`. When changing prompt content, bump `# version:` and record the version in the evaluation results in [docs/llm-evaluation.md](docs/llm-evaluation.md).

## Definition of done for every change

1. `./mvnw verify` and frontend `typecheck` + `test` + `build` all pass.
2. `docker compose up --build -d` → 3 healthy services → `sh infra/scripts/smoke.sh` passes.
3. Update [docs/api.md](docs/api.md) when the API changes, and the status table in the README when a phase item is finished. Update the structure above when the source layout changes.
4. New AI features need a matching test case in [tests/ai-safety-cases/cases.json](tests/ai-safety-cases/cases.json).
