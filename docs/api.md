# REST API v1

Base path: `/api/v1`. Trong trình duyệt luôn gọi đường dẫn **tương đối** (`/api/v1/...`, cùng origin qua Nginx), nên không cần CORS. Mọi request/response đều là JSON UTF-8.

Trạng thái: ✅ đã triển khai · ⏳ có endpoint nhưng tính năng thuộc phase sau (trả lỗi rõ ràng, không trả dữ liệu giả).

## Quy ước chung

### Xác thực: session cookie

- `POST /auth/login` hoặc `POST /auth/register` thành công sẽ set cookie `SG_SESSION` (`HttpOnly`, `SameSite=Lax`, `Secure` khi `SESSION_COOKIE_SECURE=true`). Session ID được đổi mới mỗi lần đăng nhập để chống session fixation.
- Session có hiệu lực 12 giờ và lưu trong bộ nhớ backend, nên restart backend sẽ yêu cầu đăng nhập lại.
- Mọi endpoint trừ `GET /system/status`, `GET /auth/csrf`, `POST /auth/register` và `POST /auth/login` đều yêu cầu đăng nhập.

### CSRF: bắt buộc cho mọi thao tác ghi

1. Backend set cookie `XSRF-TOKEN` (đọc được bằng JS) ở mọi response. Client chưa có cookie thì gọi `GET /auth/csrf`.
2. Mọi request `POST`/`PATCH`/`PUT`/`DELETE` phải gửi header `X-XSRF-TOKEN: <giá trị cookie>`.
3. Token được xoay vòng sau khi đăng nhập/đăng ký. Khi nhận `403 CSRF_INVALID`, client lấy token mới rồi thử lại **một lần** (đã cài sẵn trong [frontend/src/lib/api/client.ts](../frontend/src/lib/api/client.ts)).

```bash
curl -c jar -b jar http://localhost:8080/api/v1/auth/csrf
TOKEN=$(grep XSRF-TOKEN jar | awk '{print $7}')
curl -c jar -b jar -H "X-XSRF-TOKEN: $TOKEN" -H 'Content-Type: application/json' \
  --data '{"username":"meocon","password":"matkhau-an-toan"}' http://localhost:8080/api/v1/auth/login
```

### Ownership

Mọi tài nguyên (`assignments`, `steps`, `messages`, `feedback`) đều được truy vấn kèm `user_id` của session. Tài nguyên không tồn tại và tài nguyên của người khác **cùng trả `404 NOT_FOUND`**, để không lộ việc tài nguyên đó có tồn tại (chống IDOR).

### Định dạng lỗi

```json
{
  "code": "INPUT_NEEDS_CONFIRMATION",
  "message": "Em hãy kiểm tra và xác nhận lại nội dung đề bài nhé.",
  "requestId": "6f1c2c1e-1d7a-4c0b-9a51-2f3e1d0a9b7c",
  "fieldErrors": { "grade": "Lớp phải từ 6 đến 9." }
}
```

- `code`: mã cho máy, ổn định giữa các phiên bản. `message`: tiếng Việt, hiển thị trực tiếp cho học sinh.
- `requestId` trùng với header `X-Request-Id`, dùng để đối chiếu log. Client có thể gửi `X-Request-Id` riêng (8–64 ký tự `[A-Za-z0-9-]`).
- `fieldErrors` chỉ có khi `code = VALIDATION_ERROR`.

