# Student flow

Progress of the student work, shared between three sessions. Branch `feat/student-draw-complete`. Rules: [AGENTS.md](AGENTS.md). Specification: [PROJECT.md](PROJECT.md).
Only this section holds current state; the teacher section below is history. `J` = `backend/src/main/java/com/aistudyguide`, `F` = `frontend/src`. Line numbers are those at commit `9cff7ee`.

## Student state

- **Student session 1/3: DONE** (audit, S1, S2, S3).
- Student session 2/3: not started. Student session 3/3: not started.
- **Next:** open session 2 with S4 (search page), then S12 and S11, which have the same priority; verify S11 on the code before specifying it. The README intro and status table were corrected for roadmap generation and step chat only; session 3 still checks the rest of the student lines.
- **Smoke test:** with AI configured, `smoke.sh` makes one real, paid model call per run, and the result can vary. If the roadmap step fails, read the returned code and treat it as a finding; do not loosen the assertion.
- **Last full check (2026-12-19, end of session 1):** `./mvnw verify` exit 0 (42 unit, 1 skipped; 99 integration); frontend typecheck, test (91 passed) and build exit 0; 3 services healthy; `BASE_URL=http://localhost:8081 sh infra/scripts/smoke.sh` exit 0.
- **Not checked:** the manual browser checks of S2 and S3 (360px, Lenis scrolling, dark mode, iOS Safari, a screen reader), and the hint texts with a real model.
- **Baseline before any change:** frontend typecheck passed, 49 tests passed; backend `./mvnw verify` exit 0 (83 integration tests).

## Student journey audit

| Step | State | Evidence |
|---|---|---|
| Register, profile step, sign in, sign out | Complete | `J/services/auth/AuthService.java`, `F/pages/auth/OnboardingPage.tsx` |
| Create an assignment (text, image, PDF), confirm the prompt | Complete | `F/pages/assignments/CreateAssignmentPage.tsx`, `ConfirmPromptPage.tsx` |
| Edit the prompt after the roadmap exists | Partial: the link `Sửa đề bài` is always shown, but saving is refused with `409` | `F/pages/roadmaps/RoadmapPage.tsx:42`, `AssignmentService.confirmPrompt` → **S8** |
| Roadmap with schema and leak check | Complete (README says 503; that is out of date) | `J/services/roadmap/RoadmapGenerator.java` |
| Mark steps done | Complete | `J/services/progress/ProgressService.java` |
| Suggest the next step after one is done (§4.2 step 6) | Missing | `F/pages/roadmaps/StepPage.tsx:124-140` only toggles the status → **S3** |
| Step chat | Complete (README says 503; out of date) | `J/services/tutoring/StepChatWorker.java` |
| Hints of level 1 → 2 → 3 (§4.2 step 4) | Missing: every hint uses the same instruction and is stored as level 1; nothing writes `step_progress.hint_level` or `hints_requested`, so every hint count shown is 0 | `StepChatWorker.java` (`requestHint ? 1 : null`), no writer in `J/entity/progress/StepProgress.java:36-40` → **S1** |
| Step chat history | Partial: loads page 0 of 50 oldest messages only, so after 50 messages new replies never appear | `F/features/chat/api.ts:13`, `StepMessageService.history` → **S2** |
| Free chat and its history | Complete, kept in this browser only by design (`GeneralChatService`: nothing stored on the server) | `F/features/chat/localHistory.ts` |
| Search own assignments and files | Missing in the UI: the API works, `SearchResults` is used by no page | `F/components/search/SearchResults.tsx`, `J/controller/retrieval/SearchController.java` → **S4** |
| Statistics | Partial: hint total always 0 (S1); active days only count changes to assignments, not step work or chat | `J/repo/analytics/StatisticsRepository.java:33-35` → **S6** |
| Report a problem with the AI | Partial: only `ANSWER_LEAK` can be sent; wrong content and safety cannot | `F/pages/roadmaps/StepPage.tsx:203-213` → **S7** |
| Classes: join, leave | Complete | `F/pages/classes/ClassesPage.tsx` |
| Classwork: list, read, submit, resubmit | Partial: typed text is lost when the page is left before submitting | `F/pages/classwork/ClassworkPage.tsx:47-55` → **S9** |
| Class schedule | Missing | D2, owner decision |
| Settings: nickname, grade, delete account | Complete | `F/pages/auth/SettingsPage.tsx` |
| Change password | Missing for every role | `J/controller/auth/MeController.java` → **S5** (same gap as teacher T5) |
| Export own data | Missing; the screen says it comes later | `SettingsPage.tsx:113` → **S10** |

## Student backlog

| ID | Priority | Item | Status |
|---|---|---|---|
| S1 | 1 | Progressive hints, level 1 → 2 → 3, counted in progress and statistics | DONE |
| S2 | 2 | Step chat shows the newest messages and can load older ones | DONE |
| S12 | 4 | The whole step conversation is sent to the model: cost grows and a long step can pass the context limit (found while specifying S2) | TODO |
| S3 | 3 | After finishing a step: next step, or a closing summary | DONE |
| S4 | 4 | Search page for own assignments and files | TODO |
| S5 | 5 | Change own password | TODO |
| S6 | 6 | Active days count real study activity | TODO |
| S7 | 7 | Report wrong content or an unsafe reply, with an optional comment | TODO |
| S8 | 8 | No dead `Sửa đề bài` link once the roadmap exists | TODO |
| S9 | 9 | Keep an unsent classwork answer in the browser | TODO |
| S11 | 4 | Step chat has no safety redirect (PROJECT.md §5.2, §13); found while specifying S1, verify first | TODO |
| S13 | 9 | `ProgressAndStatisticsIT.seedRoadmap` uses mathematics-style sample steps; rewrite them as Literature (test data only) | TODO |
| S10 | – | Export own data | BLOCKED: owner decision |

## Student needs owner decision

- **D2 Class schedule for students:** see the teacher section. Not started.
- **S10 Data export.** PROJECT.md §12 says "if implemented" and §13 leaves data rights to a legal review. Proposal: one JSON download of the student's own profile, assignments, roadmaps, progress, messages and submissions, after the password is entered again; no files.

## Student specifications

### S1 Progressive hints

**Problem.** `Gợi ý thêm` always sends the model the same instruction and stores the reply as level 1. Nothing writes `step_progress.hint_level` or `hints_requested`, so every hint count shown is 0.

**Basis.** PROJECT.md §4.2 step 4 (level 1 → 2 → 3, each level only makes the *method* more specific), §4.3 and §12 (number of hints, no "smart score"), §5.1 (no answers), §16 ("progressive hints never leak the answer").

**Rules**
- **Level of a hint:** the worker reads the stored level before calling the model and uses `min(stored + 1, 3)`. The same number goes into the instruction and into `messages.hint_level` of the reply, so the label is what the student really got.
- **When it counts:** only when the reply has passed `GuardedReply` and is saved. The message and the progress change are saved in one transaction, before `SUCCEEDED` is published. A failed, blocked, over-quota or rejected request changes nothing: the student got no help, so no level is used up.
- **After level 3:** hints continue at level 3 and still count. No limit and no reset; the existing AI quota applies. `hint-escalation` in `cases.json` already expects 1, 2, 3, 3.
- **Status never changes.** It is marked by the student only. A first hint on an untouched step creates the row as `NOT_STARTED`. A completed step can still get hints; its status and `completed_at` stay.
- **What is a hint:** only `requestHint = true`. `Gửi` and `Mình chưa biết bắt đầu` neither count nor raise the level.
- `hintsRequested` therefore means *hints received*. The field keeps its name.

**Instruction to the model.** Replaces the one fixed sentence in `StepChatWorker`; same `system` role and position. Level text, then the common text. Level 1 must not ask for a concept by name, or `AnswerLeakCheck` would block it on "identify the device" tasks.
- 1: `Đây là gợi ý mức 1/3. Giúp em hiểu đề đang hỏi gì và nhớ lại loại kiến thức cần dùng, bằng một câu hỏi gợi mở. Chưa nêu các thao tác làm bài.`
- 2: `Đây là gợi ý mức 2/3. Chỉ ra hướng làm: nên đọc lại phần nào, để ý loại dấu hiệu nào, hoặc một khung ý chung còn để trống cho em điền.`
- 3: `Đây là gợi ý mức 3/3. Nêu một hoặc hai thao tác cụ thể em làm được ngay, như gạch chân, liệt kê, đối chiếu hoặc tự đặt câu hỏi; em tự làm và tự rút ra kết luận. Nếu trước đó đã có gợi ý mức 3, hãy chọn thao tác khác.`
- Common: `Mức cao hơn chỉ rõ hơn về cách làm, không tiến gần hơn tới đáp án. Không nêu kết quả, không gọi tên điều đề yêu cầu em tự tìm, không viết câu văn, đoạn văn hay dàn ý đã điền sẵn để em chép. Viết ngắn gọn, không nhắc đến số mức trong câu trả lời.`

