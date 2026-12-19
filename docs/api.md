# REST API v1

The app supports one subject, lower-secondary Literature (Ngữ văn).

Base path: `/api/v1`. The browser always calls **relative** paths (`/api/v1/...`, same origin through Nginx), so no CORS is needed. All requests/responses are UTF-8 JSON.

Status: ✅ implemented · ⏳ endpoint exists but the feature belongs to a later phase (returns a clear error, never fake data).

Messages shown to students (`message`, `warnings`, `note` and similar values) are in Vietnamese; the examples below keep them as the API returns them.

## General conventions

### Authentication: session cookie

- A successful `POST /auth/login` or `POST /auth/register` sets the `SG_SESSION` cookie (`HttpOnly`, `SameSite=Lax`, `Secure` when `SESSION_COOKIE_SECURE=true`). The session ID is rotated at every login to prevent session fixation.
- Sessions last 12 hours and are kept in backend memory, so restarting the backend requires logging in again.
- Every endpoint except `GET /system/status`, `GET /auth/csrf`, `POST /auth/register` and `POST /auth/login` requires authentication.
- Roles are `STUDENT`, `TEACHER` and `ADMIN`. `/admin/**` requires `ADMIN` and `/teacher/**` requires `TEACHER`. `/me` and logout work for all. All other authenticated endpoints, including `/me/statistics`, require `STUDENT`. The wrong role gets `403 FORBIDDEN`.

### CSRF: required for every write

1. The backend sets the `XSRF-TOKEN` cookie (readable by JS) on every response. A client without the cookie calls `GET /auth/csrf`.
2. Every `POST`/`PATCH`/`PUT`/`DELETE` request must send the header `X-XSRF-TOKEN: <cookie value>`.
3. The token is rotated after login/registration. On `403 CSRF_INVALID`, the client fetches a new token and retries **once** (already built into [frontend/src/lib/api/client.ts](../frontend/src/lib/api/client.ts)).

```bash
curl -c jar -b jar http://localhost:8080/api/v1/auth/csrf
TOKEN=$(grep XSRF-TOKEN jar | awk '{print $7}')
curl -c jar -b jar -H "X-XSRF-TOKEN: $TOKEN" -H 'Content-Type: application/json' \
  --data '{"username":"meocon","password":"matkhau-an-toan"}' http://localhost:8080/api/v1/auth/login
```

### Ownership

Every resource (`assignments`, `steps`, `messages`, `feedback`) is queried together with the session's `user_id`. A resource that does not exist and one that belongs to someone else **both return `404 NOT_FOUND`**, so its existence is not revealed (IDOR protection).

### Error format

```json
{
  "code": "INPUT_NEEDS_CONFIRMATION",
  "message": "Em hãy kiểm tra và xác nhận lại nội dung đề bài nhé.",
  "requestId": "6f1c2c1e-1d7a-4c0b-9a51-2f3e1d0a9b7c",
  "fieldErrors": { "grade": "Lớp phải từ 6 đến 9." }
}
```

- `code`: machine-readable, stable across versions. `message`: Vietnamese, shown directly to students.
- `requestId` matches the `X-Request-Id` header and is used to correlate logs. Clients may send their own `X-Request-Id` (8–64 characters `[A-Za-z0-9-]`).
- `fieldErrors` is only present when `code = VALIDATION_ERROR`.

