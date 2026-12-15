# Data, storage and deletion

> **Technical draft, not legally reviewed.** The periods below are *suggested defaults* (PROJECT.md §13) for building the system. Before any pilot with real students, a legal expert and the product owner must review them against Vietnam's current regulations on personal and children's data protection, then update this document and the `/privacy` page. Coding agents must not claim on their own that the system is compliant.

## Principles

1. **Minimization:** collect only the data needed for learning. Use display names; never ask for real names, schools, addresses, phone numbers or identity documents. Do not store original file names.
2. **Clear purpose:** data is only used to support learning and operate safely. No advertising, no leaderboards, no public sharing, and one student's content is never used for another student.
3. **Time limits:** original files and sensitive data are not kept forever by default.
4. **User control:** students can delete any single file, any assignment, or their whole account.

## Data collected

| Data | Table / location | Purpose | Suggested retention | Status |
|---|---|---|---|---|
| Username, display name, grade, password hash (BCrypt), optional email | `users` | Sign-in, adjusting difficulty by grade | Until account deletion; consider deleting accounts inactive for 12 months | ✅ deletion on request |
| Registration acknowledgement | `consent_records` | Evidence that the notice was shown (placeholder) | With the account | ✅ |
| Draft and confirmed prompts | `assignments` | Roadmap generation, redisplay | Until the assignment or account is deleted | ✅ |
| **Original image/PDF files** | `uploads_data` volume (`/app/uploads`), metadata in `attachments` | Extracting the assignment | **7 days** (`UPLOAD_RETENTION_DAYS`); an hourly job deletes the file and sets `file_deleted_at` | ✅ |
| **Per-page extracted content** (text, figure descriptions) | `attachment_pages`, `attachments.extracted_text` | Confirmation screen, context retrieval | With the assignment (independent of original file retention) | ✅ |
| **Index chunks + embedding vectors** | `content_chunks` (`search_vector`, `embedding`) | Search within the student's own assignments, AI context | With the assignment; changing the embedding model overwrites old vectors | ✅ |
| Roadmaps, steps, self-marked progress | `roadmaps`, `roadmap_steps`, `step_progress` | Step-by-step learning, statistics | With the assignment | ✅ |
| Per-step chat messages | `conversations`, `messages` | Tutoring context, history | **Suggested: 180 days**, then automatic deletion | ⏳ retention job: Phase 3 |
| AI usage metadata (task, model, tokens, latency, cost, outcome) | `llm_usage` | Quotas, cost, reliability | 13 months, no content; deleting a user sets `user_id` → NULL | ✅ recorded; ⏳ 13-month deletion job |
| Safety events (event type only) | `safety_events` | Tracking violation rates | 13 months, no content | ⏳ Phase 3 |
| Student reports and teachers' feedback about the system | `feedback_reports` | Improving guardrails and the system | With the account (cascade delete). Admins see a teacher's feedback text without the sender's name | ✅ |
| Weekly class schedule (weekday, times, term dates, room, note) | `class_schedules` | The teacher's timetable and its Google Calendar events | With the class (cascade delete) | ✅ |
| Teacher's Google refresh token | `teacher_google_links` (encrypted with `GOOGLE_TOKEN_KEY`) | Creating and removing the teacher's calendar events | Deleted when the teacher unlinks, when Google reports it invalid, or with the account. Events already in the teacher's Google Calendar are not deleted | ✅ |
| Application logs | container stdout | Operations | Per the log driver configuration; **never** contain assignments, file content, chat or passwords | ✅ |
| Raw prompts / raw completions | **not stored** | | | ✅ policy |

**Why extracted content is kept longer than the originals** (suggested, needs approval): image/PDF files may contain information beyond the assignment (faces, handwriting, a school name on the paper), so they are deleted early. The extracted text is only the assignment content, as sensitive as a prompt the student types, and is needed to continue learning and to search. The vision prompt is told **not to copy** names, classes, schools, phone numbers or the student's own work.

## Data sent to third parties

Only when an administrator configures a key. Every request to OpenRouter includes `provider.data_collection = "deny"` (the `LLM_PROVIDER_DATA_COLLECTION` default), meaning it is only routed to providers that commit not to store or train on the data.