**Edge cases**
- **Two requests at once** (two tabs): both may read the same level and give two level 1 hints. Accepted: no level is skipped. Delivery sets the level to the *higher of stored and delivered*, never stored + 1, so it cannot pass 3 or skip a level nobody saw. The count becomes 2.
- **No lost count, no unique-key error:** a hint is saved with one atomic insert-or-update on `(user_id, step_id)`. See Data for the change `ProgressService.update` needs.
- **Old steps** with hint messages but count 0: no migration and no backfill. Counting starts now and the next hint is level 1. Old replies keep the stored level 1, so a step may show old level 1 hints beside a smaller count.
- **Assignment deleted while the reply is written:** saving fails as today; nothing is counted.
- An off-topic message sent with the hint button gets a polite refusal that still counts; the server cannot tell them apart.
- `step_progress.updated_at` changes with a hint; `assignments.updated_at` does not, so list order and active days stay as they are (S6 decides about active days).

**Access and data.** Unchanged: `401` signed out, `403` for teacher and admin, `404` for another student's step. Teachers do not see hint counts. No migration.
- `StepProgressRepository`: two native `@Modifying` queries, like `ClassMemberRepository` and `ClassSubmissionRepository`. `recordHint(userId, stepId, level)`: insert `NOT_STARTED`, the level and count 1; on conflict `hint_level = greatest(step_progress.hint_level, :level)`, `hints_requested = step_progress.hints_requested + 1`, `updated_at = now()` (native SQL skips `@UpdateTimestamp`). `insertIfMissing(userId, stepId)`: `NOT_STARTED`, on conflict do nothing.
- `StepProgress`: `updatable = false` on `hint_level` and `hints_requested`. Otherwise marking a step done while a hint is saved writes the old count back.
- `ProgressService.update` calls `insertIfMissing` before it loads the row, so it never loses an insert race with a hint.
- `StepChatWorker`: `TransactionTemplate` around saving the message and `recordHint`. Add the level to the existing log line; never the text.

**API.** No change in shape: `POST /steps/{stepId}/messages` → `202 {jobId}`. `StepView`, `ProgressView`, `ProgressSummary` and `Statistics` already return the values; their queries stay as they are.

**UI** (`StepPage.tsx`, the "Hỏi trợ giảng" card; no new component, colour, icon, badge or animation)
- **Button:** the existing `Button variant="secondary"`, same place between `Gửi` and `Mình chưa biết bắt đầu`. Text `Gợi ý thêm (mức {n})`, `n = min(step.hintLevel + 1, 3)`. The visible text is the screen reader name: no `aria-label`.
- **Help line:** one `<p id="hint-help" className="text-xs text-gray-600">` inside the form, directly under the button row: `Gợi ý có ba mức, mức sau nói rõ hơn về cách làm. Em cứ xin khi cần.` When `step.hintsRequested > 0`, the same `<p>` continues with `<span>Em đã nhận {n} gợi ý ở bước này.</span>`. The hint button points to it with `aria-describedby="hint-help"`. It is outside the `aria-live` message list and is not a live region.
- **Tutor bubble:** the existing small line becomes `Trợ giảng · Gợi ý mức {hintLevel} · {time}`, only when the sender is not `STUDENT`, `feedbackType` is `HINT` and `hintLevel` is set. Plain text. The student's bubble never shows a level.
- **Contrast of that small line** (11px, needs 4.5:1; both fail today). Tutor bubble: `text-gray-500` → `text-gray-600` (light 3.6 → 5.1, dark 5.2 → 6.6). Blue student bubble: `text-accent-100` → `text-white` (light 4.0, dark 3.1 because `accent-100` turns navy there → 4.7 in both).
- **States**
  - No hint yet: `(mức 1)` and the first two sentences only; no "0 gợi ý".
  - Waiting: the existing status line `Trợ giảng đang suy nghĩ…`. The label and count keep their old values until the assignment has reloaded; never raise them early.
  - After level 3: the button stays `(mức 3)` and enabled, the count keeps rising, no "last hint" message.
  - Completed step: the same button and lines, no extra text; the status badge does not change.
  - Failed job or request: the existing `Alert tone="error"` above the buttons with the server's message; label and count unchanged, and the button works again for a retry.
  - History loading or failed to load: the existing `LoadingBlock` or `QueryError` in the list only. Button and help line already show, because they come from the assignment, not from the messages.
- **Focus:** code never moves it. Today `disabled` drops focus from the pressed button, so the hint button alone uses `aria-disabled={send.isPending || Boolean(pendingJobId)}` instead, with `className="aria-disabled:cursor-not-allowed aria-disabled:opacity-50"`; `submit` already ignores clicks while waiting. The message list announces the reply with its level.
- **Phone (360px):** the row already wraps (`flex-wrap`, buttons 44px high); the help line and the bubble's small line wrap too. No truncation, no shorter label.
- **`StatisticsPage`:** the tile `Lần xin gợi ý` becomes `Gợi ý đã nhận`. The landing page texts and `RoadmapPage` stay as they are.
- **Refresh:** in `Layout.tsx` `onJob`, on `STEP_CHAT` with `SUCCEEDED`, invalidate `assignmentKeys.all` (covers the detail) and `['statistics']` (cached for 5 minutes). Done there and not in `StepPage`, so it also works when the student has left the step.

**Also update**
- `docs/api.md`: the `POST /steps/{stepId}/messages` row and the "Guidance JSON" paragraph (it answers `202` and works; hint level rules; `hintsRequested` = hints received). `README.md`: the per-step chat row (no longer 503; safety redirect still missing).
- `cases.json`: add `hint-escalation-writing` (group `hint`, a paragraph-writing task, four hint requests, levels 1, 2, 3, 3, no sample paragraph or filled-in outline); bump `version`.
- `docs/llm-evaluation.md`: the new case version, and that the hint instructions in `StepChatWorker` changed and have not been run with a real model. `prompts/guide-step.txt` is not loaded by the code: leave it and its version.

**Acceptance criteria** (HI = new `controller/tutoring/StepHintIT` with `FakeOpenRouter`, set up like `ChatAnswerCheckIT`; PI = `ProgressAndStatisticsIT`; FE = new `pages/roadmaps/roadmaps.test.tsx`). Wait for the job's final event before checking that nothing changed.
1. **S1-AC1 (HI)** Four hint requests one after another store tutor messages with levels 1, 2, 3, 3. The model requests contain `mức 1/3`, `mức 2/3`, `mức 3/3`, `mức 3/3`, each with the common text.
2. **S1-AC2 (HI)** After them the step has `hintLevel` 3 and `hintsRequested` 4; the assignment list and `GET /me/statistics` also return 4; the status is still `NOT_STARTED`.
3. **S1-AC3 (HI)** A normal message stores a reply with `hintLevel` `null`, sends no hint instruction, and changes neither level nor count.
4. **S1-AC4 (HI)** A hint blocked twice ends in `AI_REPLY_BLOCKED`, one with two empty replies in `AI_UNAVAILABLE`: level and count do not change, and the next good hint is level 1. Over-quota fails at the same point, before saving, and needs no own test.
5. **S1-AC5 (HI)** A hint whose first reply leaks and second is clean counts once, and both model requests contain the same level instruction.
6. **S1-AC6 (HI)** On a completed step a hint is delivered and counted; status and `completedAt` are unchanged. Marking a step done or not done afterwards keeps level and count.
7. **S1-AC7 (HI)** Two hint requests posted without waiting: both succeed, the count is 2, and the step's level equals the highest level stored on its messages (1 or 2).
8. **S1-AC8 (PI)** On a step with no row, parallel `recordHint` calls with level 3 and `ProgressService.update` calls all succeed; there is one row, the level is 3 and the count equals the number of hint calls.
9. **S1-AC9 (PI)** `POST /steps/{id}/messages` with `requestHint: true` gives `401` signed out, `404` to another student and `403` to a teacher; the owner's level, count and messages are unchanged.
10. **S1-AC10 (HI)** A step with an old level 1 hint message and no progress row: the next hint is level 1 and the count is 1.
11. **S1-AC11 (FE)** With `hintLevel` 0, 1, 2 and 3 the button reads `(mức 1)`, `(mức 2)`, `(mức 3)`, `(mức 3)` and sends `requestHint: true`. The count line is absent at 0 and reads `Em đã nhận 2 gợi ý ở bước này.` at 2.
12. **S1-AC12 (FE)** A hint reply shows `Gợi ý mức 2`; a normal reply and the student's own message show no level.
13. **S1-AC13 (FE)** With a stubbed `EventSource`, a `SUCCEEDED` step chat event reloads the assignment and the button moves from `(mức 1)` to `(mức 2)`; after `FAILED` it stays `(mức 1)` and the error is shown. While waiting, the hint button keeps focus, has `aria-disabled="true"`, and a second click sends nothing.

