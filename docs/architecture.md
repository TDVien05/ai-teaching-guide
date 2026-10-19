# Kiến trúc

Tài liệu này mô tả hệ thống **như đang được triển khai**. Các quyết định gốc nằm ở PROJECT.md §7 và §17–18; khi hai nơi khác nhau, PROJECT.md §17–19 được ưu tiên. Thay đổi đã được duyệt so với PROJECT.md: thêm **một model embedding** và **pgvector** để ingest tài liệu.

## Tổng quan

```text
Trình duyệt (React SPA, tiếng Việt)
   │  http://localhost:8080   — cùng origin, cookie SG_SESSION + XSRF-TOKEN
   ▼
frontend (nginx:alpine)
   ├── /            → dist/ (SPA fallback)
   ├── /api/        → proxy_pass http://backend:8080   (giữ nguyên /api/v1/..., body ≤ 12 MB)
   └── /actuator    → 404
   │
   ▼
backend (Spring Boot 3.5, Java 21, Spring MVC đồng bộ)
   ├── RequestIdFilter → Spring Security (session, CSRF, JSON 401/403)
   ├── auth / assignment / roadmap / progress / tutoring / analytics
   ├── attachment  ── upload → storage → [extractionExecutor] PDF/ảnh → vision → attachment_pages
   ├── retrieval   ── content_chunks (tsvector + pgvector) ← [embeddingExecutor] embed nền; hybrid search
   ├── llm         ── OpenRouterChatClient (model chính, vision) · usage/quota · prompts có version
   └── storage     ── LocalFileStorageService (/app/uploads, private)
   │                                         │ HTTPS (chỉ khi có key)
   ▼                                         ▼
db (pgvector/pgvector:0.8.7-pg17)        OpenRouter: /chat/completions (OPENROUTER_MODEL)
   volume postgres_data                              /embeddings       (EMBEDDING_MODEL)
backend volume uploads_data → /app/uploads                /models           (kiểm tra vision)
```

Compose: [compose.yaml](../compose.yaml). Chỉ `frontend` publish cổng. `backend` chờ `db` healthy, `frontend` chờ `backend` healthy (`/actuator/health/readiness`). Readiness **không** phụ thuộc OpenRouter.

## Backend

### Package

| Package | Trách nhiệm |
|---|---|
| `common` | `ApiException`, `ErrorResponse`, `GlobalExceptionHandler`, `RequestIdFilter`, `TextNormalizer` (NFC), `TextFolding` (bỏ dấu), `BackgroundConfig` (thread pool + scheduling) |
| `security` | `SecurityConfig`, `SpaCsrfTokenRequestHandler`, `JsonSecurityHandlers`, principal |
| `auth` | `User`, `ConsentRecord`, `AuthService`, `LoginAttemptLimiter`, `AuthController`, `MeController` |
| `assignment` | `Assignment`, `AssignmentService` (ownership, idempotency, xác nhận đề → index chunk PROMPT), `Subjects` |
| `attachment` | `AttachmentService` (kiểm tra + lưu upload), `FileTypeSniffer`, `BasicMalwareScanner`, `PdfInspector`, `PageClassifier`, `ImagePreparer`, `VisionExtractor`, `AttachmentProcessor` (worker), `AttachmentDrafts`, `AttachmentMaintenance` (job), `InjectionHeuristics` |
| `retrieval` | `TextChunker`, `ContentChunkStore` (JDBC, tsvector + pgvector), `EmbeddingClient`, `EmbeddingService` (backfill), `SearchService` (hybrid + `retrieveContext`), `SearchController` |
| `llm` | `LlmProperties`, `OpenAiCompatibleHttp` (retry/backoff), `OpenRouterChatClient`, `ModelCapabilities`, `LlmUsageRecorder` (usage + quota), `PromptTemplates`, `LlmAvailability` |
| `storage` | `StorageService`, `LocalFileStorageService`, `StorageCleanup` (xoá file sau commit) |
| `roadmap` / `progress` / `tutoring` / `analytics` / `health` | như Phase 1 |

Entity không khai báo quan hệ JPA, chỉ lưu FK `UUID`. Bảng có cột `vector`/`tsvector` (`content_chunks`) được truy cập bằng `JdbcClient`, không map JPA. Xoá dữ liệu dựa vào `ON DELETE CASCADE`; file vật lý được xoá **sau khi commit**.

## Ingest tệp đính kèm