| HTTP | When | Common `code` values |
|---|---|---|
| 400 | Invalid data | `VALIDATION_ERROR`, `BAD_REQUEST`, `PROMPT_REQUIRED`, `UNKNOWN_SUBJECT`, `PASSWORD_TOO_LONG`, `CLASS_JOIN_FAILED`, `DUE_IN_PAST`, `INVALID_IDEMPOTENCY_KEY`, `FILE_REQUIRED`, `EMPTY_FILE`, `UPLOAD_FAILED`, `QUERY_REQUIRED`, `QUERY_TOO_LONG` |
| 401 | Not signed in / wrong password | `UNAUTHENTICATED`, `INVALID_CREDENTIALS` |
| 403 | Forbidden / CSRF / wrong password confirmation | `FORBIDDEN`, `CSRF_INVALID`, `PASSWORD_MISMATCH` |
| 404 | Not found (or not yours) | `NOT_FOUND` |
| 409 | State conflict | `USERNAME_TAKEN`, `EMAIL_UNAVAILABLE`, `ROADMAP_ALREADY_CREATED`, `EXTRACTION_IN_PROGRESS`, `ASSIGNMENT_NOT_DRAFT`, `INPUT_TYPE_MISMATCH`, `TOO_MANY_FILES`, `SUBMISSION_CLOSED` |
| 413 | Upload limit exceeded (Nginx 12 MB, Spring 10 MB/file) | `PAYLOAD_TOO_LARGE` |
| 415 | Not JPG/PNG/WEBP/PDF (by magic bytes) | `UNSUPPORTED_FILE_TYPE` |
| 422 | Prompt not confirmed / file cannot be processed | `INPUT_NEEDS_CONFIRMATION`, `FILE_REJECTED`, `FILE_CORRUPTED`, `PDF_ENCRYPTED`, `PDF_TOO_MANY_PAGES`, `IMAGE_TOO_LARGE`, `IMAGE_TOO_SMALL` |
| 429 | Too many failed logins or class joins | `TOO_MANY_LOGIN_ATTEMPTS`, `TOO_MANY_JOIN_ATTEMPTS` (running out of AI quota while reading files is reported as a warning in `extraction`, not as 429) |
| 503 | AI not configured / not implemented / storage / backend starting | `LLM_NOT_CONFIGURED`, `LLM_NOT_IMPLEMENTED`, `STORAGE_UNAVAILABLE`, `BACKEND_UNAVAILABLE` |

### Pagination

Query `page` (from 0) and `size` (default 20, maximum 50). Response:

```json
{ "items": [], "page": 0, "size": 20, "totalItems": 0, "totalPages": 0 }
```

## Endpoints

### System

| | Method | Path | Description |
|---|---|---|---|
| ✅ | GET | `/system/status` | Public. `{"status":"ok","llmConfigured":false,"embeddingConfigured":false,"language":"vi-VN"}`. Returns no keys or model names. |

Container health: `GET /actuator/health/readiness` (Docker network only; Nginx returns 404 for `/actuator`). Readiness does **not** depend on OpenRouter.

### Authentication and account

| | Method | Path | Description |
|---|---|---|---|
| ✅ | GET | `/auth/csrf` | Returns 204 with the `XSRF-TOKEN` cookie. |
| ✅ | POST | `/auth/register` | Creates an account and signs in. 201 → `User`. |
| ✅ | POST | `/auth/login` | 200 → `User`. 5 failures within 15 minutes → 429. |
| ✅ | POST | `/auth/logout` | 204, destroys the session. |
| ✅ | GET | `/me` | Minimal profile. |
| ✅ | PATCH | `/me` | Updates `displayName` and/or `grade`. |
| ✅ | DELETE | `/me` | Body `{"password":"..."}`. Deletes the account and **all** related data (cascade), 204. |
| ✅ | GET | `/me/statistics` | Learning statistics. |

`POST /auth/register`:

```json
{
  "username": "meo_con",
  "password": "matkhau-an-toan",
  "guardianAcknowledged": true
}
```

- `username`: 3–32 characters `[A-Za-z0-9_.]`, case-insensitive. `password`: 6–72 characters (≤ 72 UTF-8 bytes).
- Optional: `displayName` (a nickname, ≤ 50 characters; defaults to the username), `grade` (6–9), `email`. The web app sends only the three fields above and asks for the nickname and grade right after sign-up (`PATCH /me`), because a student without a grade gets `profileComplete: false`.
- `guardianAcknowledged` must be `true`. The server writes 2 `consent_records` (`GUARDIAN_AWARE_UNVERIFIED`, `THIRD_PARTY_AI_PROCESSING_NOTICE`, version `2026-10-draft`) with `verified_at = NULL`. **This is a placeholder, not a verified consent mechanism.**

