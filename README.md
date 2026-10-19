# AI Study Guide

Trợ lý học tập cho học sinh THCS (lớp 6–9): giúp em **tự giải bài** bằng lộ trình các bước, câu hỏi gợi mở và gợi ý tăng dần — **không đưa đáp án**. Đặc tả đầy đủ nằm trong [PROJECT.md](PROJECT.md).

> **Trạng thái hiện tại: Phase 1 — Nền tảng.** Stack chạy được bằng một lệnh Docker Compose; tài khoản, bài tập (nhập text), xác nhận đề, tiến độ, thống kê và toàn bộ giao diện tiếng Việt đã hoạt động. Phần **gọi AI (tạo roadmap, chat theo bước) và upload ảnh/PDF chưa được triển khai** — xem [Trạng thái triển khai](#trạng-thái-triển-khai).
>
> Repo này **chưa sẵn sàng cho học sinh thật**. Chạy được bằng Compose không có nghĩa là đã đủ điều kiện production hay tuân thủ quy định về dữ liệu trẻ em — xem [Dữ liệu trẻ em và bảo mật](#dữ-liệu-trẻ-em-và-bảo-mật).

## Mục lục

- [Yêu cầu](#yêu-cầu)
- [Khởi động nhanh](#khởi-động-nhanh)
- [Cấu hình OpenRouter](#cấu-hình-openrouter)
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
# (Tuỳ chọn) điền OPENROUTER_API_KEY và OPENROUTER_MODEL trong .env
docker compose up --build -d
docker compose ps                                   # cả 3 service phải "healthy"
curl -f http://localhost:8080/
curl -f http://localhost:8080/api/v1/system/status  # {"status":"ok","llmConfigured":false,"language":"vi-VN"}
```

Mở **http://localhost:8080** → *Tạo tài khoản* → *Thêm bài tập*.

| Service    | Image / build              | Cổng                         | Ghi chú |
|------------|----------------------------|------------------------------|---------|
| `frontend` | `frontend/Dockerfile` (Nginx) | `8080` trên host → `80`   | SPA + proxy `/api/` sang backend |
| `backend`  | `backend/Dockerfile` (JRE 21) | không publish             | Spring Boot, tự chạy Flyway khi start |
| `db`       | `postgres:17-alpine`       | không publish                | Dữ liệu ở volume `postgres_data` |

**Không cần key OpenRouter để khởi động.** Khi thiếu key, mọi chức năng không dùng AI vẫn chạy; các nút dùng AI báo lỗi tiếng Việt `LLM_NOT_CONFIGURED` thay vì tạo nội dung giả.

## Cấu hình OpenRouter

1. Tạo tài khoản tại <https://openrouter.ai>, nạp credit nếu model yêu cầu, rồi tạo key tại <https://openrouter.ai/keys>.
2. Chọn **một** model cố định tại <https://openrouter.ai/models>. Nên chọn model:
   - viết tiếng Việt tốt với nội dung nhiều môn học;
   - có **vision (image input)** nếu sau này muốn đọc đề từ ảnh hoặc PDF scan;
   - có điều khoản lưu dữ liệu phù hợp. Kiểm tra cả cài đặt quyền riêng tư của tài khoản OpenRouter.
3. Điền vào `.env`:

   ```dotenv
   OPENROUTER_API_KEY=<key của bạn>
   OPENROUTER_MODEL=<provider>/<model-slug>
   ```

4. Khởi động lại backend: `docker compose up -d backend`. Kiểm tra `curl http://localhost:8080/api/v1/system/status` trả `"llmConfigured":true`.

Key chỉ được truyền vào container **backend**. Frontend không nhận key qua build args hay biến môi trường, và key không bao giờ xuất hiện trong response hay log. Client không được tự chọn model.

> Ở Phase 1, kể cả khi đã cấu hình key, endpoint AI vẫn trả `503 LLM_NOT_IMPLEMENTED` vì gateway OpenRouter chưa được viết (xem trạng thái bên dưới).

## Biến môi trường

Tất cả đều có giá trị mặc định trong [`.env.example`](.env.example) và [`compose.yaml`](compose.yaml).

| Biến | Mặc định | Ý nghĩa |
|---|---|---|
| `OPENROUTER_API_KEY` | *(trống)* | Key OpenRouter. Trống thì tính năng AI tắt. |
| `OPENROUTER_MODEL` | *(trống)* | Slug model cố định, ví dụ `provider/model-slug`. |
| `OPENROUTER_BASE_URL` | `https://openrouter.ai/api/v1` | Endpoint API. |
| `LLM_REQUEST_TIMEOUT_SECONDS` | `45` | Timeout mỗi request tới LLM. |
| `LLM_MAX_OUTPUT_TOKENS` | `1200` | Giới hạn token đầu ra. |
| `LLM_MAX_REQUESTS_PER_USER_PER_DAY` | `30` | Quota mỗi học sinh/ngày. |
| `UPLOAD_MAX_FILE_MB` | `10` | Dung lượng tối đa mỗi tệp. Nếu tăng, sửa cả `client_max_body_size` trong [frontend/nginx.conf](frontend/nginx.conf). |
| `UPLOAD_MAX_PDF_PAGES` | `10` | Số trang PDF tối đa. |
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
| Backend unit + integration (Testcontainers PostgreSQL 17) | `cd backend && ./mvnw verify` | JDK 21 + Docker |
| Frontend typecheck + Vitest | `docker run --rm -v "$PWD/frontend:/app" -v /app/node_modules -w /app node:22-alpine sh -c "npm ci && npm run typecheck && npm test"` | Docker |

Smoke test kiểm tra: trang `/`, SPA fallback, `/api/v1/system/status` qua Nginx, actuator không bị public, 401/403 dạng JSON tiếng Việt, CSRF, session cookie HttpOnly, đăng ký → tạo bài → xác nhận đề → roadmap trả 503 khi chưa có AI, thống kê, đăng xuất.

Kết quả lần kiểm chứng gần nhất (2026-10-19, Docker 29.8 / Compose v5.5): 3 service `healthy`, 0 lần restart; smoke 19/19; dữ liệu tài khoản, bài tập và tiến độ còn nguyên sau `down` → `up`; backend 29 test, frontend 10 test đều pass.

CI ([.github/workflows/ci.yml](.github/workflows/ci.yml)) chạy backend `verify`, frontend test/build và smoke test trên Compose.

## Xử lý sự cố

| Triệu chứng | Cách xử lý |
|---|---|
| `port is already allocated` / không mở được 8080 | Đổi `APP_PORT=8081` trong `.env`, chạy lại `docker compose up -d`, mở `http://localhost:8081`. |
| `backend` mãi `starting`/`unhealthy` | `docker compose logs backend`. Thường do DB chưa sẵn sàng hoặc sai `DATABASE_PASSWORD`. |
| Đổi `DATABASE_PASSWORD` sau lần chạy đầu → backend không kết nối được DB | PostgreSQL chỉ đặt mật khẩu khi khởi tạo volume. Đặt lại mật khẩu cũ, **hoặc** `docker compose down -v` (mất dữ liệu) rồi chạy lại. |
| Lỗi Flyway `checksum mismatch` | Đã sửa một migration đã chạy. Không sửa file migration cũ, hãy tạo `V2__...sql` mới. Trên máy dev có thể reset bằng `down -v`. |
| Trang báo "Tính năng AI chưa được cấu hình" | Bình thường khi `.env` chưa có key/model. Xem [Cấu hình OpenRouter](#cấu-hình-openrouter). |
| Trang báo "Tính năng AI đang được phát triển" | Đã có key nhưng Phase 2 chưa triển khai gateway. |
| `CSRF_INVALID` / "Phiên làm việc đã thay đổi" | Tải lại trang. Client tự lấy token mới và thử lại một lần. |
| Đăng nhập bị khoá 15 phút | Nhập sai mật khẩu 5 lần liên tiếp. Đợi 15 phút hoặc khởi động lại backend (bộ đếm nằm trong bộ nhớ). |
| Bị đăng xuất sau khi restart backend | Session lưu trong bộ nhớ của backend. Dữ liệu không mất, chỉ cần đăng nhập lại. |
| Build lỗi tải dependency | Kiểm tra mạng/proxy; lần build đầu cần internet để tải Maven/npm packages. |
| Git Bash trên Windows: `mvnw` báo `\r` | Repo dùng `.gitattributes` với `eol=lf`. Clone lại hoặc chạy `git add --renormalize .`. Docker build đã tự xử lý trường hợp này. |

## Cấu trúc repo

```text
.
├── PROJECT.md              # Đặc tả sản phẩm + kỹ thuật (nguồn sự thật)
├── compose.yaml            # Docker Compose duy nhất (db, backend, frontend)
├── .env.example            # Mẫu cấu hình, không có secret
├── backend/                # Java 21, Spring Boot 3.5.16, Maven Wrapper
│   ├── src/main/java/com/aistudyguide/
│   │   ├── auth/           # đăng ký, đăng nhập, /me, consent placeholder
│   │   ├── security/       # session cookie, CSRF cho SPA, JSON 401/403
│   │   ├── assignment/     # bài tập, xác nhận đề, ownership
│   │   ├── roadmap/ progress/ tutoring/   # roadmap, tiến độ tự đánh dấu, hội thoại
│   │   ├── analytics/      # thống kê, báo cáo "AI đã đưa đáp án"
│   │   ├── llm/            # cấu hình OpenRouter (gateway: Phase 2)
│   │   ├── storage/        # interface StorageService (implementation: Phase 2)
│   │   ├── health/         # /api/v1/system/status
│   │   └── common/         # lỗi chuẩn tiếng Việt, requestId, chuẩn hoá text
│   └── src/main/resources/ # application*.yml, Flyway V1, prompts/ có version
├── frontend/               # React 19, TypeScript, Vite 7, Tailwind 4, TanStack Query
│   ├── nginx.conf          # SPA fallback, /api proxy, security headers
│   └── src/{app,pages,features,components,lib}
├── infra/scripts/smoke.sh  # smoke test Compose
├── docs/                   # api, architecture, data-retention, llm-evaluation
└── tests/ai-safety-cases/  # bộ ca kiểm thử chống lộ đáp án / prompt injection
```

## Trạng thái triển khai

| Hạng mục (PROJECT.md §15) | Trạng thái |
|---|---|
| Monorepo, Compose một lệnh, Dockerfiles multi-stage, healthchecks | ✅ Xong, đã kiểm chứng |
| Spring Boot + PostgreSQL 17 + Flyway V1 (toàn bộ schema §10) + `ddl-auto=validate` | ✅ |
| Đăng ký bằng bút danh/username, session cookie HttpOnly, CSRF, khoá tạm khi đăng nhập sai | ✅ |
| `/me` xem/sửa/xoá tài khoản (xoá cascade toàn bộ dữ liệu) | ✅ |
| Bài tập nhập text: tạo (idempotency key), danh sách lọc theo môn, chi tiết, xác nhận đề, xoá | ✅ |
| Ownership check mọi endpoint (trả 404, không tiết lộ tài nguyên của người khác) | ✅ có test |
| Tiến độ bước tự đánh dấu, thống kê, báo cáo feedback | ✅ (cần roadmap để dùng thật) |
| UI tiếng Việt: đăng nhập, đăng ký, dashboard, thêm bài, xác nhận đề, roadmap, học theo bước, thống kê, cài đặt, quyền riêng tư | ✅ |
| Prompt có version (`prompts/roadmap.txt`, `prompts/guide-step.txt`) | ✅ soạn sẵn, chưa dùng |
| **OpenRouter gateway** (RestClient, timeout, retry 429/5xx, quota, usage log), parse + validate roadmap JSON, leakage guard | ⏳ Phase 2: hiện endpoint trả 503 |
| **Upload ảnh/PDF**, PDFBox, vision, retention file | ⏳ Phase 2: hiện trả `INPUT_TYPE_NOT_AVAILABLE` / 501 |
| **Chat theo bước**, hint 1→3, safety redirect | ⏳ Phase 3: hiện trả 503, lịch sử đọc được |
| Runner cho bộ AI safety cases, E2E Playwright, accessibility audit | ⏳ Phase 3–4 |
| Xuất dữ liệu cá nhân | ⏳ chưa làm |

Gợi ý thứ tự cho Phase 2: `llm/OpenRouterClient` → `roadmap/RoadmapGenerator` (dùng `prompts/roadmap.txt`, validate schema + leakage, tái tạo tối đa 1 lần) → ghi `llm_usage` + quota → `storage/LocalFileStorageService` + attachment pipeline.

## Dữ liệu trẻ em và bảo mật

- **Chưa tuân thủ pháp lý.** Checkbox "đã đọc cùng bố mẹ" khi đăng ký chỉ là **placeholder**: hệ thống ghi `consent_records` với `verified_at = NULL` và không coi đó là bằng chứng đồng ý. Trước khi pilot với học sinh thật, cần người có chuyên môn rà soát quy định hiện hành của Việt Nam về bảo vệ dữ liệu cá nhân và trẻ em, cơ chế xác minh phụ huynh/người giám hộ, chính sách retention và quyền xoá. Xem [docs/data-retention.md](docs/data-retention.md).
- Chỉ thu thập dữ liệu tối thiểu: bút danh, username, lớp, mật khẩu (BCrypt), email tuỳ chọn. Không hỏi tên thật, trường, địa chỉ hay số điện thoại.
- Mật khẩu hash bằng BCrypt (cost 11). Session cookie `SG_SESSION` có `HttpOnly` và `SameSite=Lax`; CSRF bắt buộc cho mọi thao tác ghi. Không dùng JWT hay localStorage token.
- Log chỉ ghi requestId, loại lỗi, status. Không ghi đề bài, chat hay mật khẩu. Actuator không được public qua Nginx.
- Nginx đặt CSP, `X-Frame-Options: DENY`, `nosniff`. UI render nội dung từ người dùng/AI dưới dạng text thuần.
- **Chạy local qua HTTP** (`SESSION_COOKIE_SECURE=false`) chỉ dùng cho phát triển. Môi trường thật cần HTTPS, `SESSION_COOKIE_SECURE=true`, mật khẩu DB mạnh quản lý bằng secrets manager, backup và giám sát.
- Khi dùng AI, đề bài đã xác nhận được gửi cho bên thứ ba (OpenRouter và nhà cung cấp model). Người dùng được thông báo việc này ở trang đăng ký và trang [Quyền riêng tư](http://localhost:8080/privacy).

## Tài liệu khác

- [docs/api.md](docs/api.md): REST API v1, mã lỗi, ví dụ.
- [docs/architecture.md](docs/architecture.md): kiến trúc, luồng request, quyết định kỹ thuật.
- [docs/data-retention.md](docs/data-retention.md): dữ liệu thu thập, thời hạn lưu, quy trình xoá (bản nháp).
- [docs/llm-evaluation.md](docs/llm-evaluation.md): cách chọn model, chỉ số, release gate chống lộ đáp án.
- [tests/ai-safety-cases/README.md](tests/ai-safety-cases/README.md): bộ ca kiểm thử AI.
- [CLAUDE.md](CLAUDE.md): hướng dẫn cho coding agent làm việc trên repo.