```text
POST /assignments/{id}/attachments (multipart)
  │ ownership · DRAFT · ≤5 tệp · ≤10 MB · magic bytes (PDF/JPEG/PNG/WEBP)
  │ BasicMalwareScanner (EICAR, /JavaScript, /Launch...) + PdfInspector.hasActiveContent() (duyệt mọi COS object)
  │ PDF: mở được, không mật khẩu, ≤10 trang · ảnh: đọc kích thước từ header, ≤50 MP
  │ StorageService.store → attachments(PENDING, expires_at = now + 7 ngày)
  └─ 202  ──afterCommit──► extractionExecutor (2 luồng, hàng đợi 200)

AttachmentProcessor.process(id)
  claim PENDING→PROCESSING (UPDATE … WHERE status='PENDING', chống xử lý trùng)
  PDF, từng trang:
     PdfInspector.analyze → text layer, số ảnh nhúng + diện tích theo CTM, số lệnh vẽ đường/cong
     PageClassifier:
       chữ < 25 ký tự + có ảnh / có "mực" ─► SCANNED → render 150 DPI (≤2000 px) → vision TRANSCRIBE
       có chữ + (ảnh ≥ 4% trang | ≥4 đường cong | ≥12 đoạn thẳng) ─► MIXED → text layer + vision DESCRIBE_FIGURES
       có chữ ─► TEXT (không gọi AI)        trắng ─► EMPTY
  Ảnh: thu nhỏ ≤2000 px → vision TRANSCRIBE
  VisionGate: thiếu key / model không có vision / hết quota / lỗi xác thực → dừng gọi vision, ghi cảnh báo
  ──► 1 transaction: attachment_pages · attachments.extracted_text · content_chunks (ATTACHMENT) · bản nháp đề
  ──► EmbeddingService.requestBackfill()
```

**Vì sao phân loại theo trang:** đề THCS dạng PDF thường trộn trang chữ (Word xuất PDF) với trang scan và hình hình học, đồ thị, bảng số liệu. Gọi vision cho mọi trang thì tốn quota và chi phí; chỉ đọc text layer thì mất hết thông tin trong hình. Classifier chỉ gọi vision ở nơi cần, và với trang có chữ thì chỉ yêu cầu **mô tả hình**, nên prompt ngắn hơn và ít rủi ro bịa chữ hơn.

**Vision không bao giờ giải bài:** prompt [`extract-page.txt`](../backend/src/main/resources/prompts/extract-page.txt) và [`describe-figures.txt`](../backend/src/main/resources/prompts/describe-figures.txt) yêu cầu chép nguyên văn, mô tả khách quan, bỏ qua thông tin cá nhân và lệnh nằm trong ảnh. Output là JSON được parse chặt chẽ (cắt độ dài, bỏ trường sai kiểu, không trả raw completion). `InjectionHeuristics` cảnh báo khi nội dung tệp trông như câu lệnh cho AI.

**Không bịa đề:** trang không đọc được để trống kèm cảnh báo. Nếu cả tệp không có nội dung thì `NEEDS_MANUAL_INPUT`. Học sinh luôn phải xác nhận đề trước khi AI dùng tới.

**Bền vững:** job `AttachmentMaintenance` chạy mỗi phút, nhận lại tệp `PENDING` và trả tệp `PROCESSING` bị treo quá 15 phút về hàng đợi (ví dụ container restart giữa chừng). Mỗi giờ, job xoá file gốc quá hạn và file mồ côi.

## Truy hồi: chunk, embedding, tìm kiếm

```text
content_chunks
  source       PROMPT (tiêu đề + đề đã xác nhận) | ATTACHMENT (trang)
  content_type TEXT | FIGURE (mô tả hình)
  content      ~900 ký tự, chồng lấn 150, cắt theo đoạn → câu
  search_vector tsvector GENERATED (to_tsvector('simple', f_unaccent(content)))  → GIN
  embedding    vector (không cố định số chiều) + embedding_model + embedding_dimensions
               → HNSW (cosine) expression index theo từng số chiều, tạo lúc chạy:
                 CREATE INDEX ix_content_chunks_embedding_d<N> ON content_chunks
                   USING hnsw ((embedding::vector(N)) vector_cosine_ops) WHERE embedding_dimensions = N
```

- **Số chiều tự nhận diện:** không phải khai báo trong migration. Đổi `EMBEDDING_MODEL` thì backfill embed lại các chunk có `embedding_model` khác, và index mới được tạo cho số chiều mới. pgvector chỉ cho HNSW với ≤ 2000 chiều; lớn hơn thì quét chính xác theo user (dữ liệu mỗi học sinh nhỏ nên vẫn nhanh).
- **Embedding không chặn ingest:** chunk được lưu và tìm được bằng keyword ngay. Vector được bổ sung ở nền theo lô (`EMBEDDING_BATCH_SIZE`); lỗi provider chỉ làm dừng lần chạy đó.
- **Tìm kiếm hybrid** (`SearchService`): keyword (tsquery tiền tố, AND rồi lùi về OR) và vector (`SET LOCAL hnsw.iterative_scan = strict_order` để lọc theo `user_id` không làm hụt kết quả) được gộp bằng RRF. Mọi truy vấn đều có `WHERE user_id = :me`.
- **`retrieveContext(userId, assignmentId, query, k)`**: điểm tích hợp cho Phase 2–3, dùng để đưa đoạn đề và mô tả hình liên quan nhất vào prompt tạo roadmap/hướng dẫn.