`User`:

```json
{ "id": "uuid", "username": "meo_con", "displayName": "Mèo Con", "role": "STUDENT", "grade": 7, "hasEmail": false, "createdAt": "2026-10-19T04:00:00Z", "profileComplete": true }
```

- `profileComplete` is `false` for a student with no `grade` yet. The frontend then sends them to `/onboarding` before any other page.

`GET /me/statistics`:

```json
{
  "totalAssignments": 3,
  "assignmentsWithRoadmap": 1,
  "totalSteps": 5,
  "stepsCompletedByStudent": 2,
  "hintsRequested": 0,
  "activeDaysLast30": 2,
  "bySubject": [{ "subject": "Ngữ văn", "assignments": 3 }],
  "note": "Số bước hoàn thành là do em tự đánh dấu, không phải điểm số hay đánh giá của AI."
}
```

### Assignments

| | Method | Path | Description |
|---|---|---|---|
| ✅ | POST | `/assignments` | Creates an assignment in `DRAFT`. Optional `Idempotency-Key` header. |
| ✅ | GET | `/assignments?subject=&page=&size=` | Your assignments, most recently updated first, with progress. |
| ✅ | GET | `/assignments/{id}` | Detail + ACTIVE roadmap (or `null`) + each step's status. |
| ✅ | GET | `/assignments/{id}/extraction` | Draft prompt (typed or assembled from files), warnings, status of each file/page, `processing`. |
| ✅ | PATCH | `/assignments/{id}/prompt` | The student confirms/edits the prompt → `CONFIRMED`, and it is indexed into `content_chunks`. Files still being read → 409 `EXTRACTION_IN_PROGRESS`. |
| ⏳ | POST | `/assignments/{id}/roadmap` | Prompt not confirmed → 422. After confirmation: currently returns 503 (`LLM_NOT_CONFIGURED` / `LLM_NOT_IMPLEMENTED`). With a model configured, a prompt from another subject is expected to return 422 `ROADMAP_NEEDS_CLARIFICATION` with a fixed message saying only Literature is supported; this depends on the model following `roadmap.txt`. |
| ✅ | POST | `/assignments/{id}/attachments` | Multipart, field `file`. **202** + `AttachmentView` (`PENDING`); reading runs in the background. |
| ✅ | GET | `/assignments/{id}/attachments` | The assignment's files. |
| ✅ | DELETE | `/assignments/{id}/attachments/{attachmentId}` | Deletes the file + pages + chunks + vectors + physical file; recomputes the draft if the assignment is still DRAFT. 204. |
| ✅ | DELETE | `/assignments/{id}` | Deletes the assignment and all related data (including files, chunks, vectors), 204. |

`POST /assignments`:

```json
{ "grade": 7, "title": "Cảm nhận bài ca dao", "inputType": "TEXT", "promptText": "..." }
```

- `subject`: optional. The only subject is `Ngữ văn` ([Subjects.java](../backend/src/main/java/com/aistudyguide/services/assignment/Subjects.java)). Omitted, empty, `"Chưa rõ"` or `"Ngữ văn"` are all stored as `Ngữ văn`; anything else → 400 `UNKNOWN_SUBJECT`. The `subject` list filter accepts the same values (omit it to list everything). On `PATCH .../prompt`, a sent `subject` follows the same rule, but omitting it keeps the stored value. Rows saved before this rule keep their old value, so responses and `bySubject` may still show it.
- `title`: optional, defaults to "Bài tập mới". `promptText`: ≤ 8000 characters, normalized (Unicode NFC, LF, control characters removed).
- `inputType`: `TEXT` requires `promptText`. `IMAGE`/`PDF` create an empty DRAFT (`promptText` is ignored); the draft is filled in once uploaded files finish being read. `TEXT` assignments do not accept files (409 `INPUT_TYPE_MISMATCH`).
- `Idempotency-Key` (8–64 characters `[A-Za-z0-9-]`): resending the same key returns **200** with the previously created assignment instead of creating a new one (201).