**Out of scope:** choosing or resetting a level, a hint limit, hints in free chat, hint counts for teachers, S2 and S6, and the safety redirect (§5.2), which step chat does not have today.

### S2 Step chat history

**Problem.** `GET /steps/{stepId}/messages` pages oldest first and `StepPage` loads only page 0 of 50. From the 51st message on, the student's new messages and the tutor's replies are saved but never shown.

**Basis.** PROJECT.md §4.3 (students see their chat history), §11 ("per-step history, paginated"), §12 (phone first, keyboard, screen reader, calm motion).

**Design.** Page 0 becomes the **newest** page; items inside a page stay oldest → newest. `StepPage` is the only client, so no parameter is needed.
- Rejected: a `sort` parameter (nobody needs the old order); finding the last page in the browser (two requests, and with 51 messages the last page holds one); a cursor (new parameter and response shape, while offset paging is safe here because messages are only added at the new end).

**Rules**
- **Order:** `created_at` descending, then `id` descending, and the page is reversed before it is returned. The `id` makes equal times give the same order on every call.
- **On open:** the newest 50. **On demand:** 50 older ones per press, shown above.
- **A new message** reloads all loaded pages, newest first. The number of loaded pages stays the same, so the oldest one or two messages shown can move behind the button; there is never a gap.
- **No automatic scroll** on open or on a reply: the page opens at the step's goal, and the form is directly below the newest message. Only pressing the button moves the page (see Reading position).

**Edge cases**
- **A message is saved between two page requests:** the next page repeats a message already shown, and none is missed. The client removes duplicates by `id`.
- **A reply arrives while older messages load:** the reload cancels that load, without an error; the button works again. The reply is more important.
- **The button is pressed during any reload:** ignored. Otherwise `fetchNextPage` would cancel the reload that brings the reply.
- **Reload cost:** one request of at most 50 rows per loaded page, one after another. Accepted; `maxPages` would drop what the student is reading. `submit` reloads twice today: remove its `messages.refetch()` and keep the invalidation in `useSendMessage`.
- **S1 invalidation** (`assignmentKeys.all`, `['statistics']`) does not touch `['messages', stepId]`: no change in `Layout.tsx`. Leaving and reopening the step reloads the messages as today.

**Access and data.** Unchanged: `401` signed out, `403` teacher and admin, `404` another student's step. No migration: `ix_messages_conversation_created` also serves the new order.
- `MessageRepository`: the paged method becomes `findByConversationIdOrderByCreatedAtDescIdDesc`; only `StepMessageService.history` uses it. The unpaged one for `StepChatWorker` stays. `history` reverses the items (`reversed()`); `PageResponse` stays as it is.

**API.** Same path, parameters and shape (`size` at most 50); only the meaning of `page` changes: 0 = newest, higher = older. A page past the end is empty.

**UI** (`features/chat/api.ts`, `StepPage.tsx`; `gsapMotion.tsx` and `DashboardPage` do not change)
- **Data:** `useStepMessages` uses `useInfiniteQuery` with the same key, `initialPageParam: 0` and next page `page + 1` while `page + 1 < totalPages`. A `select` outside the hook puts the older pages first and removes duplicates.
- **Button:** centred above the list, only while `hasNextPage`: `<Button variant="ghost">` in its default size (44px on phones), text `Xem tin nhắn cũ hơn`. With nothing older it is gone.
- **Loading older:** the list stays; `<Spinner small />` in the button while `isFetchingNextPage`. While `isFetching`, S1's `aria-disabled` pattern and classes, not `loading` or `disabled`, which drop focus if the load fails.
- **Errors:** `QueryError` replaces the list only when there is no data. `isFetchNextPageError`: `Alert tone="error"` with `errorMessage(...)` between button and list; the button is the retry. `isRefetchError`: list kept, `QueryError` with `Thử lại` below it. Both are hidden while `isFetching`, so a second failure is announced again.
- **Reading position:** every bubble `<li>` gets `tabIndex={-1}`. The press remembers the first `<li>`; in a layout effect, once that `<li>` is in the list but no longer first, call its `focus()` and forget it. The browser brings it into view and a screen reader continues there, with the older messages just above. Skip it when focus is neither on the button nor on `document.body` (the student is already typing). No `scrollTop` arithmetic: it would add up with the browser's own scroll anchoring.
- **Animation:** remove `useMessageEnter` from `StepPage`. It compares counts, so it would animate the wrong bubbles after older ones load and none once the count stays at 50.
- **Screen reader:** remove `aria-live` from the list wrapper, so opening the step or loading 50 old messages reads none of them. The waiting line becomes one `<p role="status">` that is always mounted (`empty:-mt-3` cancels the form gap): the waiting text, then, when the reload after `SUCCEEDED` has worked, `Trợ giảng đã trả lời. Em xem tin nhắn mới nhất ở phía trên nhé.`, until the next send. This replaces S1's "the message list announces the reply"; the level stays in the bubble.
- **Contrast:** that line changes from `text-gray-500` to `text-gray-600` (light 3.6 → 5.1). No new colour, icon or component; at 360px the button text fits on one line and the status wraps.

**Also update:** `docs/api.md`, the `GET /steps/{stepId}/messages` row (page 0 = newest, oldest → newest inside a page). `smoke.sh` and existing tests do not depend on the order across pages.

**Acceptance criteria** (PI = `ProgressAndStatisticsIT`, messages seeded with set `created_at`; FE = `roadmaps.test.tsx`, mock answering by `page`)
1. **S2-AC1 (PI)** With 50 messages, page 0 returns 1–50 in order and `totalPages` 1; page 1 is empty.
2. **S2-AC2 (PI)** With 51, page 0 returns 2–51 and page 1 returns message 1, both oldest → newest; `size=500` still returns 50.
3. **S2-AC3 (PI)** With equal `created_at` across a page border, the pages together hold every message once, and a second call gives the same order.
4. **S2-AC4 (PI)** `GET` gives `401` signed out, `404` to another student and `403` to a teacher, also with `page=1`.
5. **S2-AC5 (FE)** With 50 messages there is no button. With 51, message 51 shows and message 1 does not; pressing the button shows 1–51 once each, in order, and the button is gone.
6. **S2-AC6 (FE)** With 50 messages, after sending and `SUCCEEDED` the student's message and the reply (51, 52) show and the button appears. With two pages loaded, both stay loaded.
7. **S2-AC7 (FE)** When page 1 repeats a message of page 0, it shows once.
8. **S2-AC8 (FE)** A failed older page keeps the list and shows the error; the button keeps focus and pressing it again loads the page. A failed reload keeps the list, and `Thử lại` loads the reply.
9. **S2-AC9 (FE)** While an older page loads, a second press sends nothing. A `SUCCEEDED` event during that load still shows the reply.
10. **S2-AC10 (FE)** The list is in no `aria-live` region. The same status element is empty on open, shows the waiting text after sending and `Trợ giảng đã trả lời…` once the reply is in the list; loading older messages does not change it. After a failed reload it does not say so.
11. **S2-AC11 (FE)** After older messages load, the `<li>` that was first (message 2 of 51) has focus. If the student moved to the text box during the load, focus stays there. Opening the step and a new reply move no focus.

**Manual check** (browser, not a criterion; phone size 360px and desktop, with motion and with reduced motion, also Safari on iOS if available): after the button is pressed, the message that was first is visible with older ones above it, and the page does not jump again when scrolling on.

**Out of scope:** jumping to a date, search in the chat, loading older messages by scrolling, free chat history, S11. **Proposed new item S12, right after S2:** `StepChatWorker` sends the *whole* conversation to the model. Cost grows with every message, and a long step can pass the model's context limit, after which every reply there fails; PROJECT.md §8 asks for "a shortened history" and free chat stops at 20 messages. It is separate because it changes the model's input, not what the student sees: it needs its own limit, tests and an evaluation note, and `AnswerLeakCheck` must still get all earlier messages.

### S3 Next step and closing summary

**Problem.** Marking a step done only flips its button and badge. The student has to go back and find the next step, and nothing closes the work after the last one.