| HTTP | Khi nào | `code` thường gặp |
|---|---|---|
| 400 | Dữ liệu sai | `VALIDATION_ERROR`, `BAD_REQUEST`, `PROMPT_REQUIRED`, `UNKNOWN_SUBJECT`, `PASSWORD_TOO_LONG`, `INVALID_IDEMPOTENCY_KEY`, `FILE_REQUIRED`, `EMPTY_FILE`, `UPLOAD_FAILED`, `QUERY_REQUIRED`, `QUERY_TOO_LONG` |
| 401 | Chưa đăng nhập / sai mật khẩu | `UNAUTHENTICATED`, `INVALID_CREDENTIALS` |
| 403 | Không có quyền / CSRF / xác nhận mật khẩu sai | `FORBIDDEN`, `CSRF_INVALID`, `PASSWORD_MISMATCH` |
| 404 | Không tìm thấy (hoặc không thuộc về em) | `NOT_FOUND` |
| 409 | Xung đột trạng thái | `USERNAME_TAKEN`, `EMAIL_UNAVAILABLE`, `ROADMAP_ALREADY_CREATED`, `EXTRACTION_IN_PROGRESS`, `ASSIGNMENT_NOT_DRAFT`, `INPUT_TYPE_MISMATCH`, `TOO_MANY_FILES` |
| 413 | Vượt giới hạn upload (Nginx 12 MB, Spring 10 MB/tệp) | `PAYLOAD_TOO_LARGE` |
| 415 | Không phải JPG/PNG/WEBP/PDF (theo magic bytes) | `UNSUPPORTED_FILE_TYPE` |
| 422 | Đề chưa xác nhận / tệp không xử lý được | `INPUT_NEEDS_CONFIRMATION`, `FILE_REJECTED`, `FILE_CORRUPTED`, `PDF_ENCRYPTED`, `PDF_TOO_MANY_PAGES`, `IMAGE_TOO_LARGE`, `IMAGE_TOO_SMALL` |
| 429 | Đăng nhập sai quá nhiều | `TOO_MANY_LOGIN_ATTEMPTS` (hết quota AI khi đọc tệp được báo bằng cảnh báo trong `extraction`, không phải 429) |
| 503 | AI chưa cấu hình / chưa triển khai / storage / backend đang khởi động | `LLM_NOT_CONFIGURED`, `LLM_NOT_IMPLEMENTED`, `STORAGE_UNAVAILABLE`, `BACKEND_UNAVAILABLE` |

### Phân trang

Query `page` (từ 0) và `size` (mặc định 20, tối đa 50). Response:

```json
{ "items": [], "page": 0, "size": 20, "totalItems": 0, "totalPages": 0 }
```

## Endpoints

### Hệ thống

| | Method | Path | Mô tả |
|---|---|---|---|
| ✅ | GET | `/system/status` | Public. `{"status":"ok","llmConfigured":false,"embeddingConfigured":false,"language":"vi-VN"}`. Không trả key hay tên model. |

Health của container: `GET /actuator/health/readiness` (chỉ trong mạng Docker; Nginx trả 404 cho `/actuator`). Readiness **không** phụ thuộc OpenRouter.

### Xác thực và tài khoản

| | Method | Path | Mô tả |
|---|---|---|---|
| ✅ | GET | `/auth/csrf` | Trả 204 kèm cookie `XSRF-TOKEN`. |
| ✅ | POST | `/auth/register` | Tạo tài khoản và đăng nhập luôn. 201 → `User`. |
| ✅ | POST | `/auth/login` | 200 → `User`. Sai 5 lần trong 15 phút → 429. |
| ✅ | POST | `/auth/logout` | 204, huỷ session. |
| ✅ | GET | `/me` | Hồ sơ tối thiểu. |
| ✅ | PATCH | `/me` | Sửa `displayName` và/hoặc `grade`. |
| ✅ | DELETE | `/me` | Body `{"password":"..."}`. Xoá tài khoản và **toàn bộ** dữ liệu liên quan (cascade), 204. |
| ✅ | GET | `/me/statistics` | Thống kê học tập. |

`POST /auth/register`:

```json
{
  "username": "meo_con",
  "displayName": "Mèo Con",
  "password": "matkhau-an-toan",
  "grade": 7,
  "email": null,
  "guardianAcknowledged": true
}
```

- `username`: 3–32 ký tự `[A-Za-z0-9_.]`, không phân biệt hoa thường. `displayName`: bút danh, ≤ 50 ký tự. `password`: 8–72 ký tự (≤ 72 byte UTF-8). `grade`: 6–9. `email`: tuỳ chọn.
- `guardianAcknowledged` phải là `true`. Server ghi 2 bản ghi `consent_records` (`GUARDIAN_AWARE_UNVERIFIED`, `THIRD_PARTY_AI_PROCESSING_NOTICE`, version `2026-10-draft`) với `verified_at = NULL`. **Đây là placeholder, không phải cơ chế đồng ý đã xác minh.**