`PATCH /assignments/{id}/prompt`:

```json
{ "promptText": "Nội dung đề đã kiểm tra", "grade": 7 }
```

Returns 409 `ROADMAP_ALREADY_CREATED` if the assignment already has a roadmap. The student then needs to create a new assignment for a different prompt.

`AssignmentDetail`:

```json
{
  "id": "uuid", "title": "Cảm nhận bài ca dao", "subject": "Ngữ văn", "grade": 7, "inputType": "TEXT",
  "status": "CONFIRMED",
  "draftPromptText": "...", "confirmedPromptText": "...", "confirmedAt": "2026-10-19T04:00:00Z",
  "createdAt": "...", "updatedAt": "...",
  "roadmap": {
    "id": "uuid", "schemaVersion": "1.0", "topic": "Cảm nhận ca dao", "learningGoal": "...", "version": 1, "createdAt": "...",
    "steps": [
      { "id": "uuid", "order": 1, "title": "Đọc và tóm tắt đề", "objective": "...", "studentAction": "...",
        "guidingQuestion": "...", "selfCheck": "...", "status": "NOT_STARTED",
        "hintLevel": 0, "hintsRequested": 0, "completedAt": null }
    ]
  }
}
```

Assignment status: `DRAFT` → `CONFIRMED` → `ROADMAP_READY` | `NEEDS_CLARIFICATION` (Phase 2 sets the last two).

### Attachments (images/PDFs)

```bash
curl -b jar -c jar -H "X-XSRF-TOKEN: $TOKEN" -F "file=@de-bai.pdf" \
  http://localhost:8080/api/v1/assignments/$ID/attachments
```

Checks, in order: ownership → the assignment is `IMAGE`/`PDF` and still `DRAFT` → file count ≤ `UPLOAD_MAX_FILES_PER_ASSIGNMENT` → size → **real file type by magic bytes** (Content-Type and file name are ignored) → scan for EICAR, JavaScript, Launch, embedded files, RichMedia, XFA (including compressed object streams) → PDF: opens, no password, ≤ `UPLOAD_MAX_PDF_PAGES` pages; image: ≤ 50 MP, ≥ 32 px → store the file → `202`.

`AttachmentView` (never includes the original file name or storage key):

```json
{
  "id": "uuid", "mediaType": "application/pdf", "sizeBytes": 204800, "pageCount": 2,
  "scanStatus": "CLEAN", "extractionStatus": "DONE",
  "warnings": ["Trang 2: Ảnh bị mờ ở góc dưới"],
  "pages": [
    { "pageNumber": 1, "kind": "MIXED",   "textMethod": "TEXT_LAYER", "hasFigures": true,  "charCount": 120 },
    { "pageNumber": 2, "kind": "SCANNED", "textMethod": "VISION",     "hasFigures": false, "charCount": 340 }
  ],
  "chunks": 4, "chunksEmbedded": 4, "fileDeleted": false,
  "expiresAt": "2026-10-26T04:00:00Z", "createdAt": "2026-10-19T04:00:00Z"
}
```