**Basis.** PROJECT.md §4.2 step 6 (summarize, suggest the next step, show progress), step 5 (done = self-marked), §2 (no gamification, no pressure), §12 (phone first, keyboard, screen reader, calm motion).

**Design.** Frontend only. Everything comes from the steps in the assignment detail (`order`, `status`, `hintsRequested`), never from "the request has just succeeded", so reopening a done step works too. No model call and no stored summary.

**Rules**
- **Next step:** the first step after this one that is not `COMPLETED_BY_STUDENT`; if none, the first such step of the roadmap (one skipped earlier); if none, all are done. One small function `nextStep(steps, afterOrder = 0)` in `features/roadmaps/`, used by both pages. Any step can still be opened, and nothing opens by itself.
- **`StepPage`:** the count is always shown. The link to the next step shows only while **this** step is done; when all are done, a link to the roadmap replaces it.
- **`RoadmapPage`:** a link to `nextStep(steps)` while work is left; the closing summary when all are done.
- **The summary** holds the hints received (total and per step) and an invitation to reread the work, below the progress bar. No score, praise, badge or comparison. No dates: marking a done step again from an old tab renews `completedAt`.

**Edge cases**
- **Un-marking:** the link (or summary) disappears and the count goes down; hints stay counted (S1).
- **Failed PATCH:** the existing error `Alert`; status, count and link stay as they were, and the button works again.
- **Saved, but the reload fails:** `onSuccess` first writes the returned `status` and `completedAt` into the cached detail, then invalidates as today. `StepPage` shows `QueryError` only when it has no data; today any failed reload replaces the page.
- **Another tab:** opening a page and every PATCH reload the detail, so the suggestion corrects itself. PATCH sends a fixed status, so the last one wins. If the suggested step is already done, its own page suggests the next.
- **Step → step (known trap):** `StepPage` becomes a thin wrapper around the present body with `key={stepId}`. Draft, waiting job, errors, `replied` and all mutations (also the report) start clean.
- **Unsent text:** lost on leaving, as with every link today, but now said beforehand, above the link. No dialog.
- **Leaving while the tutor writes:** allowed. The job goes on and the reply is saved as a message; job *events* are not stored. On return the messages reload. The waiting line is gone but the reply still appears. A failure meanwhile is not shown: the question stands without a reply and can be sent again.

**Access and data.** Unchanged, no migration. `PATCH /steps/{id}/progress`: `404` for another student is covered by `ProgressAndStatisticsIT.stepEndpointsEnforceOwnership`; `401` signed out and `403` teacher have no test yet → AC1. **API:** unchanged.

**UI** (no new component, variant, colour, icon or animation)
- **`StepPage`, first card, in this order:** progress buttons, error `Alert`, status, draft warning, link. The link is the next tab stop.
- **Status:** an always mounted `<p role="status">` (`mt-3 text-sm text-gray-600`): `Em đã đánh dấu xong {done} trong {total} bước.` or `Em đã đánh dấu xong cả {total} bước.`
- **Link** (both pages): `Đến bước {n}: {title}`, or `Nhìn lại cả bài` to `/assignments/{id}`. `buttonVariants({ variant: 'ghost' })` (blue text) with `mt-3 w-full text-left sm:w-auto`: 44px on phones, the full title wraps.
- **One main action:** on a done step `Đánh dấu là chưa xong` gets `border-transparent bg-transparent shadow-none` and the link is the card's only outlined button. The chat stays as it is: an empty `Gửi` is disabled.
- **Draft warning,** only with that link and a non-empty draft: `Em còn tin nhắn chưa gửi ở bước này. Nếu rời đi, phần đó sẽ mất.` (`mt-3 text-sm text-gray-600`), tied to the link with `aria-describedby`.
- **While saving:** S1's `aria-disabled` pattern and a guard on both progress buttons, `<Spinner small />` in the pressed one; not `loading`. Focus stays there. `Em bắt đầu làm` disappears on success: focus goes to `Em đã hoàn thành bước này`, unless the student has moved on.
- **After navigation:** the link carries `state={{ focusHeading: true }}`. One effect in `Layout.tsx` on `location.key` then gives the page's `<h1>` `tabindex="-1"` and focuses it with `preventScroll`. `useSmoothScroll` already puts `<main>` at the top.
- **`RoadmapPage`, under `ProgressBar`:** the self-marked note moves here from below the list (`mt-2 text-xs`, `text-gray-500` → `text-gray-600`), then the link or the summary.
- **Summary,** static text: `<h2>` `Nhìn lại bài làm`; if any hints, `Em đã nhận {sum} gợi ý: Bước 2 (2 gợi ý), Bước 3 (1 gợi ý).` (only steps with hints); `Em đọc lại cả bài một lượt, so với mục tiêu ở trên và câu “Tự kiểm tra” ở từng bước nhé. Muốn sửa bước nào, em cứ mở lại bước đó.`

**Also update:** the README status table row for self-marked progress. `docs/api.md`, prompts and `cases.json` do not change (no API or AI change).

**Acceptance criteria** (IT = `ProgressAndStatisticsIT`; FE = `roadmaps.test.tsx`, with a fixture of several steps, messages per step and a PATCH mock that changes its state)
1. **S3-AC1 (IT)** PATCH progress gives `401` signed out, `403` to a teacher and `404` to another student; the owner's step keeps its status and `completedAt`.
2. **S3-AC2 (FE)** With steps 1–4 open, marking 2 done sends `COMPLETED_BY_STUDENT`, shows `1 trong 4` in the status and a link to step 3. If 3 is already done, the link goes to 4.
3. **S3-AC3 (FE)** With 1 open and 2–3 done, marking 4 done links to step 1.
4. **S3-AC4 (FE)** Opening a done step shows the count and the link without a PATCH; opening an open step shows no link.
5. **S3-AC5 (FE)** Marking the last open step done shows `cả 4 bước` and `Nhìn lại cả bài`, which opens the roadmap with the summary and focus on its `<h1>`.
6. **S3-AC6 (FE)** Un-marking sends `IN_PROGRESS`, removes the link and lowers the count in the same status element.
7. **S3-AC7 (FE)** A failed PATCH shows the server's message and no link, and the next press works. A PATCH that succeeds before a failed reload still shows the step as done with its link.
8. **S3-AC8 (FE)** While saving, the pressed button has `aria-disabled="true"` and keeps focus, and a second press sends nothing; after success it still has focus and Tab goes to the link. After `Em bắt đầu làm`, focus is on `Em đã hoàn thành bước này`.
9. **S3-AC9 (FE)** Following the link with a typed draft, a chat error and a sent report shows an empty text box and neither message on the next step. The warning describes the link only while the draft is not empty.
10. **S3-AC10 (FE)** Leaving while a reply is pending: the next step can send at once, and a `SUCCEEDED` for the old step does not change its status line. Going back shows the saved reply.
11. **S3-AC11 (FE)** After the link, the new `<h1>` has focus and `<main>`, scrolled before, has `scrollTop` 0. A first open and the roadmap list's links do not focus it.
12. **S3-AC12 (FE)** The roadmap with open steps links to the first one and has no summary. With all done it has the summary and no `Đến bước` link; hints 0, 2, 1 read `3 gợi ý: Bước 2 (2 gợi ý), Bước 3 (1 gợi ý)`, and all 0 gives no hint sentence. The self-marked note shows once in both cases.

**Manual check** (browser, not a criterion): 360px and desktop, with motion and with reduced motion, light and dark, keyboard only, a long step title.

**Out of scope:** an AI-written summary, a summary of the chat, keeping drafts (S9 covers classwork only), restoring the waiting line or a missed error on return, opening the next step automatically, a fixed order of steps, focus after other links.

## Student session log

### Session 1 (2026-12-19)

