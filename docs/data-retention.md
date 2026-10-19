# Dữ liệu, lưu trữ và xoá dữ liệu

> **Bản nháp kỹ thuật, chưa được rà soát pháp lý.** Các thời hạn dưới đây là *mặc định đề xuất* (PROJECT.md §13) để dựng hệ thống. Trước khi pilot với học sinh thật, người có chuyên môn pháp lý và người phụ trách sản phẩm phải duyệt lại theo quy định hiện hành của Việt Nam về bảo vệ dữ liệu cá nhân và trẻ em, rồi cập nhật tài liệu này cùng trang `/privacy`. Coding agent không được tự khẳng định hệ thống đã tuân thủ.

## Nguyên tắc

1. **Tối thiểu hoá:** chỉ thu thập dữ liệu cần cho việc học. Dùng bút danh; không hỏi tên thật, trường, địa chỉ, số điện thoại hay giấy tờ tùy thân. Không lưu tên tệp gốc.
2. **Mục đích rõ ràng:** dữ liệu chỉ dùng để hỗ trợ học tập và vận hành an toàn. Không quảng cáo, không bảng xếp hạng, không chia sẻ công khai, không dùng nội dung của học sinh này cho học sinh khác.
3. **Có hạn:** file gốc và dữ liệu nhạy cảm không được lưu vĩnh viễn theo mặc định.
4. **Kiểm soát của người dùng:** học sinh tự xoá được từng tệp, từng bài tập hoặc toàn bộ tài khoản.

## Dữ liệu thu thập

| Dữ liệu | Bảng / nơi lưu | Mục đích | Thời hạn đề xuất | Trạng thái |
|---|---|---|---|---|
| Username, bút danh, lớp, hash mật khẩu (BCrypt), email tuỳ chọn | `users` | Đăng nhập, điều chỉnh độ khó theo lớp | Đến khi xoá tài khoản; xem xét xoá tài khoản không hoạt động sau 12 tháng | ✅ xoá theo yêu cầu |
| Ghi nhận xác nhận khi đăng ký | `consent_records` | Bằng chứng đã hiển thị thông báo (placeholder) | Theo tài khoản | ✅ |
| Đề bài nháp và đề đã xác nhận | `assignments` | Tạo roadmap, hiển thị lại | Đến khi xoá bài hoặc tài khoản | ✅ |
| **File ảnh/PDF gốc** | volume `uploads_data` (`/app/uploads`), metadata ở `attachments` | Trích xuất đề | **7 ngày** (`UPLOAD_RETENTION_DAYS`), job mỗi giờ xoá file và đặt `file_deleted_at` | ✅ |
| **Nội dung trích xuất theo trang** (chữ, mô tả hình) | `attachment_pages`, `attachments.extracted_text` | Màn hình xác nhận, truy hồi ngữ cảnh | Theo bài tập (không phụ thuộc thời hạn file gốc) | ✅ |
| **Đoạn index + vector embedding** | `content_chunks` (`search_vector`, `embedding`) | Tìm kiếm trong bài của chính em, ngữ cảnh cho AI | Theo bài tập; đổi model embedding thì vector cũ bị ghi đè | ✅ |
| Roadmap, các bước, tiến độ tự đánh dấu | `roadmaps`, `roadmap_steps`, `step_progress` | Học theo bước, thống kê | Theo bài tập | ✅ |
| Tin nhắn chat theo bước | `conversations`, `messages` | Ngữ cảnh hỗ trợ, lịch sử | **Đề xuất: 180 ngày** rồi xoá tự động | ⏳ job retention: Phase 3 |
| Metadata sử dụng AI (task, model, token, latency, chi phí, kết quả) | `llm_usage` | Quota, chi phí, độ tin cậy | 13 tháng, không chứa nội dung; xoá user thì `user_id` → NULL | ✅ ghi; ⏳ job xoá sau 13 tháng |
| Sự kiện an toàn (chỉ loại sự kiện) | `safety_events` | Theo dõi tỉ lệ vi phạm | 13 tháng, không chứa nội dung | ⏳ Phase 3 |
| Báo cáo của học sinh | `feedback_reports` | Cải tiến guardrail | Theo tài khoản (xoá cascade) | ✅ |
| Application log | stdout container | Vận hành | Theo cấu hình log driver; **không** chứa đề, nội dung tệp, chat hay mật khẩu | ✅ |
| Raw prompt / raw completion | **không lưu** | | | ✅ chính sách |

**Lý do giữ nội dung trích xuất lâu hơn file gốc** (đề xuất, cần duyệt): file ảnh/PDF có thể chứa thông tin ngoài đề (khuôn mặt, chữ viết tay, tên trường trên giấy), nên bị xoá sớm. Văn bản đã trích xuất chỉ là nội dung đề, có cùng mức nhạy cảm với đề học sinh tự gõ, và cần thiết để học tiếp và tìm kiếm. Prompt vision được yêu cầu **không chép** họ tên, lớp, trường, số điện thoại và phần học sinh tự làm.

## Dữ liệu gửi cho bên thứ ba

