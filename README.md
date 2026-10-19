# AI Study Guide

Trợ lý học tập cho học sinh THCS (lớp 6–9): giúp em **tự giải bài** bằng lộ trình các bước, câu hỏi gợi mở và gợi ý tăng dần — **không đưa đáp án**. Đặc tả đầy đủ nằm trong [PROJECT.md](PROJECT.md).

> **Trạng thái hiện tại: Phase 1 xong + phần ingest tài liệu của Phase 2.** Stack chạy bằng một lệnh Docker Compose. Đã có: tài khoản, bài tập (gõ đề **hoặc tải ảnh/PDF**), đọc PDF scan và mô tả hình vẽ bằng model vision, **ingest vào PostgreSQL + pgvector**, tìm kiếm hybrid, xác nhận đề, tiến độ, thống kê, toàn bộ giao diện tiếng Việt. **Tạo roadmap và chat theo bước chưa được triển khai** — xem [Trạng thái triển khai](#trạng-thái-triển-khai).
>
> Repo này **chưa sẵn sàng cho học sinh thật**. Chạy được bằng Compose không có nghĩa là đã đủ điều kiện production hay tuân thủ quy định về dữ liệu trẻ em — xem [Dữ liệu trẻ em và bảo mật](#dữ-liệu-trẻ-em-và-bảo-mật).

## Mục lục

- [Yêu cầu](#yêu-cầu)
- [Khởi động nhanh](#khởi-động-nhanh)
- [Cấu hình OpenRouter và embedding](#cấu-hình-openrouter-và-embedding)
- [Tải ảnh/PDF và tìm kiếm](#tải-ảnhpdf-và-tìm-kiếm)
- [Biến môi trường](#biến-môi-trường)
- [Lệnh thường dùng](#lệnh-thường-dùng)
- [Kiểm thử](#kiểm-thử)
- [Xử lý sự cố](#xử-lý-sự-cố)
- [Cấu trúc repo](#cấu-trúc-repo)
- [Trạng thái triển khai](#trạng-thái-triển-khai)
- [Dữ liệu trẻ em và bảo mật](#dữ-liệu-trẻ-em-và-bảo-mật)
- [Tài liệu khác](#tài-liệu-khác)

## Yêu cầu

Máy chỉ cần:

- **Git**
- **Docker Engine hoặc Docker Desktop** kèm **Docker Compose v2** (`docker compose version`)

Không cần cài Java, Maven, Node.js hay PostgreSQL trên máy host: mọi bước build, migration và chạy đều diễn ra trong container. Lần build đầu tải image và dependencies nên mất vài phút.

## Khởi động nhanh

```bash
git clone <repository-url>
cd ai-study-guide
cp .env.example .env
# (Tuỳ chọn) điền OPENROUTER_API_KEY, OPENROUTER_MODEL, EMBEDDING_MODEL trong .env
docker compose up --build -d
docker compose ps                                   # cả 3 service phải "healthy"
curl -f http://localhost:8080/
curl -f http://localhost:8080/api/v1/system/status
# {"status":"ok","llmConfigured":false,"embeddingConfigured":false,"language":"vi-VN"}
```

Mở **http://localhost:8080** → *Tạo tài khoản* → *Thêm bài tập*.

| Service    | Image / build                     | Cổng                    | Ghi chú |
|------------|-----------------------------------|-------------------------|---------|
| `frontend` | `frontend/Dockerfile` (Nginx)     | `8080` trên host → `80` | SPA + proxy `/api/` sang backend |
| `backend`  | `backend/Dockerfile` (JRE 21)     | không publish           | Spring Boot, tự chạy Flyway khi start; file upload ở volume `uploads_data` |
| `db`       | `pgvector/pgvector:0.8.7-pg17`    | không publish           | PostgreSQL 17 + pgvector + unaccent; dữ liệu ở volume `postgres_data` |

**Không cần key nào để khởi động.** Khi thiếu key, mọi chức năng không dùng AI vẫn chạy: PDF có chữ vẫn được đọc, ingest và tìm kiếm theo từ khoá. Phần cần AI (đọc ảnh, tạo roadmap) báo lỗi tiếng Việt thay vì tạo nội dung giả.

## Cấu hình OpenRouter và embedding

Hệ thống dùng **hai model cố định**, cả hai lấy từ `.env`; client không bao giờ được tự chọn model:

| Vai trò | Biến | Dùng để | Yêu cầu |
|---|---|---|---|
| Model chính (chat + vision) | `OPENROUTER_MODEL` | Đọc ảnh/PDF scan, mô tả hình vẽ; sau này tạo roadmap và hướng dẫn | Viết tiếng Việt tốt; **có vision (image input)** nếu muốn đọc ảnh |
| Model embedding | `EMBEDDING_MODEL` | Biến nội dung đề/tệp thành vector để tìm kiếm ngữ nghĩa | Hỗ trợ tiếng Việt; số chiều ≤ 2000 để có HNSW index |

1. Tạo key tại <https://openrouter.ai/keys> và nạp credit nếu model yêu cầu.
2. Chọn model chính tại <https://openrouter.ai/models>. Backend tự kiểm tra model có nhận ảnh hay không (`architecture.input_modalities`); nếu không có vision, trang ảnh sẽ được đánh dấu "cần em gõ lại".
3. Chọn model embedding: xem danh sách bằng `curl https://openrouter.ai/api/v1/embeddings/models` (ví dụ `openai/text-embedding-3-small`, 1536 chiều).
4. Điền vào `.env`:

   ```dotenv
   OPENROUTER_API_KEY=<key của bạn>
   OPENROUTER_MODEL=<provider>/<model-có-vision>
   EMBEDDING_MODEL=<provider>/<embedding-model>
   # EMBEDDING_API_KEY / EMBEDDING_BASE_URL: để trống thì dùng chung OpenRouter
   # EMBEDDING_DIMENSIONS=0: dùng số chiều mặc định của model
   ```

5. Áp dụng: `docker compose up -d backend`. Kiểm tra `curl http://localhost:8080/api/v1/system/status` trả `"llmConfigured":true,"embeddingConfigured":true`.

Khi bật embedding sau, hoặc đổi sang model embedding khác, backend **tự embed bù** toàn bộ nội dung cũ ở nền (job chạy mỗi phút). Không cần chạy lệnh gì thêm.

Mặc định mọi request gửi kèm `provider.data_collection = "deny"` (`LLM_PROVIDER_DATA_COLLECTION`): OpenRouter chỉ định tuyến tới provider **không lưu và không huấn luyện** trên dữ liệu. Một số model không có provider nào đáp ứng điều kiện này và sẽ báo lỗi. Khi đó nên chọn model khác thay vì nới chính sách.

Key chỉ được truyền vào container **backend**: không có trong frontend, không có trong response, không có trong log.

> Tạo roadmap và chat theo bước vẫn trả `503 LLM_NOT_IMPLEMENTED` kể cả khi đã có key, vì phần này chưa được viết.

## Tải ảnh/PDF và tìm kiếm

Luồng xử lý (chi tiết ở [docs/architecture.md](docs/architecture.md#ingest-tệp-đính-kèm)):

1. **Thêm bài tập → Tải ảnh hoặc PDF** (JPG/PNG/WEBP/PDF, tối đa 5 tệp × 10 MB, PDF ≤ 10 trang).
2. Backend kiểm tra loại tệp thật bằng magic bytes, chặn PDF có JavaScript, Launch hoặc tệp nhúng (kể cả khi nằm trong object stream nén), chặn ảnh quá lớn, rồi lưu file vào volume riêng tư. Response trả `202` ngay; việc đọc tệp chạy nền.
3. Mỗi trang PDF được phân loại:
   - **chữ** → dùng text layer, không gọi AI;
   - **trang scan / ảnh chụp** → render thành ảnh, model vision **chép lại đề** và mô tả hình;
   - **chữ + hình vẽ/sơ đồ/bảng** (ảnh nhúng ≥ 4% trang, hoặc nhiều nét vẽ vector) → giữ text layer, model vision **chỉ mô tả hình** (nhãn, số đo, số liệu), không giải bài;
   - **trang trắng** → bỏ qua.
4. Nội dung từng trang lưu ở `attachment_pages`, được cắt chunk vào `content_chunks`: **full-text index ngay**, embedding (pgvector) chạy nền.
5. Màn hình *Kiểm tra lại đề bài* tự cập nhật khi đọc xong. Học sinh sửa chữ và mô tả hình nếu sai, rồi xác nhận. Không có AI hoặc ảnh quá mờ → báo "cần em gõ lại", **không bịa nội dung**.
6. Ô **Tìm trong bài tập của em** ở Dashboard tìm trong đề đã xác nhận, nội dung tệp và mô tả hình. Gõ không dấu cũng tìm được. Có embedding thì tìm cả theo nghĩa (hybrid, gộp bằng Reciprocal Rank Fusion).

File ảnh/PDF gốc tự xoá sau `UPLOAD_RETENTION_DAYS` (mặc định 7 ngày). Nội dung đã trích xuất, chunk và vector được giữ theo vòng đời bài tập, và bị xoá cùng bài hoặc tài khoản.

## Biến môi trường

Tất cả đều có giá trị mặc định trong [`.env.example`](.env.example) và [`compose.yaml`](compose.yaml).

| Biến | Mặc định | Ý nghĩa |
|---|---|---|
| `OPENROUTER_API_KEY` | *(trống)* | Key OpenRouter. Trống thì tắt vision và các tính năng AI. |
| `OPENROUTER_MODEL` | *(trống)* | Slug model chính cố định (nên có vision). |
| `OPENROUTER_BASE_URL` | `https://openrouter.ai/api/v1` | Endpoint API. |
| `LLM_PROVIDER_DATA_COLLECTION` | `deny` | `deny` = chỉ dùng provider không lưu/huấn luyện trên dữ liệu. |
| `LLM_REQUEST_TIMEOUT_SECONDS` | `45` | Timeout mỗi request tới LLM/embedding. |
| `LLM_MAX_OUTPUT_TOKENS` | `1200` | Giới hạn token đầu ra mặc định. |
| `LLM_MAX_REQUESTS_PER_USER_PER_DAY` | `30` | Quota AI mỗi học sinh/ngày. **Mỗi trang cần vision tính là 1 lượt.** |
| `EMBEDDING_MODEL` | *(trống)* | Slug model embedding. Trống thì chỉ tìm theo từ khoá. |
| `EMBEDDING_API_KEY` / `EMBEDDING_BASE_URL` | *(trống)* | Trống thì dùng chung OpenRouter. Có thể trỏ tới API OpenAI-compatible khác. |
| `EMBEDDING_DIMENSIONS` | `0` | `0` = số chiều mặc định của model; > 0 thì gửi tham số `dimensions`. |
| `EMBEDDING_MAX_SEARCHES_PER_USER_PER_DAY` | `200` | Số lượt tìm kiếm ngữ nghĩa/ngày. Vượt thì tự hạ về tìm theo từ khoá. |
| `UPLOAD_MAX_FILE_MB` | `10` | Dung lượng tối đa mỗi tệp. Nếu tăng, sửa cả `client_max_body_size` trong [frontend/nginx.conf](frontend/nginx.conf). |
| `UPLOAD_MAX_PDF_PAGES` | `10` | Số trang PDF tối đa. |
| `UPLOAD_MAX_FILES_PER_ASSIGNMENT` | `5` | Số tệp tối đa mỗi bài. |
| `UPLOAD_RETENTION_DAYS` | `7` | Số ngày giữ file gốc. |
| `DATABASE_PASSWORD` | `local-dev-only-change-me` | Mật khẩu PostgreSQL (dùng chung cho `db` và `backend`). |
| `APP_PORT` | `8080` | Cổng public trên host. |
| `SESSION_COOKIE_SECURE` | `false` | `true` khi chạy sau HTTPS. `false` chỉ dùng cho `http://localhost`. |
| `APP_DEFAULT_LOCALE` | `vi-VN` | Ngôn ngữ mặc định. |

Các giới hạn trên là **mặc định đề xuất**, cần hiệu chỉnh qua kiểm thử và tải thực tế.

## Lệnh thường dùng

```bash
docker compose up --build -d      # build và chạy (hoặc khởi động lại, dữ liệu không mất)
docker compose ps                 # trạng thái + health
docker compose logs -f backend    # xem log backend
docker compose down               # dừng, GIỮ database và file upload
docker compose down -v            # ⚠️ XOÁ TOÀN BỘ dữ liệu local (database + uploads), không khôi phục được
```

Nếu có `make`: `make up`, `make down`, `make logs`, `make smoke`, `make reset` (= `down -v`). `make` chỉ là tiện ích, không bắt buộc.

## Kiểm thử

| Loại | Lệnh | Cần gì |
|---|---|---|
| Smoke test stack Compose | `sh infra/scripts/smoke.sh` | stack đang chạy, `curl` |
| Kiểm tra dữ liệu còn sau restart | làm theo hướng dẫn mà smoke test in ra ở cuối | như trên |
| Backend unit + integration (Testcontainers pgvector/PG17) | `cd backend && ./mvnw verify` | JDK 21 + Docker |
| Frontend typecheck + Vitest | `docker run --rm -v "$PWD/frontend:/app" -v /app/node_modules -w /app node:22-alpine sh -c "npm ci && npm run typecheck && npm test"` | Docker |

Smoke test kiểm tra: trang `/`, SPA fallback, `/api/v1/system/status` qua Nginx, actuator không bị public, 401/403 JSON tiếng Việt, CSRF, session cookie HttpOnly, đăng ký → tạo bài → xác nhận đề → roadmap trả 503, **upload PDF → ingest theo trang → tìm thấy bằng truy vấn có dấu**, tệp giả mạo bị 415, ảnh khi chưa có AI → "cần em gõ lại", đăng xuất. Khi đã cấu hình AI, smoke test **không** upload ảnh để tránh tốn phí.

Luồng vision + embedding được kiểm thử tự động với **OpenRouter giả** chạy qua HTTP thật (`FakeOpenRouter`, chỉ có trong test). Các ca được kiểm tra: PDF scan → chép đề, PDF có hình → mô tả hình, embedding → pgvector + HNSW index, hybrid search, `llm_usage`, request gửi kèm `data_collection=deny` và không chứa thông tin cá nhân của học sinh. Với model thật, xem [docs/llm-evaluation.md](docs/llm-evaluation.md).

Kết quả lần kiểm chứng gần nhất (2026-10-19, Docker 29.8 / Compose v5.5): 3 service `healthy`; smoke 27/27; backend 51 test (22 unit + 29 integration), frontend 13 test đều pass; render PDF trong container (font DejaVu) chạy được. **Chưa** kiểm chứng với OpenRouter thật vì chưa có key.

CI ([.github/workflows/ci.yml](.github/workflows/ci.yml)) chạy backend `verify`, frontend test/build và smoke test trên Compose.

## Xử lý sự cố

| Triệu chứng | Cách xử lý |
|---|---|
| `port is already allocated` / không mở được 8080 | Đổi `APP_PORT=8081` trong `.env`, chạy lại `docker compose up -d`, mở `http://localhost:8081`. |
| Nâng cấp từ bản trước (image `postgres:17-alpine`) → backend lỗi `extension "vector" is not available` hoặc cảnh báo collation | Image DB đã đổi sang `pgvector/pgvector` (Debian). Trên máy dev: `docker compose down -v` (**mất dữ liệu local**) rồi `up` lại. Nếu cần giữ dữ liệu: `pg_dump` từ container cũ rồi restore vào container mới. |
| `backend` mãi `starting`/`unhealthy` | `docker compose logs backend`. Thường do DB chưa sẵn sàng hoặc sai `DATABASE_PASSWORD`. |
| Đổi `DATABASE_PASSWORD` sau lần chạy đầu → backend không kết nối được DB | PostgreSQL chỉ đặt mật khẩu khi khởi tạo volume. Đặt lại mật khẩu cũ, **hoặc** `docker compose down -v` (mất dữ liệu). |
| Lỗi Flyway `checksum mismatch` | Đã sửa một migration đã chạy. Không sửa migration cũ, hãy tạo `V3__...sql`. Trên máy dev có thể reset bằng `down -v`. |
| Tệp báo "Cần em gõ lại" kèm "AI đọc ảnh chưa được cấu hình" | Chưa có `OPENROUTER_API_KEY`/`OPENROUTER_MODEL`. Điền vào `.env` rồi `docker compose up -d backend`, sau đó tải tệp lại. |
| "Mô hình AI đang dùng không đọc được ảnh" | Model đã chọn không có vision. Chọn model có input `image`. |
| "Dịch vụ AI tạm thời không dùng được" khi đọc tệp | Key sai, hết credit, hoặc không có provider thoả `data_collection=deny` cho model đó. Xem `docker compose logs backend` (log chỉ ghi loại lỗi, ví dụ `AUTH_ERROR`, `MODEL_UNAVAILABLE`). |
| Kết quả tìm kiếm ghi "tìm theo từ khoá" dù đã cấu hình embedding | Kiểm tra `embeddingConfigured` trong `/system/status`, và đợi job embed bù (≤ 1 phút). Học sinh vượt `EMBEDDING_MAX_SEARCHES_PER_USER_PER_DAY` cũng bị hạ về từ khoá. |
| Log báo `Embedding has N dimensions (> 2000)` | Model embedding quá nhiều chiều để có HNSW index; vẫn tìm được nhưng quét tuần tự. Đặt `EMBEDDING_DIMENSIONS` (nếu model hỗ trợ) hoặc chọn model khác. |
| Upload báo 413 | Tệp > 10 MB (hoặc > 12 MB ở Nginx). |
| `CSRF_INVALID` / "Phiên làm việc đã thay đổi" | Tải lại trang. Client tự lấy token mới và thử lại một lần. |
| Đăng nhập bị khoá 15 phút | Nhập sai mật khẩu 5 lần liên tiếp. Đợi 15 phút hoặc khởi động lại backend. |
| Bị đăng xuất sau khi restart backend | Session lưu trong bộ nhớ backend. Dữ liệu không mất; tệp đang đọc dở sẽ tự được xử lý lại. |
| Git Bash trên Windows: `mvnw` báo `\r` | Repo dùng `.gitattributes` với `eol=lf`. Clone lại hoặc `git add --renormalize .`. |

## Cấu trúc repo

```text
.
├── PROJECT.md              # Đặc tả sản phẩm + kỹ thuật (nguồn sự thật)
├── compose.yaml            # Docker Compose duy nhất (db pgvector, backend, frontend)
├── .env.example            # Mẫu cấu hình, không có secret
├── backend/                # Java 21, Spring Boot 3.5.16, Maven Wrapper
│   ├── src/main/java/com/aistudyguide/
│   │   ├── auth/ security/        # tài khoản, session cookie, CSRF
│   │   ├── assignment/            # bài tập, xác nhận đề, ownership
│   │   ├── attachment/            # upload, quét tệp, phân tích PDF, vision, ingest theo trang
│   │   ├── retrieval/             # chunking, pgvector, embedding, tìm kiếm hybrid
│   │   ├── llm/                   # OpenRouter client, usage/quota, prompt có version
│   │   ├── storage/               # lưu file riêng tư, dọn file sau commit
│   │   ├── roadmap/ progress/ tutoring/ analytics/ health/ common/
│   └── src/main/resources/        # application*.yml, Flyway V1–V2, prompts/
├── frontend/               # React 19, TypeScript, Vite 7, Tailwind 4, TanStack Query
├── infra/scripts/          # smoke.sh + fixtures (PDF/PNG tự sinh)
├── docs/                   # api, architecture, data-retention, llm-evaluation
└── tests/ai-safety-cases/  # bộ ca kiểm thử chống lộ đáp án / prompt injection / đọc tệp
```

## Trạng thái triển khai

| Hạng mục (PROJECT.md §15) | Trạng thái |
|---|---|
| Monorepo, Compose một lệnh, Dockerfiles multi-stage, healthchecks | ✅ đã kiểm chứng |
| Spring Boot + PostgreSQL 17 + pgvector + Flyway V1–V2, `ddl-auto=validate` | ✅ |
| Đăng ký bút danh/username, session HttpOnly, CSRF, khoá tạm khi đăng nhập sai | ✅ |
| `/me` xem/sửa/xoá tài khoản (xoá cascade cả file, chunk, vector) | ✅ |
| Bài tập nhập text: tạo (idempotency), danh sách, chi tiết, xác nhận đề, xoá | ✅ |
| **Upload ảnh/PDF**: magic bytes, chặn nội dung chủ động, giới hạn dung lượng/trang/kích thước ảnh, lưu riêng tư, xử lý nền | ✅ |
| **PDF có hình**: phân loại trang, render + vision chép trang scan, vision mô tả hình vẽ/sơ đồ/bảng | ✅ (đã test với OpenRouter giả, **chưa** test với model thật) |
| **Ingest**: `attachment_pages` → `content_chunks` (tsvector + pgvector), embed bù, đổi model thì embed lại | ✅ |
| **Tìm kiếm** hybrid (không dấu + ngữ nghĩa, RRF), `retrieveContext` cho Phase 2 | ✅ |
| Xoá file gốc sau 7 ngày, dọn file mồ côi, xử lý lại việc dở dang sau restart | ✅ |
| Ownership mọi endpoint (404, không lộ tài nguyên người khác) | ✅ có test |
| Tiến độ bước tự đánh dấu, thống kê, báo cáo feedback | ✅ |
| UI tiếng Việt đủ các màn hình MVP + upload + tìm kiếm | ✅ |
| **Tạo roadmap** (prompt `roadmap.txt` + `retrieveContext`, validate schema + leakage) | ⏳ Phase 2: hiện trả 503 |
| **Chat theo bước**, hint 1→3, safety redirect | ⏳ Phase 3: hiện trả 503 |
| Antivirus thật (ClamAV) thay `BasicMalwareScanner`, sửa hướng ảnh theo EXIF | ⏳ trước production |
| Runner cho AI safety cases, E2E Playwright, accessibility audit, xuất dữ liệu | ⏳ Phase 3–4 |

Gợi ý tiếp theo: `roadmap/RoadmapGenerator` dùng `OpenRouterChatClient` + `SearchService.retrieveContext(userId, assignmentId, ...)` để đưa các đoạn đề và mô tả hình liên quan vào prompt.

## Dữ liệu trẻ em và bảo mật

- **Chưa tuân thủ pháp lý.** Checkbox "đã đọc cùng bố mẹ" khi đăng ký chỉ là **placeholder** (`consent_records.verified_at = NULL`). Trước khi pilot với học sinh thật, cần người có chuyên môn rà soát quy định hiện hành của Việt Nam về dữ liệu cá nhân và trẻ em. Xem [docs/data-retention.md](docs/data-retention.md).
- Chỉ thu thập dữ liệu tối thiểu: bút danh, username, lớp, mật khẩu (BCrypt), email tuỳ chọn. **Không lưu tên tệp gốc** (thường chứa tên thật). Prompt vision yêu cầu bỏ qua họ tên, lớp, trường có trong ảnh.
- **Bên thứ ba:** khi bật AI, ảnh trang đề được gửi tới model vision, còn nội dung đề/tệp đã trích xuất được gửi tới model embedding (qua OpenRouter, mặc định `data_collection=deny`). Không gửi username, email hay mật khẩu. Người dùng được thông báo ở trang đăng ký và trang Quyền riêng tư.
- File upload nằm ở volume riêng tư, không có endpoint tải file gốc, storage key là UUID ngẫu nhiên.
- Session cookie `SG_SESSION` có `HttpOnly` và `SameSite=Lax`; CSRF bắt buộc cho mọi thao tác ghi. Không dùng JWT.
- Log chỉ ghi requestId, loại lỗi, status. Không ghi đề bài, nội dung tệp, chat hay mật khẩu.
- Chạy local qua HTTP (`SESSION_COOKIE_SECURE=false`) chỉ dùng cho phát triển. Môi trường thật cần HTTPS, secrets manager, backup mã hoá và antivirus thật.

## Tài liệu khác

- [docs/api.md](docs/api.md): REST API v1, mã lỗi, ví dụ.
- [docs/architecture.md](docs/architecture.md): kiến trúc, pipeline ingest, pgvector, quyết định kỹ thuật.
- [docs/data-retention.md](docs/data-retention.md): dữ liệu thu thập, thời hạn lưu, quy trình xoá (bản nháp).
- [docs/llm-evaluation.md](docs/llm-evaluation.md): chọn model chính, model embedding, release gate.
- [tests/ai-safety-cases/README.md](tests/ai-safety-cases/README.md): bộ ca kiểm thử AI.
- [CLAUDE.md](CLAUDE.md): hướng dẫn cho coding agent làm việc trên repo.