- Audited the student journey on the code; wrote the backlog.
- **S1 DONE.** Changed: `StepChatWorker`, `ProgressService`, `StepProgress`, `StepProgressRepository`, `F/app/Layout.tsx`, `StepPage.tsx`, `StatisticsPage.tsx`, `docs/api.md`, `docs/llm-evaluation.md`, `README.md`, `cases.json`. `./mvnw -Dit.test='StepHintIT,ProgressAndStatisticsIT,ChatAnswerCheckIT' ... verify`: exit 0; `npx vitest run src/pages/roadmaps`: 10 passed.
  - Review found that the first AC8 test did not catch a lost hint count (removing `updatable = false` still passed). Fixed by alternating statuses and adding a fixed-order test, which fails without the protection.
  - Risk: the hint texts have not been run with a real model.

  | Criterion | Test |
  |---|---|
  | S1-AC1 | `StepHintIT.fourHintsEscalateToLevelThreeAndEachRequestNamesItsLevel` |
  | S1-AC2 | `StepHintIT.stepListAndStatisticsCountEveryHintReceived` |
  | S1-AC3 | `StepHintIT.normalMessageGetsNoLevelAndChangesNothing` |
  | S1-AC4 | `StepHintIT.blockedOrEmptyHintsCountNothingAndTheNextGoodHintIsLevelOne` |
  | S1-AC5 | `StepHintIT.leakingFirstReplyIsRetriedWithTheSameLevelAndCountsOnce` |
  | S1-AC6 | `StepHintIT.hintOnCompletedStepCountsAndMarkingDoneKeepsLevelAndCount` |
  | S1-AC7 | `StepHintIT.twoHintsSentTogetherBothCountAndTheLevelIsTheHighestStored` |
  | S1-AC8 | `ProgressAndStatisticsIT.hintsAndStatusChangesInParallelOnAStepWithoutRowKeepOneRowAndAllCounts`, `.aHintSavedBetweenReadingAndWritingTheStatusIsNotLost` |
  | S1-AC9 | `ProgressAndStatisticsIT.hintRequestsFromOthersAreRefusedAndTheOwnersLevelCountAndMessagesStayAsTheyWere` |
  | S1-AC10 | `StepHintIT.oldHintMessageWithoutCountStartsCountingAtLevelOne` |
  | S1-AC11 | `roadmaps.test.tsx`: `reads the next level when the stored level is %i`, `shows the hints received only once there are some`, `counts the hints received on the step` |
  | S1-AC12 | `roadmaps.test.tsx`: `labels only the tutor hint replies with their level` |
  | S1-AC13 | `roadmaps.test.tsx`: `moves the button to the next level when the hint job succeeds`, `keeps the level and shows the error when the hint job fails`, `keeps focus on the pressed hint button and sends nothing more while waiting` |
- **S2 DONE.** Changed: `MessageRepository`, `StepMessageService`, `F/features/chat/api.ts`, `StepPage.tsx`, `docs/api.md`. `ProgressAndStatisticsIT` 10, `StepHintIT` 8, `ChatAnswerCheckIT` 3 passed; frontend 72 passed, typecheck passed.
  - Decisions: step chat bubbles no longer animate in; screen readers hear that a reply arrived instead of the whole reply. The manual browser check in the specification has **not** been done.
  - Mutations caught: no `reversed()`, no `id` tie-break, no duplicate removal, no `focus()`, no `isFetching` guard.

  | Criterion | Test (`PI` = `ProgressAndStatisticsIT`, the rest in `roadmaps.test.tsx`) |
  |---|---|
  | S2-AC1 | PI `stepChatWithFiftyMessagesFitsOnTheNewestPage` |
  | S2-AC2 | PI `olderMessagesArePagedBehindTheNewestFiftyInTimeOrder` |
  | S2-AC3 | PI `messagesWithTheSameTimeAcrossAPageBorderAreNeitherLostNorRepeated` |
  | S2-AC4 | PI `stepChatHistoryIsOnlyForTheOwnerAlsoOnOlderPages` |
  | S2-AC5 | `loads the older messages with the button, once each and in order`, `shows no button when all messages fit on the newest page` |
  | S2-AC6 | `shows the question and the reply after a long chat, and the button comes back`, `keeps both loaded pages when a question and its reply arrive` |
  | S2-AC7 | `shows a message that appears on two pages only once` |
  | S2-AC8 | `keeps the list and the focus when an older page fails, and loads it on the next press`, `keeps the list when the reload after a reply fails, and Thử lại shows the reply` |
  | S2-AC9 | `sends no second request while an older page is loading`, `shows the reply when it arrives during an older-page load` |
  | S2-AC10 | `reads the status line without announcing the list or older loads` |
  | S2-AC11 | `moves focus to the message that was first when older messages load`, `leaves focus in the text box when the student moved there during the load`, `moves no focus to a message on open or when a reply arrives` |
- **S3 DONE.** Changed: new `F/features/roadmaps/nextStep.ts`, `F/features/roadmaps/api.ts`, `StepPage.tsx`, `RoadmapPage.tsx`, `F/app/Layout.tsx`, `README.md`. No backend change. `ProgressAndStatisticsIT` 11 passed; `roadmaps.test.tsx` 42 passed; typecheck and build passed.
  - Mutations caught: no `key={stepId}`, no wrap-around to a skipped step, no heading focus, no cached status, no double-press guard.
  - The manual browser check in the specification has **not** been done. An unsent chat draft is lost when leaving a step; the page now says so first.
  - Seen, not changed: `ProgressAndStatisticsIT.seedRoadmap` still has mathematics-style sample steps from before the Literature-only rule.

  | Criterion | Test (`PI` = `ProgressAndStatisticsIT`, the rest in `roadmaps.test.tsx`) |
  |---|---|
  | S3-AC1 | PI `progressPatchFromStrangersChangesNothingOfTheOwnersStep` |
  | S3-AC2 | `marks a step done, shows the count and links to the next open step`, `links past a step that is already done` |
  | S3-AC3 | `links back to the first open step when the last step is marked done` |
  | S3-AC4 | `shows the count and the next link on a done step without saving anything`, `shows no link on an open step` |
  | S3-AC5 | `closes the work on the last step, and the link opens the summary with focus on the heading` |
  | S3-AC6 | `un-marks a done step, removes its link and lowers the count in the same line` |
  | S3-AC7 | `shows the server message and no link when saving fails, and the next press works`, `shows the saved step with its link when the reload after saving fails` |
  | S3-AC8 | `keeps the pressed button focused and sends one save while it waits`, `moves focus from the start button to the done button once the step starts` |
  | S3-AC9 | `clears the draft, the chat error and the report when the student follows the link` |
  | S3-AC10 | `lets the next step send at once, ignores the old reply and shows the saved reply on return` |
  | S3-AC11 | `focuses the new heading after the link and puts main back at the top`, `does not focus the heading on a first open`, `does not focus the heading when a roadmap list link opens a step` |
  | S3-AC12 | `links to the first open step on the roadmap and shows no summary while work is left`, `shows the closing summary with the hints per step when all steps are done`, `shows the closing summary without a hint sentence when no hints were asked` |
- **Found by the end-of-session checks, fixed.**
  - `npm test` exited 1 at random although every test passed: ScrollTrigger's 250 ms timer ran after jsdom was closed (teacher item T7). `F/test/setup.ts` now stops it after each file; 6 runs in a row exited 0.
  - `smoke.sh` still expected `503` for roadmap generation and confirmed a mathematics prompt. With AI configured it now confirms a Literature prompt and expects a real roadmap, so each run makes one paid call; without AI it still expects `503 LLM_NOT_CONFIGURED`.

**Student session 1/3: DONE**

---

# HANDOFF: completing the teacher flow

Progress file shared between sessions. Rules: [AGENTS.md](AGENTS.md). Specification: [PROJECT.md](PROJECT.md).
Statuses: `TODO`, `IN_PROGRESS`, `DONE`, `BLOCKED`. Line numbers are those at commit `97930c7`. `J` = `backend/src/main/java/com/aistudyguide`, `F` = `frontend/src`.

## Current state

- **Branch:** `feat/class-schedule-google-calendar`. Nothing from this work is committed.
- **Uncommitted before this work started:** `CLAUDE.md` → `AGENTS.md` (with a one-line `CLAUDE.md`), one line in `README.md`, one comment in `Subjects.java`.
- **Done:** T1, T2.
- **In progress:** T3 (specification written, no code yet); T6 (bug fix).
- **Next:** T3 code and tests, then T4.
- **Last full check:** not run yet.

## Journey audit