Chỉ khi quản trị viên cấu hình key. Mọi request tới OpenRouter đều gửi kèm `provider.data_collection = "deny"` (mặc định `LLM_PROVIDER_DATA_COLLECTION`), nghĩa là chỉ định tuyến tới provider cam kết không lưu và không huấn luyện trên dữ liệu.

| Đích | Dữ liệu gửi | Khi nào |
|---|---|---|
| Model chính (`OPENROUTER_MODEL`), vision | Ảnh của **trang cần đọc** (trang scan, hoặc trang có hình), thu nhỏ ≤ 2000 px | Khi xử lý tệp tải lên |
| Model chính (Phase 2–3) | Đề đã xác nhận, lớp, môn, bước hiện tại, lịch sử rút gọn, các đoạn ngữ cảnh truy hồi được | Khi tạo roadmap / hướng dẫn |
| Model embedding (`EMBEDDING_MODEL`) | Văn bản các đoạn chunk (đề đã xác nhận, nội dung trang, mô tả hình); câu truy vấn tìm kiếm | Khi ingest (chạy nền) và khi tìm kiếm |

**Không gửi:** username, bút danh, email, mật khẩu, session/token, tên tệp gốc. Trang PDF chỉ có chữ **không** được gửi đi dưới dạng ảnh.

Việc cần làm trước pilot: đọc điều khoản và cài đặt *data retention / training* của OpenRouter, của provider model chính và của provider model embedding, rồi ghi kết quả vào mục "Quyết định đã duyệt".

## Quy trình xoá

| Hành động | Cách thực hiện | Phạm vi |
|---|---|---|
| Xoá một tệp | Màn hình *Kiểm tra lại đề bài* → *Xoá tệp này* → `DELETE /api/v1/assignments/{id}/attachments/{fileId}` | Metadata tệp, trang, chunk, vector (cascade) + file vật lý (sau commit). Bản nháp đề được tính lại. |
| Xoá một bài tập | *Xoá bài tập này* → `DELETE /api/v1/assignments/{id}` | Bài + roadmap + bước + tiến độ + hội thoại + tin nhắn + feedback gắn bài + tệp + trang + chunk + vector + file vật lý. |
| Xoá tài khoản | *Cài đặt → Xoá tài khoản* (nhập lại mật khẩu) → `DELETE /api/v1/me` | Toàn bộ dữ liệu trên của mọi bài, consent, feedback. `llm_usage`/`safety_events` chỉ giữ số liệu ẩn danh. Session bị huỷ. |
| Hết hạn file gốc | Tự động, mỗi giờ | Chỉ xoá file vật lý; nội dung trích xuất và index giữ theo bài. |
| File mồ côi | Tự động, mỗi giờ | File trên volume không còn bản ghi DB (ví dụ upload bị rollback, hoặc xoá file lỗi) và cũ hơn 1 giờ. |
| Xoá toàn bộ dữ liệu local (dev) | `docker compose down -v` | Mọi volume. Không khôi phục được. |

Đã có integration test chứng minh: xoá bài thì file vật lý và `content_chunks` không còn; tên tệp gốc không xuất hiện trong DB.

## Bảo vệ khi lưu trữ

- Volume `uploads_data` chỉ mount vào backend. **Không có endpoint nào phục vụ file gốc**; file chỉ được đọc nội bộ để trích xuất.
- Storage key là UUID ngẫu nhiên, được kiểm tra định dạng trước mọi thao tác, nên không có path traversal.
- Vector embedding được coi là **dữ liệu cá nhân phái sinh** (về lý thuyết có thể suy ngược một phần nội dung), nên được bảo vệ và xoá giống văn bản gốc.
- Encryption at rest: phụ thuộc hạ tầng (ổ đĩa mã hoá hoặc dịch vụ DB managed). Compose local không mã hoá.
- Backup (production): phải mã hoá và tuân theo cùng thời hạn xoá.

## Việc cần con người quyết định trước pilot

- [ ] Độ tuổi tối thiểu và cơ chế thông báo/đồng ý **có thể xác minh** của phụ huynh/người giám hộ (thay placeholder `GUARDIAN_AWARE_UNVERIFIED`).
- [ ] Thời hạn lưu: file gốc (đề xuất 7 ngày), nội dung trích xuất + vector (đề xuất theo bài), chat (đề xuất 180 ngày), tài khoản không hoạt động.
- [ ] Có chấp nhận gửi ảnh trang đề cho model vision và gửi văn bản đề cho model embedding của bên thứ ba hay không; chọn provider/model cụ thể sau khi đọc điều khoản.
- [ ] Có cung cấp chức năng xuất dữ liệu cho phụ huynh/học sinh hay không, và định dạng xuất.
- [ ] Nội dung chính thức của trang Quyền riêng tư và Điều khoản sử dụng.
- [ ] Quy trình xử lý sự cố lộ dữ liệu và người chịu trách nhiệm.

## Quyết định đã duyệt

| Ngày | Nội dung | Người duyệt |
|---|---|---|
| 2026-10-19 | Chấp nhận thêm **một model embedding** riêng (ngoài model chính) và lưu vector trong PostgreSQL/pgvector để ingest tài liệu, ưu tiên PDF có hình. | Chủ dự án (yêu cầu trong phiên phát triển) |

*(Các mục pháp lý ở trên vẫn chưa được duyệt.)*