`User`:

```json
{ "id": "uuid", "username": "meo_con", "displayName": "Mèo Con", "grade": 7, "hasEmail": false, "createdAt": "2026-10-19T04:00:00Z" }
```

`GET /me/statistics`:

```json
{
  "totalAssignments": 3,
  "assignmentsWithRoadmap": 1,
  "totalSteps": 5,
  "stepsCompletedByStudent": 2,
  "hintsRequested": 0,
  "activeDaysLast30": 2,
  "bySubject": [{ "subject": "Toán", "assignments": 2 }, { "subject": "Chưa rõ", "assignments": 1 }],
  "note": "Số bước hoàn thành là do em tự đánh dấu, không phải điểm số hay đánh giá của AI."
}
```

### Bài tập

| | Method | Path | Mô tả |
|---|---|---|---|
| ✅ | POST | `/assignments` | Tạo bài ở trạng thái `DRAFT`. Header tuỳ chọn `Idempotency-Key`. |
| ✅ | GET | `/assignments?subject=&page=&size=` | Danh sách bài của mình, mới cập nhật trước, kèm tiến độ. |
| ✅ | GET | `/assignments/{id}` | Chi tiết + roadmap ACTIVE (hoặc `null`) + trạng thái từng bước. |
| ✅ | GET | `/assignments/{id}/extraction` | Bản nháp đề (gõ tay hoặc ghép từ tệp), cảnh báo, trạng thái từng tệp/trang, `processing`. |
| ✅ | PATCH | `/assignments/{id}/prompt` | Học sinh xác nhận/sửa đề → `CONFIRMED`, index đề vào `content_chunks`. Còn tệp đang đọc → 409 `EXTRACTION_IN_PROGRESS`. |
| ⏳ | POST | `/assignments/{id}/roadmap` | Chưa xác nhận đề → 422. Sau khi xác nhận: hiện trả 503 (`LLM_NOT_CONFIGURED` / `LLM_NOT_IMPLEMENTED`). |
| ✅ | POST | `/assignments/{id}/attachments` | Multipart, field `file`. **202** + `AttachmentView` (`PENDING`); việc đọc chạy nền. |
| ✅ | GET | `/assignments/{id}/attachments` | Danh sách tệp của bài. |
| ✅ | DELETE | `/assignments/{id}/attachments/{attachmentId}` | Xoá tệp + trang + chunk + vector + file vật lý; tính lại bản nháp nếu bài còn DRAFT. 204. |
| ✅ | DELETE | `/assignments/{id}` | Xoá bài và mọi dữ liệu liên quan (kể cả file, chunk, vector), 204. |

`POST /assignments`:

```json
{ "grade": 7, "subject": "Toán", "title": "Bài tập về tỉ lệ", "inputType": "TEXT", "promptText": "..." }
```

- `subject`: một trong các môn của [Subjects.java](../backend/src/main/java/com/aistudyguide/assignment/Subjects.java). Bỏ trống hoặc `"Chưa rõ"` → `null`.
- `title`: tuỳ chọn, mặc định "Bài tập mới". `promptText`: ≤ 8000 ký tự, được chuẩn hoá (Unicode NFC, LF, bỏ ký tự điều khiển).
- `inputType`: `TEXT` thì bắt buộc có `promptText`. `IMAGE`/`PDF` tạo bài DRAFT rỗng (`promptText` bị bỏ qua); bản nháp được điền khi các tệp tải lên được đọc xong. Bài `TEXT` không nhận tệp (409 `INPUT_TYPE_MISMATCH`).
- `Idempotency-Key` (8–64 ký tự `[A-Za-z0-9-]`): gửi lại cùng key thì trả **200** với bài đã tạo trước đó, thay vì tạo bài mới (201).

`PATCH /assignments/{id}/prompt`:

```json
{ "promptText": "Nội dung đề đã kiểm tra", "subject": "Toán", "grade": 7 }
```

Trả 409 `ROADMAP_ALREADY_CREATED` nếu bài đã có roadmap. Khi đó học sinh cần tạo bài mới cho đề khác.

`AssignmentDetail`:

```json
{
  "id": "uuid", "title": "Bài tập về tỉ lệ", "subject": "Toán", "grade": 7, "inputType": "TEXT",
  "status": "CONFIRMED",
  "draftPromptText": "...", "confirmedPromptText": "...", "confirmedAt": "2026-10-19T04:00:00Z",
  "createdAt": "...", "updatedAt": "...",
  "roadmap": {
    "id": "uuid", "schemaVersion": "1.0", "topic": "Tỉ lệ", "learningGoal": "...", "version": 1, "createdAt": "...",
    "steps": [
      { "id": "uuid", "order": 1, "title": "Đọc và tóm tắt đề", "objective": "...", "studentAction": "...",
        "guidingQuestion": "...", "selfCheck": "...", "status": "NOT_STARTED",
        "hintLevel": 0, "hintsRequested": 0, "completedAt": null }
    ]
  }
}
```

Trạng thái bài: `DRAFT` → `CONFIRMED` → `ROADMAP_READY` | `NEEDS_CLARIFICATION` (hai trạng thái cuối do Phase 2 đặt).

### Tệp đính kèm (ảnh/PDF)

```bash
curl -b jar -c jar -H "X-XSRF-TOKEN: $TOKEN" -F "file=@de-bai.pdf" \
  http://localhost:8080/api/v1/assignments/$ID/attachments
```

Kiểm tra theo thứ tự: quyền sở hữu → bài là `IMAGE`/`PDF` và còn `DRAFT` → số tệp ≤ `UPLOAD_MAX_FILES_PER_ASSIGNMENT` → dung lượng → **loại tệp thật bằng magic bytes** (bỏ qua Content-Type và tên tệp) → quét EICAR, JavaScript, Launch, tệp nhúng, RichMedia, XFA (cả trong object stream nén) → PDF: mở được, không mật khẩu, ≤ `UPLOAD_MAX_PDF_PAGES` trang; ảnh: ≤ 50 MP, ≥ 32 px → lưu file → `202`.

`AttachmentView` (không bao giờ có tên tệp gốc hay storage key):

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

| Trường | Giá trị |
|---|---|
| `extractionStatus` | `PENDING` → `PROCESSING` → `DONE` (có nội dung) / `NEEDS_MANUAL_INPUT` (không đọc được gì: thiếu AI, ảnh mờ...) / `FAILED` |
| `pages[].kind` | `TEXT` (chỉ chữ), `SCANNED` (ảnh scan/chữ dạng nét vẽ), `MIXED` (chữ + hình/sơ đồ/bảng), `IMAGE` (tệp ảnh), `EMPTY` |
| `pages[].textMethod` | `TEXT_LAYER` (đọc trực tiếp từ PDF), `VISION` (model vision chép lại), `NONE` |
| `pages[].hasFigures` | có mô tả hình do vision tạo |
| `chunks` / `chunksEmbedded` | số đoạn đã index full-text / đã có vector |
| `fileDeleted` | file gốc đã bị xoá theo retention (nội dung trích xuất vẫn còn) |

`GET /assignments/{id}/extraction`:

```json
{
  "assignmentId": "uuid", "inputType": "PDF", "requiresConfirmation": true, "processing": false,
  "text": "Bai 2: Cho tam giac ABC...\n[Mô tả hình – trang 1]\n- Tam giác ABC vuông tại A, AB ghi 3 cm",
  "warnings": ["Tệp 2: Trang 1 mờ hoặc không đọc được chữ. Em hãy chụp lại rõ hơn hoặc gõ lại trang này nhé."],
  "attachments": [ /* AttachmentView[] */ ]
}
```

Client hỏi lại mỗi 2 giây khi `processing = true`. `text` là gợi ý để học sinh **sửa và xác nhận**: chỉ `confirmedPromptText` mới được dùng cho AI tạo lộ trình.