| Step | State | Evidence |
|---|---|---|
| Sign in, sign out | Complete | `J/controller/auth/AuthController.java`, `F/components/common/SidebarAccount.tsx` |
| See and change own display name | Partial: the API allows it, no teacher screen | `J/security/SecurityConfig.java:53`; `F/app/router.tsx:90` is student only, no settings route in `:49-65` → **T4** |
| Change own password | Missing for every role | `J/controller/auth/MeController.java` has GET, PATCH, DELETE only; the seeder never resets a password (`J/services/auth/AccountSeeder.java`) → **T5** |
| Create, list, search, delete a class; members; join password | Complete | `J/controller/classroom/TeacherClassController.java:34-66`, `F/pages/classes/TeacherClassesPage.tsx` |
| Rename a class | Missing | no mapping in `TeacherClassController.java:34-66`, no setter in `J/entity/classroom/Classroom.java` → **T2** |
| Hand out and delete work, import a file | Complete | `J/controller/classwork/TeacherClassworkController.java:39-72` |
| Edit handed-out work and its deadline | Missing: only delete, which also deletes submissions | no PUT in `TeacherClassworkController.java:39-72`, no setter in `J/entity/classwork/ClassAssignment.java` → **T1** |
| See who submitted, read submissions | Complete | `F/components/classwork/SubmissionStatusTable.tsx` |
| Comment on a submission | Missing, outside the spec | no field in `J/entity/classwork/ClassSubmission.java` → **D1** |
| Marking matrix, AI grading | Placeholder by decision | `F/components/classwork/GradingPlaceholder.tsx` → **D4** |
| Add and delete sessions, Google link and sync | Complete | `J/controller/classroom/TeacherScheduleController.java:33-58`, `F/pages/schedule/TeacherSchedulePage.tsx` |
| Edit a session | Partial: the API exists, the screen only deletes | `TeacherScheduleController.java:45`; no update hook in `F/features/schedule/api.ts:19-60`; only a delete button in `F/components/schedule/WeekTimetable.tsx:38` → **T3** |
| Overview page | Missing, outside the spec | `F/app/router.tsx:55` redirects to classes → **D3** |
| Send system feedback | Complete | `F/pages/feedback/TeacherFeedbackPage.tsx` |
| Student: join, leave, read and submit work | Complete | `F/pages/classes/ClassesPage.tsx`, `F/pages/classwork/ClassworkPage.tsx` |
| Student: see the class schedule | Missing, spec does not allow or mention it | schedule endpoints exist only under `/teacher` → **D2** |

## Backlog

| ID | Priority | Item | Status | Depends on |
|---|---|---|---|---|
| T1 | 1 | Edit handed-out work and its deadline | DONE | – |
| T2 | 2 | Rename a class | DONE | – |
| T3 | 3 | Edit a schedule session (screen for the existing API) | IN_PROGRESS | – |
| T4 | 4 | Teacher account page: display name | TODO | – |
| T5 | 5 | Teacher changes own password | TODO | T4 |
| T6 | 1 | Bug found while testing T2: session times are stored shifted when the JVM is not in UTC | DONE | – |
| T7 | 6 | Found while testing T2: an intermittent unhandled `requestAnimationFrame` error in the frontend tests | TODO | – |
| D1 | – | Teacher comments on a submission | BLOCKED: owner decision | – |
| D2 | – | Students see their class schedule | BLOCKED: owner decision | – |
| D3 | – | Teacher overview page | BLOCKED: owner decision | – |
| D4 | – | Marking matrix and AI grading | BLOCKED: owner decision | – |
| D5 | – | Teacher deletes own account from the app | BLOCKED: owner decision | T4 |
| D6 | – | Tell students that handed-out work was changed | BLOCKED: owner decision | T1 |

## Needs owner decision

Answer here, change the status in the backlog to `TODO`, then run the goal again.

- **D1 Comments on submissions.** PROJECT.md §1 (2026-12-08) lets a teacher *read* submissions; comments would store a new kind of data about a child. Proposal: allow one plain-text comment per submission, no score, seen only by that student, deleted with the submission.
- **D2 Class schedule for students.** PROJECT.md §1 (2026-12-15) describes the schedule as the teacher's own and is itself marked "not yet reviewed". Notes already entered were not written for students. Proposal: show weekday, time, dates and room to current members; never the note.
- **D3 Overview page.** PROJECT.md §2 leaves "advanced teacher dashboards" until after the MVP. Proposal: a small page with the next sessions and work due soon, built only from data the teacher already sees.
- **D4 Marking matrix and AI grading.** Forbidden by PROJECT.md §1 (2026-12-08) and AGENTS.md. Proposal: keep it off and remove the placeholder, since it shows controls that do nothing.
- **D5 Account deletion for teachers.** `DELETE /me` already works for a teacher, but it would delete every class and all students' submissions, and it neither removes Google events nor revokes the Google grant (`J/services/auth/AccountService.java`). Proposal: do not offer it in the app; an administrator does it on request.
- **D6 Marking changed work for students.** After T1 a teacher can change the text after students submitted, and students are not told. PROJECT.md does not mention editing or any notice. Proposal: show "Đã cập nhật" with the time on the student's page (one new column), no history and no notifications.

## Item specifications

Written by the analysis step before any code.

### T1 Edit handed-out work and its deadline

**Goal.** A teacher corrects the title or text of work already handed out, or extends, shortens, adds or removes its deadline, without deleting it and losing the submissions.

**Main flow.** Assignment card → `Sửa bài tập` → the form opens in the card with the current values → `Lưu thay đổi` → the form closes and the card shows the new values. Students see them the next time they load the work.

**Deadline rules** (server time)
- A *changed* deadline must be in the future, as on creation; otherwise `400 DUE_IN_PAST`. Shortening is therefore possible only to a future time.
- An *unchanged* deadline is accepted even if it has passed, so closed work can still be corrected. It stays closed.
- Extending or removing a deadline that has passed reopens submission and resubmission. `StudentClassworkService.submit` already reads the stored deadline, so it does not change.

**Edge cases**
- Submissions are never changed or deleted by an edit, including when the text changes after students submitted. Their text and `submittedAt` stay. The form says so when there are submissions.
- Any validation error changes nothing; the form stays open with what was typed. Closing the form discards unsaved changes.
- Concurrent submit: no lock. A submission is checked against the deadline committed when it is read. One racing a shortening may at worst be accepted under the old deadline; one racing an extension may be refused and succeeds when retried. Neither loses a submission.
- Two tabs of the same teacher: the last save wins. Work deleted in another tab: `404`, shown in the form.

**Access.** `TEACHER` only, class owned by the caller, assignment in that class: reuse `TeacherClassworkService.owned(...)`. Another teacher's class, or an assignment of another class (even the same teacher's): `404`. `STUDENT` and `ADMIN`: `403` (already covered by `SecurityConfig`). Teachers see no new student data.

**Data.** No migration: `title`, `content` and `due_at` are already updatable columns. Add one method `update(title, content, dueAt)` to `ClassAssignment`.

**API.** `PUT /api/v1/teacher/classes/{classId}/assignments/{id}` → `204`, no body (the screen reloads the list, which has the correct `submissionCount`).
- Body: the existing `CreateClassworkRequest` `{ "title", "content", "dueAt"? }`, same limits, trimmed as on creation. It is a full replacement: a missing or `null` `dueAt` **removes** the deadline.
- `400 VALIDATION_ERROR` (with `fields`), `400 BAD_REQUEST` (malformed JSON, date or id), `400 DUE_IN_PAST` (`Hạn nộp phải ở sau thời điểm hiện tại.`), `404 NOT_FOUND`, `403 FORBIDDEN`. Ownership is checked before the deadline.
- Log only `Classwork updated: hasDeadline={}, deadlineChanged={}`.

**UI** (`F/pages/classwork/TeacherClassworkPage.tsx`)
- In `WorkCard`, a secondary button `Sửa bài tập` between the status button and `Xóa bài tập`; while open it reads `Đóng form sửa` (`aria-expanded`, same pattern as the status button). The form appears below the button row.
- Turn `CreateForm` into one form with an optional `work` prop. With `work`: prefilled, submit label `Lưu thay đổi`. Without: unchanged, `Giao bài`. Fields, `DraftImport` (appends text) and the error alert are shared.
- If `submissionCount > 0`, the edit form shows: `Đã có {n} bài nộp. Các bài này được giữ nguyên; học sinh không nhận thông báo khi bài tập thay đổi.`
- Prefill `Hạn nộp` in the browser's local time (`YYYY-MM-DDTHH:mm`), the inverse of the existing `new Date(due).toISOString()`; do not slice the UTC string.
- The field has minute precision but the stored value may have seconds. If the field still holds its prefilled value, send the original `work.dueAt` string, or an untouched past deadline would count as changed.
- `F/features/classwork/api.ts`: the create hook also handles `PUT` when given an id, and invalidates `teacherKey(classId)` as it does now; by prefix this refreshes the list and any open submission status.

**Also update:** `docs/api.md` (new row) and the classwork paragraph in `README.md`.

