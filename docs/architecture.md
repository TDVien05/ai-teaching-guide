# Kiến trúc

Tài liệu này mô tả hệ thống **như đang được triển khai**. Các quyết định gốc nằm ở PROJECT.md §7 và §17–18; khi hai nơi khác nhau, PROJECT.md §17–19 được ưu tiên.

## Tổng quan

```text
Trình duyệt (React SPA, tiếng Việt)
   │  http://localhost:8080   — cùng origin, cookie SG_SESSION + XSRF-TOKEN
   ▼
frontend (nginx:alpine)
   ├── /            → dist/ (SPA fallback về index.html)
   ├── /api/        → proxy_pass http://backend:8080   (giữ nguyên /api/v1/...)
   └── /actuator    → 404 (không public)
   │
   ▼
backend (Spring Boot 3.5, Java 21, Spring MVC đồng bộ)
   ├── RequestIdFilter → Spring Security (session, CSRF, JSON 401/403)
   ├── auth / assignment / roadmap / progress / tutoring / analytics
   ├── llm (LlmProperties, LlmAvailability → OpenRouter gateway ở Phase 2)
   └── storage (StorageService → /app/uploads ở Phase 2)
   │                                   │ (Phase 2) HTTPS
   ▼                                   ▼
db (postgres:17-alpine)            OpenRouter /chat/completions (một model cố định từ ENV)
   volume postgres_data            volume uploads_data → /app/uploads (private)
```

Compose: [compose.yaml](../compose.yaml). Chỉ `frontend` publish cổng (`${APP_PORT:-8080}:80`). `backend` chờ `db` healthy (`pg_isready`), `frontend` chờ `backend` healthy (`/actuator/health/readiness`, kiểm tra bằng BusyBox `wget` có sẵn trong image Alpine).

## Backend

### Package

| Package | Trách nhiệm |
|---|---|
| `common` | `ApiException`, `ErrorResponse`, `GlobalExceptionHandler` (thông điệp tiếng Việt), `RequestIdFilter` (MDC + `X-Request-Id`), `TextNormalizer`, `PageResponse` |
| `security` | `SecurityConfig`, `SpaCsrfTokenRequestHandler`, `JsonSecurityHandlers`, `AppUserPrincipal`, `AppUserDetailsService` |
| `auth` | `User`, `ConsentRecord`, `AuthService` (register/login + đổi session id + xoay CSRF token), `LoginAttemptLimiter`, `AuthController`, `MeController` |
| `assignment` | `Assignment`, `AssignmentService` (ownership, idempotency, xác nhận đề, kiểm tra điều kiện tạo roadmap), `Subjects` |
| `roadmap` | `Roadmap`, `RoadmapStep`, `RoadmapStepRepository.findOwned` (ownership cho `/steps/**`) |
| `progress` | `StepProgress` (tự đánh dấu), `ProgressController` |
| `tutoring` | `Conversation`, `Message`, `StepMessageController` |
| `analytics` | `StatisticsController` (JdbcClient, tính trực tiếp từ bảng nguồn), `FeedbackReport` |
| `llm` | `LlmProperties` (không bao giờ in key), `LlmAvailability` |
| `storage` | `UploadProperties`, interface `StorageService` |
| `health` | `SystemStatusController` |

Entity không khai báo quan hệ JPA (chỉ lưu khoá ngoại dạng `UUID`). Cách này giữ query rõ ràng và tránh lazy-loading ngoài transaction (`open-in-view=false`). Xoá dữ liệu dựa vào `ON DELETE CASCADE` trong Flyway.

### Luồng request đã xác thực

1. `RequestIdFilter` gán requestId vào MDC. Log pattern có `[requestId]`.
2. Spring Security nạp `SecurityContext` từ `HttpSession`. `SpaCsrfTokenRequestHandler` đảm bảo cookie `XSRF-TOKEN` tồn tại và kiểm tra header `X-XSRF-TOKEN` cho request ghi.
3. Controller nhận `@AuthenticationPrincipal AppUserPrincipal` (chỉ có `id` và `username`).
4. Service luôn truy vấn bằng cặp `(resourceId, userId)`; không thấy thì `ApiException.notFound()`.
5. Lỗi được `GlobalExceptionHandler` chuyển thành `ErrorResponse`. Ngoại lệ không lường trước chỉ log tên lớp kèm stacktrace, **không** log payload.