| Destination | Data sent | When |
|---|---|---|
| Main model (`OPENROUTER_MODEL`), vision | Images of the **pages that need reading** (scanned pages, or pages with figures), downscaled to ≤ 2000 px | While processing uploaded files |
| Main model (Phase 2–3) | Confirmed prompt, grade, subject (always Literature), current step, shortened history, retrieved context passages | During roadmap generation / guidance |
| Main model, tutor chat | The student's message, plus matching passages of the student's own content. File passages are unconfirmed, so **text removed on the confirmation screen (including personal data) can be sent** | During step chat and free chat |
| Embedding model (`EMBEDDING_MODEL`), tutor chat | The student's chat message | During step chat and free chat |
| Embedding model (`EMBEDDING_MODEL`) | Chunk text (confirmed prompt, page content, figure descriptions); search queries | During ingest (background) and search |

**Not sent:** usernames, display names, emails, passwords, sessions/tokens, original file names. Text-only PDF pages are **not** sent as images.

To do before a pilot: read the terms and *data retention / training* settings of OpenRouter, of the main model provider and of the embedding model provider, and record the results under "Approved decisions".

## Deletion procedures

| Action | How | Scope |
|---|---|---|
| Delete one file | *Kiểm tra lại đề bài* (review the assignment) screen → *Xoá tệp này* (delete this file) → `DELETE /api/v1/assignments/{id}/attachments/{fileId}` | File metadata, pages, chunks, vectors (cascade) + the physical file (after commit). The draft prompt is recomputed. |
| Delete one assignment | *Xoá bài tập này* (delete this assignment) → `DELETE /api/v1/assignments/{id}` | Assignment + roadmap + steps + progress + conversations + messages + attached feedback + files + pages + chunks + vectors + physical files. |
| Delete the account | *Cài đặt → Xoá tài khoản* (settings → delete account, password required) → `DELETE /api/v1/me` | All of the above for every assignment, consent, feedback. `llm_usage`/`safety_events` keep only anonymous figures. The session is destroyed. |
| Original file expiry | Automatic, hourly | Deletes only the physical file; extracted content and the index stay with the assignment. |
| Orphan files | Automatic, hourly | Files on the volume with no DB record (e.g. a rolled-back upload or a failed delete) and older than 1 hour. |
| Delete all local data (dev) | `docker compose down -v` | All volumes. Not recoverable. |

An integration test proves that deleting an assignment removes the physical file and its `content_chunks`, and that original file names never appear in the DB.

## Protection at rest

- The `uploads_data` volume is mounted only into the backend. **No endpoint serves original files**; files are only read internally for extraction.
- Storage keys are random UUIDs, format-checked before every operation, so path traversal is impossible.
- Embedding vectors are treated as **derived personal data** (in theory part of the content can be reconstructed), so they are protected and deleted like the source text.
- Encryption at rest depends on infrastructure (encrypted disks or a managed DB service). Local Compose does not encrypt.
- Backups (production) must be encrypted and follow the same deletion periods.

## Decisions required from people before a pilot

- [ ] Minimum age and a **verifiable** parent/guardian notice or consent mechanism (replacing the `GUARDIAN_AWARE_UNVERIFIED` placeholder).
- [ ] Retention periods: original files (suggested 7 days), extracted content + vectors (suggested: with the assignment), chat (suggested 180 days), inactive accounts.
- [ ] Whether to accept sending assignment page images to the vision model and assignment text to a third-party embedding model; choose specific providers/models after reading their terms.
- [ ] Whether to offer data export to parents/students, and in what format.
- [ ] Official wording of the privacy page and terms of use.
- [ ] Data breach handling procedure and the person responsible.

## Approved decisions

| Date | Decision | Approved by |
|---|---|---|
| 2026-10-19 | Accept adding **one separate embedding model** (besides the main model) and storing vectors in PostgreSQL/pgvector for document ingest, prioritizing PDFs with figures. | Project owner (requested during development) |

*(The legal items above are still not approved.)*