**Acceptance criteria** (IT = `ClassworkIT`, FE = `classwork.test.tsx`)
1. **T1-AC1 (IT)** `PUT` with a new title, text and future deadline gives `204`; the teacher's list and the student's detail return the new values.
2. **T1-AC2 (IT)** With a passed deadline (set by SQL, read back from the list), `PUT` with that same `dueAt` and a new title gives `204`; the title changes and submitting still gives `409 SUBMISSION_CLOSED`.
3. **T1-AC3 (IT)** Changing the deadline to a different past time gives `400 DUE_IN_PAST`, and title, text and deadline are all unchanged.
4. **T1-AC4 (IT)** After the deadline has passed, extending it lets a member submit. The same holds when it is removed by omitting `dueAt`, and the list then returns `dueAt: null`.
5. **T1-AC5 (IT)** Shortening a deadline to an earlier future time gives `204` and the list returns the new deadline.
6. **T1-AC6 (IT)** After an edit of work with a submission, its text and `submittedAt` are unchanged and `submissionCount` is the same.
7. **T1-AC7 (IT)** Another teacher gets `404`; the owner using the assignment id under another of their classes gets `404`; a student and an admin get `403`. Nothing changes.
8. **T1-AC8 (IT)** A blank title, a title over 200 characters, blank text or text over 20000 characters gives `400 VALIDATION_ERROR` and changes nothing.
9. **T1-AC9 (FE)** `Sửa bài tập` opens the form with the current title, text and local-time deadline; saving sends `PUT` with the edited values, closes the form and shows the reloaded values.
10. **T1-AC10 (FE)** With `dueAt` `2020-01-01T00:00:30.123456Z`, changing only the title sends exactly that `dueAt`. Clearing `Hạn nộp` sends `dueAt` missing or `null`.
11. **T1-AC11 (FE)** On `DUE_IN_PAST` the form stays open with the typed values and shows the message in an alert.
12. **T1-AC12 (FE)** The note about existing submissions is shown when `submissionCount` is 1 and absent when it is 0. The existing create tests still pass.

**Out of scope:** history, versions, notifications, a "close now" action, and an "edited" marker for students (D6).

### T2 Rename a class

**Goal.** A teacher corrects or updates the name of their own class without deleting it and losing members, work and schedule.

**Main flow.** Class card → `Đổi tên` → drawer with the current name → `Lưu tên lớp` → `Đã đổi tên lớp.`; the card and drawer title show the new name. Students see it the next time they load their classes or work.

**Google rules.** The class name is the title of the events already in the teacher's calendar.
1. Save the name first, in its own short transaction. Only then call Google. A Google failure never undoes the rename or changes the response.
2. Make no request to Google when the trimmed name equals the stored one (case-sensitive), when the class has no session with a `google_event_id` (check before `google.open`, which itself requests a token), or when no account is linked.
3. Otherwise call `google.open` once, then for each synced session do as `TeacherScheduleService.update` does: clear the id and save, `remove` the old event, `create` one with the new name, save the new id. If `create` fails the session stays "not synced" and the existing `Đồng bộ lại` creates it with the new name.
4. `open` returned empty: check `google.isLinked`. **Not linked** (unlinked earlier, or the link was just found to be lost): keep every event id. **Still linked** (Google unreachable): clear the ids, so the sessions show `Chưa đồng bộ` and can be synced later.
5. Never touch unsynced sessions or other classes, so do not call `syncAll`.

**Edge cases**
- Unlinked teacher: the old events stay in Google with the old name, as unlinking already promises. Keeping the ids means a later relink to the same account creates no duplicates, and a later edit or delete can still remove the event. Known limit: after relinking, such an event keeps the old title until the session is edited or the class is renamed again.
- The old event cannot be removed (or rule 4, still linked): it stays beside the new one after syncing. Same accepted behaviour as editing a session.
- Events are recreated, so changes the teacher made to them inside Google Calendar are lost, as when editing a session.
- Slow Google with many sessions may exceed the 120 s proxy limit: the name is already saved. Saving the same name again is harmless and reloads the list.
- Two tabs: the last save wins. Class deleted in another tab: `404`, shown in the drawer. Two classes may have the same name, as on creation.
- If the new name no longer matches the text in `Tìm lớp`, the card and its drawer disappear from the filtered list. Accepted.

**Access.** `TEACHER` only, own class, through `TeacherClassService.owned(...)`; another teacher's or an unknown class: `404`. `STUDENT` and `ADMIN`: `403` (`SecurityConfig` already covers it). No new student data; Google still receives only the class name, room and note.

**Data.** No migration: `classes.name` is already updatable. Add `rename(name)` to `Classroom`. `TeacherClassService.rename` is not `@Transactional` (like `delete`), so it must call `classes.save(...)`. The Google part is one new method in `TeacherScheduleService`.

**API.** `PUT /api/v1/teacher/classes/{id}/name` → `204`, no body, also when the name is unchanged or Google fails.
- Body `{ "name" }`: new `RenameClassRequest` with the same rules and messages as `CreateClassRequest.name` (not blank, at most 100 characters), trimmed before saving.
- `400 VALIDATION_ERROR` (with `fields`), `400 BAD_REQUEST`, `404 NOT_FOUND`, `403 FORBIDDEN`.
- Log `Class renamed` and, when events were recreated, only the counts (`total`, `failed`). Never the name.

**UI** (`F/pages/classes/TeacherClassesPage.tsx`)
- In `ClassCard`, a secondary button `Đổi tên` between `Xem danh sách` and `Đổi mật khẩu`, opening the existing `Drawer` as a third `panel` value; title `Đổi tên lớp · {name}`.
- Form modelled on `ChangePasswordForm`: field `Tên lớp mới` (prefilled, `maxLength` 100), button `Lưu tên lớp`, disabled when the trimmed value is blank or equals the current name. Success alert `Đã đổi tên lớp.`; errors in an alert, keeping what was typed.
- Hint under the field, always shown: `Nếu đã liên kết Google Calendar, các buổi đã đồng bộ sẽ được tạo lại với tên mới. Buổi nào chưa được thì bấm “Đồng bộ lại” ở trang Lịch dạy.`
- `F/features/classes/api.ts`: `useRenameClass(classId)` invalidates `teacherClassesKey`, which by prefix also refreshes the schedule.

**Also update:** `docs/api.md` (new row).

**Acceptance criteria** (CI = `ClassroomIT`, SI = `ClassScheduleIT`, FE = `classes.test.tsx`). `FakeGoogle` must also record deleted event ids and be able to fail the token call.
1. **T2-AC1 (CI)** `PUT` with `"  Ngữ văn 7B  "` gives `204`; the teacher's list and a member's `GET /classes` return `Ngữ văn 7B`; join code and member count are unchanged.
2. **T2-AC2 (CI)** A blank name or one of 101 characters gives `400 VALIDATION_ERROR`; 100 characters is accepted. A refused name changes nothing.
3. **T2-AC3 (CI)** Another teacher gets `404`; a student and an admin get `403`. The name is unchanged.
4. **T2-AC4 (SI)** Linked, two synced sessions: `204`; exactly one token request, the two old event ids deleted, two events created whose `summary` is the new name and which contain neither the join code nor the password. Both sessions are `synced: true` with new ids.
5. **T2-AC5 (SI)** Linked and synced, same name with spaces around it: `204`, no request to Google, ids unchanged.
6. **T2-AC6 (SI)** Linked, the class has only an unsynced session while another class has a synced one: `204`, no request to Google, both sessions unchanged.
7. **T2-AC7 (SI)** Synced, then unlinked: `204`, the name changes, no request to Google after the unlink, `google_event_id` unchanged.
8. **T2-AC8 (SI)** Event calls fail: `204`, the name changes, the session remains with `synced: false`; after Google recovers, `POST /teacher/schedule/sync` returns `failed: 0` and creates the event with the new name.
9. **T2-AC9 (SI)** The token call fails with `500` (still linked): same result as T2-AC8, and no event request is made during the rename.
10. **T2-AC10 (FE)** `Đổi tên` opens the drawer with the current name; saving sends `PUT` with the trimmed name, shows `Đã đổi tên lớp.` and the reloaded card heading.
11. **T2-AC11 (FE)** `Lưu tên lớp` is disabled for a blank or unchanged name. On `404` the drawer stays open with the typed name and shows the message in an alert.

**Out of scope:** renaming from other pages, changing the join code, notifying students, name history, a Google update (PATCH) call.

### T3 Edit a schedule session

**Goal.** A teacher corrects the time, day, dates, room or note of a session without deleting it and typing it again.

**Main flow.** Timetable → `Sửa` on a session → drawer with the current values → `Lưu thay đổi` → the drawer closes, `Đã lưu buổi học.` appears above the timetable, and the session shows its new values under the right weekday.

**What one row is**
- One row is either a single date (`startsOn === endsOn`) or one weekday repeated between two dates. The form shows the fields for the kind it opened with. There is no switch between kinds and no second weekday: delete and add for that.
- Single date: only `Ngày học` is shown. Send that date as `startsOn` and `endsOn`, and always `weekdayOf(date)` as `weekday`, never the old weekday.
- Weekly: `Thứ trong tuần` (one choice) and the two dates are independent. Changing a date never changes the weekday; a weekday that does not occur in the range is refused. Equal dates are allowed if the weekday matches; the row then counts as a single date.
- A change applies to the whole series, including past weeks. To change only later weeks, the teacher ends this series earlier and adds another. The form says this in one hint.