### Database

[V1__init.sql](../backend/src/main/resources/db/migration/V1__init.sql) tạo toàn bộ bảng của PROJECT.md §10, cộng thêm:

- `users.username` (unique, không phân biệt hoa thường): đăng nhập không cần email.
- `assignments.input_type`, `draft_prompt_text`, `confirmed_at`, `idempotency_key` (unique theo user).
- `attachments.page_count`, `extracted_text`, `extraction_warning`; `roadmaps.topic`; `step_progress.hints_requested`, `updated_at`; `messages.hint_level`; `llm_usage.task`, `outcome`.
- `feedback_reports`: báo cáo "AI đã đưa đáp án".

Các bảng `attachments`, `llm_usage`, `safety_events` đã có trong schema nhưng chưa được map entity (Phase 2). Vì vậy `ddl-auto=validate` chỉ kiểm tra những entity đang có. Mọi thay đổi schema phải đi qua migration mới (`V2__...`); không sửa V1 sau khi đã chạy.

### Không có LLM vẫn khởi động được

`LlmProperties` có default rỗng, không dùng `@Value` với placeholder bắt buộc. `LlmAvailability.unavailable()` trả `503 LLM_NOT_CONFIGURED` khi thiếu key/model, và `503 LLM_NOT_IMPLEMENTED` khi đã có key nhưng gateway chưa được viết. Readiness probe không gọi OpenRouter.

## Frontend

- `src/lib/api/client.ts`: `fetch` với base `/api/v1`, `credentials: 'same-origin'`, tự lấy CSRF token trước request ghi đầu tiên và thử lại một lần khi gặp `CSRF_INVALID`. Lỗi không phải JSON (502 từ proxy, mất mạng) có thông điệp tiếng Việt mặc định.
- `src/features/*/api.ts`: hook TanStack Query cho từng domain. `useMe()` trả `null` khi gặp 401.
- `src/app/router.tsx`: `RequireAuth` / `RedirectIfAuthenticated` bọc các route.
- `src/pages/*`: mỗi màn hình MVP (§12) có trạng thái loading, empty và error.
- Không render HTML từ AI hay người dùng: mọi nội dung đều là text (`whitespace-pre-wrap`). Khi Phase 3 cần Markdown/công thức, phải dùng renderer có sanitizer.
- Mobile-first, `min-h-11` cho vùng chạm, focus ring rõ, `aria-live` cho chat, `role="alert"` cho lỗi, link "Bỏ qua tới nội dung chính".

## Bảo mật theo lớp

| Lớp | Biện pháp |
|---|---|
| Nginx | CSP `default-src 'self'`, `X-Frame-Options: DENY`, `nosniff`, `Referrer-Policy`, chặn `/actuator`, `client_max_body_size 12m`, trả lỗi 413/502 dạng JSON |
| Session | `HttpOnly`, `SameSite=Lax`, `Secure` theo ENV, đổi session id khi đăng nhập, timeout 12 giờ |
| CSRF | Cookie-to-header cho SPA, bắt buộc với mọi phương thức ghi kể cả logout |
| Mật khẩu | BCrypt cost 11, giới hạn 72 byte, khoá 15 phút sau 5 lần sai (theo username, trong bộ nhớ) |
| Dữ liệu | Ownership ở tầng truy vấn, trả 404 thay vì 403, xoá cascade |
| Log | Chỉ requestId, loại lỗi; `LlmProperties.toString()` che key |
| Container | Backend chạy user non-root `app`; db/backend không publish cổng |

## Giới hạn đã biết

- Session và bộ đếm đăng nhập sai nằm trong bộ nhớ một instance backend. Muốn scale ngang cần Spring Session JDBC và bộ đếm dùng chung.
- Phiên của user đã xoá tài khoản trên thiết bị khác chỉ hết hiệu lực khi request tiếp theo nhận 401 hoặc 404.
- Chưa có Playwright E2E và kiểm thử accessibility tự động (Phase 4).
