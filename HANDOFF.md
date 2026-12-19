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