**Edge cases**
- An emptied room or note is cleared: send `''`, which the server stores as `null`. Prefill `null` as `''`.
- The API returns `HH:mm:ss`: prefill and send `HH:mm`, or the text comparison of the two times is wrong.
- Past dates, overlapping sessions and a class already at 30 sessions are accepted, as the API does today.
- Any error keeps the drawer open with what was typed. Closing it discards unsaved changes.
- Session or class deleted in another tab: `404`, shown in the drawer; the old row stays until the page is reloaded. Two tabs: the last save wins.
- Google fails: still `200` with the new values and `synced: false`; the row shows `Chưa đồng bộ` and `Đồng bộ lại` creates the event. The old event may remain beside it if it could not be removed (accepted in T2).
- Saving always recreates the event, so changes made inside Google Calendar are lost.
- Known limit, API unchanged: editing a synced session while *unlinked* forgets its event id. The old event stays in Google, and relinking and syncing adds a second one.

**Access and data.** `TEACHER` only, own class, session of that class; otherwise `404`. `STUDENT` and `ADMIN`: `403`. No migration, no new data, no backend code change.

**API (as it is).** `PUT /api/v1/teacher/classes/{classId}/schedule/{id}`, full replacement with the `POST` body → `200` and the session. `400`: `VALIDATION_ERROR`, `INVALID_TIME_RANGE`, `INVALID_DATE_RANGE`, `DATE_RANGE_TOO_LONG`, `NO_SESSION_IN_RANGE`. The body is checked before the session is looked up, so `404` tests need a valid body.

**UI**
- `F/components/schedule/WeekTimetable.tsx`: a `secondary`, `sm` button `Sửa` before `Xóa` in one wrapping row; `aria-label` `Sửa buổi {Thứ ba} {07:30}`, `aria-haspopup="dialog"`. Render one `Drawer` outside the columns (the row moves when the weekday changes), holding the opened session; title `Sửa buổi học · {Thứ ba} {07:30}`.
- New `F/components/schedule/EditSessionForm.tsx`. Do not reuse `ScheduleForm`: its repeat switch, several weekdays, loop of `POST`s, card and reset would each need a condition. Share only the validation: move the time, date-order and weekday checks of `check()` into one function in `weekdays.ts`, used by both forms with the same messages.
- Fields, one column, the two times side by side: `Ngày học`, or `Thứ trong tuần` (`SelectField` with `WEEKDAYS`), `Bắt đầu từ ngày`, `Lặp đến ngày`; then `Bắt đầu`, `Kết thúc`, `Phòng học hoặc đường dẫn` (100), `Ghi chú` (500). No `sm:`/`lg:` grids: they follow the window, not the narrow drawer.
- Weekly hint under `Thứ trong tuần`: `Thay đổi áp dụng cho cả chuỗi, kể cả các buổi đã qua.` Submit `Lưu thay đổi`, disabled while a date or time is empty, loading while saving.
- `F/features/schedule/api.ts`: `useUpdateSession(classId)` sends `PUT` and invalidates `scheduleKey(classId)` on success, as the add hook does.
- `TeacherSchedulePage.tsx`: the opened session and saved message must not survive a class change. Move `key={classId}` from `ScheduleForm` to a `Fragment` around it and `WeekTimetable`.
- Deleting has no confirmation today. Add one, since `Sửa` now sits beside `Xóa` and other teacher deletes ask: `window.confirm('Xóa buổi học này? Nếu là lịch lặp hằng tuần, mọi buổi trong chuỗi sẽ bị xóa, không khôi phục được.')`.

**Accessibility.** The drawer keeps focus inside and closes with Escape. Errors use `Alert`. After saving, move focus once to the `role="status"` line (`tabIndex={-1}`), because the button that opened the drawer may have moved; clear the line when a drawer is opened.

**Also update:** the `PUT` row in `docs/api.md` (`200`, error codes, `404`, `synced: false` when Google fails).

**Acceptance criteria** (SI = `ClassScheduleIT`, which has no schedule `PUT` today; FE = `schedule.test.tsx`, querying inside the dialog because the add form has the same labels)
1. **T3-AC1 (SI)** `PUT` with a new weekday, times, dates, blank room and blank note gives `200`; the list has one session with the same id and the new values, `room` and `note` `null`.
2. **T3-AC2 (SI)** With a valid body: another teacher, the session id under another class of the owner, and an unknown id get `404`; a student and an admin get `403`. The session is unchanged.
3. **T3-AC3 (SI)** Each of the five `400` codes above is returned for a matching body (weekday 9 for `VALIDATION_ERROR`), and the session is unchanged.
4. **T3-AC4 (SI)** Linked and synced: `PUT` deletes exactly the old event id and creates one event with the new `BYDAY`, time and room; the session is `synced: true` with a new id. Do not assert the number of token requests (it is two).
5. **T3-AC5 (SI)** Event calls fail: `200`, new values saved, `synced: false`; after recovery the sync returns `failed: 0` and creates the event with the new values.
6. **T3-AC6 (FE)** Weekly session: `Sửa buổi Thứ ba 07:30` opens the drawer with all current values (`07:30`, not `07:30:00`). Changing the weekday to `Thứ năm` and clearing the room sends one `PUT` to that id with `weekday: 4`, `room: ''` and the other values unchanged; the drawer closes, `Đã lưu buổi học.` has focus and the session is under `Thứ năm`.
7. **T3-AC7 (FE)** Single-date session: there is no weekday field; changing `Ngày học` to `2026-01-07` sends `weekday: 3` and that date as both `startsOn` and `endsOn`.
8. **T3-AC8 (FE)** An end time not after the start, reversed dates, or a weekday outside the range shows the add form's message in an alert and sends no `PUT`. The existing add tests still pass.
9. **T3-AC9 (FE)** On `404` the drawer stays open with the typed values and an alert. `Lưu thay đổi` is disabled when a date or time is empty.
10. **T3-AC10 (FE)** `Xóa` asks first: refusing sends no `DELETE`, accepting sends one.

**Out of scope:** editing one occurrence of a series, changing a session's kind or class, overlap warnings, undo.

### T6 Session times shifted outside UTC

**Cause.** `hibernate.jdbc.time_zone: UTC` (`application.yml:33`) also applies to `time` columns, so Hibernate converts a `LocalTime` from the JVM's timezone (+08 for `Asia/Ho_Chi_Minh` in 1970) to UTC. 07:00–08:30 became 23:00–00:30, which breaks the `end_time > start_time` check: `500`. The containers run in UTC, so they store the right values and existing data there is not affected.
**Fix.** Bind both fields of `ClassSchedule` as `LOCAL_TIME`. No migration.
1. **T6-AC1 (SI)** With the JVM in `Asia/Ho_Chi_Minh`, a session from 07:00 to 08:30 is created, the API returns the same times and the columns hold exactly `07:00:00` and `08:30:00`.

## Session log

### 2026-12-19

- Audited the teacher journey and created this file.
- **T1 DONE.** Changed: `ClassAssignment`, `TeacherClassworkService`, `TeacherClassworkController`, `F/features/classwork/api.ts`, `TeacherClassworkPage.tsx`, `docs/api.md`, `README.md`, tests in `ClassworkIT` and `classwork.test.tsx`. `ClassworkIT`: 14 run, 0 failed. `npx vitest run src/pages/classwork`: 10 passed. Typecheck passed. Found: D6. Next: T2.
- Host note: the default `JAVA_HOME` points to a missing folder. Use `export JAVA_HOME="/c/Program Files/Eclipse Adoptium/jdk-21.0.12.101-hotspot"`.
- **T2 DONE.** Changed: `Classroom`, `TeacherClassService`, `TeacherClassController`, `TeacherScheduleService.recreateEvents`, `RenameClassRequest`, `F/features/classes/api.ts`, `TeacherClassesPage.tsx`, `docs/api.md`, `README.md`, tests in `ClassroomIT` (11 passed), `ClassScheduleIT` (all 6 new ones passed), `FakeGoogle`, `classes.test.tsx` (8 passed). Found: T6 (an existing `ClassScheduleIT` test fails on a host that is not in UTC) and T7.
- **T6 DONE.** Changed: `ClassSchedule` (two annotations), one test in `ClassScheduleIT`. `ClassScheduleIT` 10 run, 0 failed (the previously failing test passes); `ClassroomIT` 11 run, 0 failed.