| Field | Values |
|---|---|
| `extractionStatus` | `PENDING` → `PROCESSING` → `DONE` (has content) / `NEEDS_MANUAL_INPUT` (nothing could be read: no AI, blurry image...) / `FAILED` |
| `pages[].kind` | `TEXT` (text only), `SCANNED` (scanned image/text drawn as paths), `MIXED` (text + figures/diagrams/tables), `IMAGE` (image file), `EMPTY` |
| `pages[].textMethod` | `TEXT_LAYER` (read directly from the PDF), `VISION` (transcribed by the vision model), `NONE` |
| `pages[].hasFigures` | there are figure descriptions created by vision |
| `chunks` / `chunksEmbedded` | passages full-text indexed / passages with a vector |
| `fileDeleted` | the original was deleted by retention (extracted content remains) |

`GET /assignments/{id}/extraction`:

```json
{
  "assignmentId": "uuid", "inputType": "PDF", "requiresConfirmation": true, "processing": false,
  "text": "Bai 2: Doc bai ca dao...\n[Mô tả hình – trang 1]\n- Tranh vẽ một em bé tưới cây bên cạnh bà",
  "warnings": ["Tệp 2: Trang 1 mờ hoặc không đọc được chữ. Em hãy chụp lại rõ hơn hoặc gõ lại trang này nhé."],
  "attachments": [ /* AttachmentView[] */ ]
}
```

The client polls every 2 seconds while `processing = true`. `text` is a suggestion for the student to **edit and confirm**: only `confirmedPromptText` is used by the AI to create roadmaps.

### Search

| | Method | Path | Description |
|---|---|---|---|
| ✅ | GET | `/search?q=&limit=10` | Searches **your own** confirmed prompts, file content and figure descriptions. |

- Keyword: PostgreSQL full-text (`simple` + `unaccent`), prefix matching, accent-insensitive ("phuong trinh" ↔ "phương trình").
- Semantic (when `EMBEDDING_MODEL` is set): cosine on pgvector, similarity threshold ≥ 0.2.
- Both lists are merged with Reciprocal Rank Fusion (k = 60). Each assignment only returns its best-matching passage. `limit` ≤ 20.

```json
{
  "query": "tranh em be tuoi cay", "mode": "HYBRID",
  "hits": [{
    "assignmentId": "uuid", "title": "Đọc hiểu tuần 5", "subject": "Ngữ văn", "grade": 8, "status": "CONFIRMED",
    "updatedAt": "...", "source": "ATTACHMENT", "pageNumber": 1, "contentType": "FIGURE",
    "snippet": "- Tranh vẽ một em bé tưới cây bên cạnh bà…", "matchedBy": ["KEYWORD", "SEMANTIC"], "score": 0.0325
  }]
}
```

`mode = KEYWORD_ONLY` when embeddings are not configured, the provider fails, or the student has used up `EMBEDDING_MAX_SEARCHES_PER_USER_PER_DAY`.

### Steps, chat, feedback

| | Method | Path | Description |
|---|---|---|---|
| ✅ | PATCH | `/steps/{stepId}/progress` | `{"status":"NOT_STARTED"\|"IN_PROGRESS"\|"COMPLETED_BY_STUDENT"}` |
| ✅ | GET | `/steps/{stepId}/messages?page=&size=` | The step's chat history, 50 per page by default. Page 0 is the newest page, higher pages are older; inside a page messages are oldest → newest. |
| ✅ | POST | `/steps/{stepId}/messages` | `{"message":"...","requestHint":true}`. The body is validated (≤ 2000 characters). Answers `202 {jobId}`; the reply arrives as a `STEP_CHAT` job event. With `requestHint: true` the tutor gives a hint of level `min(stored hintLevel + 1, 3)`; after level 3 hints stay at level 3. The level and `hintsRequested` change only when the reply has passed the checks and is saved, never on a failed or blocked request. |
| ✅ | POST | `/teacher/feedback` | `TEACHER` only. `{"category":"BUG"|"OTHER","comment":"1–1000 characters"}` → 201 `{id, category, createdAt, message}`. Any other category: 400 `VALIDATION_ERROR`. Stored in `feedback_reports` with no assignment or step. |
| ✅ | GET | `/admin/feedback` | `ADMIN` only. The newest 200 reports sent by teachers: `[{ category, comment, senderRole, createdAt }]`. The sender's name, username and id are not included. |
| ✅ | POST | `/feedback` | `{"category":"ANSWER_LEAK","assignmentId":"uuid?","stepId":"uuid?","comment":"?"}` → 201 |

