# CLAUDE.md

Hướng dẫn cho coding agent làm việc trên repo này. Đặc tả sản phẩm là [PROJECT.md](PROJECT.md); khi có xung đột, §17–19 của PROJECT.md được ưu tiên. Trạng thái triển khai từng phase nằm trong [README.md](README.md#trạng-thái-triển-khai).

## Lệnh

```bash
docker compose up --build -d && docker compose ps     # toàn stack, http://localhost:8080
sh infra/scripts/smoke.sh                             # smoke test (stack phải đang chạy)
cd backend && ./mvnw verify                           # unit (*Test) + integration (*IT, Testcontainers, cần Docker)
cd backend && ./mvnw -Dit.test=AssignmentFlowIT -Dtest=none -Dsurefire.failIfNoSpecifiedTests=false verify   # một IT
docker run --rm -v "$PWD/frontend:/app" -v /app/node_modules -w /app node:22-alpine \
  sh -c "npm ci && npm run typecheck && npm test && npm run build"
```

Sinh/cập nhật `frontend/package-lock.json` **trong container `node:22-alpine`** (không chạy trên Windows host), để lockfile có đủ optional dependency cho Linux musl.

## Quy tắc bắt buộc

- **Không đổi stack** (PROJECT.md §7, §17): Spring MVC (không WebFlux), session cookie + CSRF (không JWT/localStorage), file system volume (không MinIO/S3), không Redis/Kafka. Đúng **hai** model từ ENV, không fallback: `OPENROUTER_MODEL` (chat + vision) và `EMBEDDING_MODEL` (chỉ vector, đã được duyệt 2026-10-19). DB là `pgvector/pgvector:*-pg17`.
- **Ingest tệp:** mọi tệp phải đi qua `AttachmentService.upload` (magic bytes → scanner → kiểm tra PDF/ảnh → storage). Không thêm endpoint trả file gốc. Không lưu tên tệp gốc. Vision chỉ được chép/mô tả, không giải bài; trang không đọc được để trống kèm cảnh báo, không bịa.
- **Truy hồi:** đọc `content_chunks` chỉ qua `ContentChunkStore`/`SearchService`, luôn lọc `user_id`. Embedding luôn chạy nền và không bao giờ chặn ingest; thiếu embedding thì hạ về keyword.
- **Không bao giờ trả roadmap/phản hồi AI giả** trong ứng dụng chạy thật. Mock chỉ dùng trong automated test. Khi thiếu cấu hình thì dùng `LlmAvailability.unavailable()`.
- **Không đưa đáp án**: mọi output LLM phải qua schema validator + leakage check trước khi lưu hoặc hiển thị. Không log raw prompt/completion.
- **Ownership:** mọi truy vấn tài nguyên phải kèm `userId` (`findByIdAndUserId`, `RoadmapStepRepository.findOwned`). Không tìm thấy thì `ApiException.notFound()` (404, không phải 403).
- **Thông điệp cho người dùng bằng tiếng Việt**, xưng "em", ngắn gọn và khích lệ. `code` lỗi viết hoa dạng `SNAKE_CASE`, ổn định giữa các phiên bản.
- **Schema:** chỉ thêm migration mới `V<n>__*.sql`; không sửa migration đã có. `ddl-auto=validate` nên entity phải khớp đúng kiểu cột (`integer` ↔ `Integer`, `text` ↔ `columnDefinition = "text"`).
- **Secrets:** chỉ đọc từ ENV. Không đưa `OPENROUTER_API_KEY` vào frontend. Không commit `.env`.
- **Log:** chỉ requestId, loại lỗi, status, latency, usage. Không ghi đề bài, chat, mật khẩu hay email.
- **Dữ liệu trẻ em:** không thêm trường PII mới (tên thật, trường, SĐT...) khi chưa có rà soát. Consent hiện là placeholder; không viết code hay tài liệu khẳng định hệ thống đã tuân thủ pháp luật.
- Frontend render nội dung người dùng/AI dưới dạng text. Nếu cần Markdown thì phải dùng sanitizer.

## Cấu trúc và quy ước

- Backend: package theo domain trong `backend/src/main/java/com/aistudyguide/`. DTO là `record` trong `*Dtos.java` hoặc lồng trong controller. Entity không dùng quan hệ JPA, chỉ lưu FK `UUID`.
- Integration test kế thừa `IntegrationTestBase` (Testcontainers `pgvector/pgvector:0.8.7-pg17`, LLM + embedding để trống, upload dir tạm). Dùng `.with(csrf())` cho request ghi. Test luồng CSRF thật phải nằm trong class riêng có `@DirtiesContext` (xem `SpaCsrfFlowIT`), vì `csrf()` bọc lại repository dùng chung.
- Test cần AI dùng `FakeOpenRouter` (HTTP server thật trong test) + `@DynamicPropertySource` + `@DirtiesContext`, xem `VisionEmbeddingIngestionIT`. Xử lý tệp chạy nền nên phải hỏi lại `/extraction` (`AttachmentTestSupport.awaitExtraction`). PDF mẫu sinh bằng `PdfFixtures` (font chuẩn PDF chỉ hỗ trợ ASCII).
- Bảng có cột `vector`/`tsvector` không map JPA; dùng `JdbcClient`. HNSW index được tạo lúc chạy theo số chiều (`ContentChunkStore.ensureVectorIndex`), không đưa vào migration.
- Khi tạo chuỗi có ký tự Unicode đặc biệt trong test Java (NFD, zero-width...), dựng từ code point, đừng dùng escape `\uXXXX` trong literal: công cụ ghi file có thể chuyển escape thành ký tự thật.
- Frontend: `src/lib/api/client.ts` là nơi duy nhất gọi `fetch` (hỗ trợ cả `FormData`). Hook TanStack Query nằm trong `src/features/<domain>/api.ts`, trang nằm trong `src/pages/`, component dùng chung nằm trong `src/components/ui/` (shadcn-style — mỗi primitive một file, re-export qua `index.ts`; composite wrapper như `TextField`, `EmptyState` nằm trong `composites.tsx`). Utility `cn()` nằm trong `src/lib/utils.ts`.
- Danh sách môn học tồn tại ở hai nơi và phải đồng bộ: `backend/.../assignment/Subjects.java` và `frontend/src/lib/constants.ts`.
- Prompt nằm ở `backend/src/main/resources/prompts/*.txt`. Khi sửa nội dung prompt phải tăng `# version:` và ghi version vào kết quả đánh giá ở [docs/llm-evaluation.md](docs/llm-evaluation.md).

## Definition of done cho mỗi thay đổi

1. `./mvnw verify` và frontend `typecheck` + `test` + `build` đều pass.
2. `docker compose up --build -d` → 3 service healthy → `sh infra/scripts/smoke.sh` pass.
3. Cập nhật [docs/api.md](docs/api.md) nếu đổi API, cập nhật bảng trạng thái trong README nếu hoàn thành hạng mục của một phase.
4. Tính năng AI mới phải có ca kiểm thử tương ứng trong [tests/ai-safety-cases/cases.json](tests/ai-safety-cases/cases.json).