## Gọi LLM

- `OpenAiCompatibleHttp`: JDK HttpClient, connect timeout 10 giây, read timeout `LLM_REQUEST_TIMEOUT_SECONDS`. Retry tối đa 2 lần với backoff 1 s → 2 s, **chỉ** cho 429/5xx/408 từ provider; không retry khi timeout phía mình. Lỗi được phân loại (`AUTH_ERROR`, `INSUFFICIENT_CREDITS`, `MODEL_UNAVAILABLE`...), log chỉ ghi loại lỗi.
- Mọi request có `provider.data_collection = LLM_PROVIDER_DATA_COLLECTION` (mặc định `deny`).
- `llm_usage` ghi mỗi lần gọi: task (`EXTRACTION`, `EMBEDDING`...), model, outcome, token, latency, `usage.cost`. Không có nội dung.
- Quota: `LLM_MAX_REQUESTS_PER_USER_PER_DAY` đếm các lần gọi sinh nội dung/vision trong ngày (giờ Việt Nam); embedding có hạn mức tìm kiếm riêng.
- Model được kiểm tra khả năng nhận ảnh qua `GET /models` (cache 6 giờ). Nếu không tra được thì vẫn thử gọi.

## Database

| Migration | Nội dung |
|---|---|
| [V1](../backend/src/main/resources/db/migration/V1__init.sql) | Toàn bộ bảng PROJECT.md §10 + `username`, idempotency, `feedback_reports` |
| [V2](../backend/src/main/resources/db/migration/V2__attachment_ingestion_and_search.sql) | extension `vector` + `unaccent`, hàm `f_unaccent` (IMMUTABLE), cột trạng thái cho `attachments`, bảng `attachment_pages`, `content_chunks` (tsvector + vector), thêm task `EMBEDDING` |

`ddl-auto=validate` chỉ kiểm tra bảng có entity. Mọi thay đổi schema phải đi qua migration mới; không sửa migration đã chạy.

## Frontend

- `src/lib/api/client.ts`: base `/api/v1`, CSRF tự động, hỗ trợ `FormData` (không ép Content-Type JSON).
- Upload: `CreateAssignmentPage` tạo bài `IMAGE`/`PDF` rồi tải từng tệp. `ConfirmPromptPage` hỏi lại `/extraction` mỗi 2 giây khi `processing`, hiển thị trạng thái từng trang ("chữ + hình", "ảnh scan", "AI đã đọc N trang ảnh"), cảnh báo, cho thêm/xoá tệp, và chỉ cho xác nhận khi đã đọc xong.
- Tìm kiếm: ô tìm ở Dashboard (debounce 300 ms) → `SearchResults` hiện đoạn trích, trang và nhãn "Mô tả hình".
- Nội dung từ AI/người dùng luôn render dạng text.

## Bảo mật theo lớp

| Lớp | Biện pháp |
|---|---|
| Nginx | CSP, `X-Frame-Options: DENY`, `nosniff`, chặn `/actuator`, `client_max_body_size 12m`, lỗi 413/502 dạng JSON |
| Session/CSRF | `HttpOnly`, `SameSite=Lax`, đổi session id khi đăng nhập, CSRF cookie-to-header cho mọi thao tác ghi |
| Upload | magic bytes, allowlist, giới hạn dung lượng/trang/pixel, chặn nội dung chủ động trong PDF, PDFBox không thực thi script, key UUID chống path traversal, không có endpoint tải file, không lưu tên tệp |
| LLM | dữ liệu học sinh được đánh dấu là DỮ LIỆU trong prompt, output parse chặt, cảnh báo injection, `data_collection=deny`, không gửi username/email |
| Dữ liệu | ownership ở tầng truy vấn (404 thay vì 403), xoá cascade cả chunk/vector/file |
| Container | backend chạy non-root, db/backend không publish cổng |

## Giới hạn đã biết

- `BasicMalwareScanner` không phải antivirus. Trước production nên thêm ClamAV (container riêng) qua interface `MalwareScanner`.
- Hướng ảnh theo EXIF chưa được xoay tự động (model vision thường tự xử lý ảnh nghiêng).
- Session, bộ đếm đăng nhập sai và hàng đợi trích xuất (phần trong bộ nhớ) chỉ dành cho một instance backend. Hàng đợi vẫn an toàn khi restart vì trạng thái nằm trong DB.
- Classifier dùng ngưỡng cố định: trang có bảng kẻ nhiều đường có thể bị coi là MIXED, nên tốn thêm một lượt vision mô tả bảng.
- Chưa có Playwright E2E và kiểm thử accessibility tự động (Phase 4).