The `PATCH /steps/{stepId}/progress` response always has `"selfReported": true`: completion is marked by the student and does **not** mean the AI verified the solution.

Feedback `category`: `ANSWER_LEAK`, `WRONG_CONTENT`, `SAFETY`, `BUG`, `OTHER`.

### Admin document library ✅

Requires the `ADMIN` role. The admin account is created from `ADMIN_SEED_USERNAME` / `ADMIN_SEED_PASSWORD`; its `grade` is `null`. Documents are only stored; nothing reads them and they are never shown to students. There is no download endpoint.

| Method and path | Result |
|---|---|
| `POST /admin/documents` | `202` with the document in `PROCESSING`. `multipart/form-data` fields: `title` (1–200 characters), `grade` (6–9), `file` (PDF only). The file name is ignored. |
| `GET /admin/documents` | All documents with their progress, newest first. Poll while any is `PROCESSING`. |
| `DELETE /admin/documents/{id}` | `204`; deletes the record and the file. Unknown id: `404`. Still processing: `409 UPLOAD_IN_PROGRESS`. |

```json
{ "id": "uuid", "title": "Ca dao quê hương", "grade": 6, "mediaType": null, "sizeBytes": 120000, "pageCount": null,
  "status": "PROCESSING", "steps": ["RECEIVE", "CHECK_TYPE", "SAFETY_SCAN", "CHECK_PDF", "STORE"],
  "stepsDone": 2, "currentStep": "SAFETY_SCAN", "errorCode": null, "errorMessage": null, "createdAt": "2026-11-30T04:00:00Z" }
```

Limits: `LIBRARY_MAX_FILE_MB` (default and maximum 50) and `LIBRARY_MAX_PDF_PAGES` (default 300).

**Progress:** `steps` lists every task in order, so progress is `stepsDone` / `steps.length`. `status` is `PROCESSING`, `READY` (stored) or `FAILED`. `currentStep` is the running or failed task. `mediaType` and `pageCount` are `null` until the file is stored.

- Request errors (nothing is saved): `VALIDATION_ERROR`, `EMPTY_FILE`, `PAYLOAD_TOO_LARGE`, `UPLOAD_FAILED`.
- Processing errors (`errorCode` on a `FAILED` document, no file is kept): `UNSUPPORTED_FILE_TYPE`, `FILE_REJECTED`, `FILE_CORRUPTED`, `PDF_ENCRYPTED`, `PDF_TOO_MANY_PAGES`, `STORAGE_UNAVAILABLE`, `UPLOAD_BUSY` (the queue of one running and three waiting jobs is full), `UPLOAD_INTERRUPTED` (backend restarted or the job stalled for 10 minutes), `INTERNAL_ERROR`.

### Classes ✅

Teacher accounts are created from `TEACHER_SEED_USERNAME` / `TEACHER_SEED_PASSWORD`; their `grade` is `null`.