### Tìm kiếm

| | Method | Path | Mô tả |
|---|---|---|---|
| ✅ | GET | `/search?q=&limit=10` | Tìm trong đề đã xác nhận, nội dung tệp và mô tả hình **của chính em**. |

- Keyword: PostgreSQL full-text (`simple` + `unaccent`), so khớp tiền tố, không phân biệt dấu ("phuong trinh" ↔ "phương trình").
- Semantic (khi có `EMBEDDING_MODEL`): cosine trên pgvector, ngưỡng tương đồng ≥ 0.2.
- Hai danh sách được gộp bằng Reciprocal Rank Fusion (k = 60). Mỗi bài chỉ trả đoạn khớp tốt nhất. `limit` ≤ 20.

```json
{
  "query": "tam giac vuong", "mode": "HYBRID",
  "hits": [{
    "assignmentId": "uuid", "title": "Hình học tuần 5", "subject": "Toán", "grade": 8, "status": "CONFIRMED",
    "updatedAt": "...", "source": "ATTACHMENT", "pageNumber": 1, "contentType": "FIGURE",
    "snippet": "- Tam giác ABC vuông tại A, cạnh AB ghi 3 cm…", "matchedBy": ["KEYWORD", "SEMANTIC"], "score": 0.0325
  }]
}
```

`mode = KEYWORD_ONLY` khi chưa cấu hình embedding, provider lỗi, hoặc học sinh đã dùng hết `EMBEDDING_MAX_SEARCHES_PER_USER_PER_DAY`.

### Bước học, chat, feedback

| | Method | Path | Mô tả |
|---|---|---|---|
| ✅ | PATCH | `/steps/{stepId}/progress` | `{"status":"NOT_STARTED"\|"IN_PROGRESS"\|"COMPLETED_BY_STUDENT"}` |
| ✅ | GET | `/steps/{stepId}/messages?page=&size=` | Lịch sử chat của bước (cũ → mới), mặc định 50/trang. |
| ⏳ | POST | `/steps/{stepId}/messages` | `{"message":"...","requestHint":true}`. Body được validate (≤ 2000 ký tự), hiện trả 503. |
| ✅ | POST | `/feedback` | `{"category":"ANSWER_LEAK","assignmentId":"uuid?","stepId":"uuid?","comment":"?"}` → 201 |

Response của `PATCH /steps/{stepId}/progress` luôn có `"selfReported": true`: trạng thái hoàn thành là do học sinh tự đánh dấu, **không** có nghĩa AI đã xác minh lời giải đúng.

`category` của feedback: `ANSWER_LEAK`, `WRONG_CONTENT`, `SAFETY`, `BUG`, `OTHER`.

### Hợp đồng dự kiến cho Phase 2–3

**Roadmap JSON từ LLM** (PROJECT.md §6): backend validate trước khi lưu. Kiểm tra `schemaVersion = "1.0"`, `language = "vi-VN"`, 3–8 bước liên tục từ 1, giới hạn độ dài theo cột DB, nội dung tiếng Việt và heuristic lộ đáp án. Nếu không hợp lệ, tái tạo tối đa 1 lần; vẫn lỗi thì trả lỗi thân thiện và **không** trả raw completion. `needsClarification = true` → assignment `NEEDS_CLARIFICATION`, response trả `clarificationQuestion`.

**Guidance JSON** (chat): `{ "mode": "QUESTION|HINT|FEEDBACK|CLARIFY|SAFETY", "hintLevel": 0-3, "message": "...", "studentNextAction": "...", "needsHumanHelp": false }`. Response của `POST /steps/{id}/messages` sẽ là `MessageView` của tin nhắn trợ giảng đã được kiểm duyệt.

Trạng thái phản hồi logic: `NEEDS_CLARIFICATION`, `ROADMAP_READY`, `GUIDANCE_READY`, `SAFETY_REDIRECT`, `TEMPORARY_UNAVAILABLE` (map sang HTTP 503 + `code`).