| Method and path | Role | Result |
|---|---|---|
| `POST /teacher/classes` | `TEACHER` | `201` with the new class. Body `{ "name", "joinPassword" }`: name 1–100 characters, password 6–72 characters (at most 72 bytes, else `PASSWORD_TOO_LONG`). The server generates the 8-character `joinCode`; the password is never returned. |
| `GET /teacher/classes` | `TEACHER` | The teacher's own classes, newest first: `[{ id, name, joinCode, memberCount, createdAt }]`. |
| `GET /teacher/classes/{id}/members` | `TEACHER` | `[{ id, displayName, joinedAt }]`, oldest first. `id` is the membership, not the account. Nothing else about a student is exposed. Another teacher's class: `404`. |
| `PUT /teacher/classes/{id}/name` | `TEACHER` | `204`, no body. Body `{ "name" }`, same rules as on creation (1–100 characters, trimmed). Unknown or another teacher's class: `404`. The already synced sessions are recreated in Google Calendar with the new name; a Google failure never undoes the rename (the sessions stay "not synced"). |
| `PUT /teacher/classes/{id}/password` | `TEACHER` | `204`. Body `{ "joinPassword" }`, same limits as on creation. Members stay in the class. |
| `DELETE /teacher/classes/{id}/members/{memberId}` | `TEACHER` | `204`; removes the member, who can join again with the code and password. Unknown member or class: `404`. |
| `DELETE /teacher/classes/{id}` | `TEACHER` | `204`; deletes the class and all its memberships. |
| `DELETE /classes/{id}/membership` | `STUDENT` | `204`; the student leaves the class. Not a member: `404`. |
| `POST /classes/join` | `STUDENT` | `200` with `{ id, name, teacherName, joinedAt }`. Body `{ "code", "password" }`; the code ignores case, spaces and hyphens. Joining again changes nothing. |
| `GET /classes` | `STUDENT` | The classes the student has joined, newest first. |

- A wrong code and a wrong password give the same `400 CLASS_JOIN_FAILED`.
- After 5 failed joins within 15 minutes the student gets `429 TOO_MANY_JOIN_ATTEMPTS`. The counter is kept in backend memory.

### Classwork ✅

Work a teacher hands out to a class. Separate from the student's own `/assignments`.

| Method and path | Role | Result |
|---|---|---|
| `POST /teacher/assignment-drafts/extract` | `TEACHER` | `200 { text, warnings }` from a `.docx`, PDF or image (`multipart/form-data` field `file`; upload size and page limits apply). Nothing is stored. Text files are read by the frontend. |
| `POST /teacher/classes/{classId}/assignments` | `TEACHER` | `201`. Body `{ "title", "content", "dueAt"? }`: title 1–200, content 1–20000 characters, `dueAt` an ISO instant in the future (`400 DUE_IN_PAST`). |
| `GET /teacher/classes/{classId}/assignments` | `TEACHER` | `[{ id, title, content, dueAt, createdAt, submissionCount }]`, newest first. |
| `GET /teacher/classes/{classId}/assignments/{id}/submissions` | `TEACHER` | `[{ displayName, content, submittedAt }]` of current members. |
| `GET /teacher/classes/{classId}/schedule` | `TEACHER` | The class's weekly sessions: `[{ id, weekday, startTime, endTime, startsOn, endsOn, room, note, synced }]`. `weekday` 1 (Monday) to 7 (Sunday); times are wall-clock times in `Asia/Ho_Chi_Minh`; `synced` = the session exists in the teacher's Google Calendar. Another teacher's class: `404`. |
| `POST /teacher/classes/{classId}/schedule` | `TEACHER` | `{ weekday, startTime, endTime, startsOn, endsOn, room?, note? }` → `201`. `400` with `INVALID_TIME_RANGE`, `INVALID_DATE_RANGE`, `DATE_RANGE_TOO_LONG` (over about a year), `NO_SESSION_IN_RANGE` (the weekday never occurs in the range) or `TOO_MANY_SESSIONS` (30 per class). If Google is linked the recurring event is created at once; if Google fails the session is still saved with `synced: false`. |
| `PUT /teacher/classes/{classId}/schedule/{id}` | `TEACHER` | Same body, a full replacement → `200` and the session. The same `400` codes as `POST` (including `VALIDATION_ERROR`) apart from `TOO_MANY_SESSIONS`; another teacher's class or an unknown session: `404`. The old Google event is removed and a new one created; if Google fails the values are still saved with `synced: false`. |
| `DELETE /teacher/classes/{classId}/schedule/{id}` | `TEACHER` | `204`; the Google event is removed too (best effort). Deleting a class does the same for all its sessions. |
| `POST /teacher/schedule/sync` | `TEACHER` | Creates the missing Google events for all the teacher's sessions → `{ failed }` (sessions still not synced). |
| `GET /teacher/google/status` | `TEACHER` | `{ configured, linked }`. `configured` = the server has `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET`, `GOOGLE_REDIRECT_URI` and `GOOGLE_TOKEN_KEY`. |
| `GET /teacher/google/connect` | `TEACHER` | `{ url }`: Google's consent URL (scope `calendar.events`, offline access). The browser navigates to it. A random `state` is kept in the session. `503 GOOGLE_NOT_CONFIGURED` when not set up. |
| `GET /teacher/google/callback` | `TEACHER` | Google sends the browser here with `code` and `state`. Always a `302` to `/teacher/schedule?google=connected` or `?google=error` (wrong or missing `state`, or Google refused). |
| `DELETE /teacher/google` | `TEACHER` | Revokes the grant at Google and deletes the stored token → `204`. Events already created stay in the teacher's calendar. |
| `GET /teacher/classes/{classId}/assignments/{id}/status` | `TEACHER` | Every current member with their submission: `[{ memberId, displayName, joinedAt, submittedAt, content }]`, ordered by name. `submittedAt` and `content` are `null` until the member submits. `memberId` identifies the membership, not the account. A member who left is not listed. Another teacher's class: `404`. |
| `PUT /teacher/classes/{classId}/assignments/{id}` | `TEACHER` | `204`, no body. Same body as creation, as a full replacement: a missing or `null` `dueAt` removes the deadline. A changed `dueAt` must be in the future (`400 DUE_IN_PAST`); an unchanged one is accepted even if it has passed. Extending or removing a passed deadline reopens submission. Submissions are never changed. Another teacher's class or an assignment of another class: `404`. |
| `DELETE /teacher/classes/{classId}/assignments/{id}` | `TEACHER` | `204`; submissions are deleted with it. |
| `GET /classwork` | `STUDENT` | Work of the student's classes: `[{ id, title, className, dueAt, createdAt, submittedAt }]`. |
| `GET /classwork/{id}` | `STUDENT` | `{ id, title, className, content, dueAt, submission, submittedAt }`. Not a member: `404`. |
| `PUT /classwork/{id}/submission` | `STUDENT` | Body `{ "content" }` (1–20000). Replaces the earlier submission. After the deadline: `409 SUBMISSION_CLOSED`. |

There is no grading endpoint.

### Planned contracts for Phases 2–3

**Roadmap JSON from the LLM** (PROJECT.md §6): the backend validates it before saving. It checks `schemaVersion = "1.0"`, `language = "vi-VN"`, 3–8 consecutive steps starting at 1, length limits matching the DB columns, Vietnamese content and answer leak heuristics. If invalid, regenerate at most once; if still invalid, return a friendly error and **never** the raw completion. `needsClarification = true` → assignment `NEEDS_CLARIFICATION`, and the response returns `clarificationQuestion`.

**Guidance JSON** (chat): `{ "mode": "QUESTION|HINT|FEEDBACK|CLARIFY|SAFETY", "hintLevel": 0-3, "message": "...", "studentNextAction": "...", "needsHumanHelp": false }`. `POST /steps/{id}/messages` answers `202 {jobId}` and works; the moderated tutor message is read from `GET /steps/{id}/messages`. `hintLevel` is the level of the hint (1-3, `null` for other messages). `hintsRequested` in the step, progress and statistics responses counts hints received, not buttons pressed.

Logical response states: `NEEDS_CLARIFICATION`, `ROADMAP_READY`, `GUIDANCE_READY`, `SAFETY_REDIRECT`, `TEMPORARY_UNAVAILABLE` (mapped to HTTP 503 + `code`).
