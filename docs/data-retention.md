# Dữ liệu, lưu trữ và xoá dữ liệu

> **Bản nháp kỹ thuật, chưa được rà soát pháp lý.** Các thời hạn dưới đây là *mặc định đề xuất* (PROJECT.md §13) để dựng hệ thống. Trước khi pilot với học sinh thật, người có chuyên môn pháp lý và người phụ trách sản phẩm phải duyệt lại theo quy định hiện hành của Việt Nam về bảo vệ dữ liệu cá nhân và trẻ em, rồi cập nhật tài liệu này cùng trang `/privacy`. Coding agent không được tự khẳng định hệ thống đã tuân thủ.

## Nguyên tắc

1. **Tối thiểu hoá:** chỉ thu thập dữ liệu cần cho việc học. Dùng bút danh; không hỏi tên thật, trường, địa chỉ, số điện thoại hay giấy tờ tùy thân.
2. **Mục đích rõ ràng:** dữ liệu chỉ dùng để hỗ trợ học tập và vận hành an toàn. Không quảng cáo, không bảng xếp hạng, không chia sẻ công khai.
3. **Có hạn:** dữ liệu nhạy cảm và tệp gốc không được lưu vĩnh viễn theo mặc định.
4. **Kiểm soát của người dùng:** học sinh tự xoá được từng bài tập hoặc toàn bộ tài khoản.

## Dữ liệu thu thập

| Dữ liệu | Bảng / nơi lưu | Mục đích | Thời hạn đề xuất | Trạng thái |
|---|---|---|---|---|
| Username, bút danh, lớp, hash mật khẩu (BCrypt), email tuỳ chọn | `users` | Đăng nhập, điều chỉnh độ khó theo lớp | Đến khi xoá tài khoản; xem xét xoá tài khoản không hoạt động sau 12 tháng | ✅ xoá theo yêu cầu |
| Ghi nhận xác nhận khi đăng ký | `consent_records` | Bằng chứng đã hiển thị thông báo (placeholder) | Theo tài khoản | ✅ |
| Đề bài nháp và đề đã xác nhận | `assignments` | Tạo roadmap, hiển thị lại | Đến khi xoá bài hoặc tài khoản | ✅ |
| Roadmap, các bước, tiến độ tự đánh dấu | `roadmaps`, `roadmap_steps`, `step_progress` | Học theo bước, thống kê | Theo bài tập | ✅ |
| Tin nhắn chat theo bước | `conversations`, `messages` | Ngữ cảnh hỗ trợ, lịch sử | **Đề xuất: 180 ngày** rồi xoá tự động | ⏳ job retention: Phase 3 |
| Ảnh/PDF gốc | volume `uploads_data` (`/app/uploads`), metadata ở `attachments` | Trích xuất đề | **Đề xuất: xoá sau khi xác nhận đề, tối đa 7 ngày** (`attachments.expires_at`) | ⏳ Phase 2 |
| Text trích xuất từ tệp | `attachments.extracted_text` | Màn hình xác nhận | Xoá cùng tệp gốc, vì bản đã xác nhận nằm ở `assignments` | ⏳ Phase 2 |
| Metadata sử dụng LLM (model, token, latency, chi phí) | `llm_usage` | Quota, chi phí, độ tin cậy | 13 tháng, không chứa nội dung; khi xoá user thì `user_id` → NULL | ⏳ Phase 2 |
| Sự kiện an toàn (chỉ loại sự kiện) | `safety_events` | Theo dõi tỉ lệ vi phạm | 13 tháng, không chứa nội dung; `user_id` → NULL khi xoá user | ⏳ Phase 3 |
| Báo cáo của học sinh | `feedback_reports` | Cải tiến guardrail | Theo tài khoản (xoá cascade) | ✅ |
| Application log | stdout container | Vận hành | Theo cấu hình log driver; **không** chứa đề, chat hay mật khẩu | ✅ |
| Raw prompt / raw completion | **không lưu** | | | ✅ chính sách |

## Dữ liệu gửi cho bên thứ ba

Khi tính năng AI hoạt động (Phase 2+), backend gửi tới OpenRouter (và nhà cung cấp model mà OpenRouter định tuyến tới):

- đề bài **đã được học sinh xác nhận**, lớp, môn;
- nội dung bước hiện tại và lịch sử hội thoại **rút gọn** của bước đó;
- với ảnh/PDF scan: ảnh trang cần trích xuất, chỉ khi model đã cấu hình có hỗ trợ vision.

**Không gửi:** username, bút danh, email, mật khẩu, session/token, các tệp trước đó hay bài tập khác.

Việc cần làm trước pilot: đọc điều khoản và cài đặt *data retention / training opt-out* của OpenRouter và của provider được chọn, rồi ghi kết quả vào mục "Quyết định đã duyệt" bên dưới.

## Quy trình xoá

| Hành động | Cách thực hiện | Phạm vi |
|---|---|---|
| Xoá một bài tập | UI *Xoá bài tập này* → `DELETE /api/v1/assignments/{id}` | Bài tập + roadmap + bước + tiến độ + hội thoại + tin nhắn + feedback gắn bài + metadata tệp (cascade). Phase 2 phải xoá thêm file vật lý trong `/app/uploads`. |
| Xoá tài khoản | UI *Cài đặt → Xoá tài khoản* (nhập lại mật khẩu) → `DELETE /api/v1/me` | Toàn bộ dữ liệu trên của mọi bài, consent, feedback. `llm_usage`/`safety_events` chỉ giữ số liệu ẩn danh (`user_id = NULL`). Session bị huỷ. |
| Xoá toàn bộ dữ liệu local (dev) | `docker compose down -v` | Mọi volume. Không khôi phục được. |

Yêu cầu khi triển khai Phase 2: xoá file vật lý phải nằm trong cùng luồng xoá DB. Một job định kỳ dọn `attachments.expires_at < now()` và các file mồ côi. Có test chứng minh sau khi xoá thì không còn file trên volume.

## Bảo vệ khi lưu trữ

- Volume `uploads_data` chỉ mount vào backend. Không có endpoint public phục vụ file; endpoint tải file (nếu có) phải kiểm tra owner.
- Storage key là UUID ngẫu nhiên, không chứa tên tệp gốc, nên không có path traversal.
- Encryption at rest: phụ thuộc hạ tầng (ổ đĩa mã hoá hoặc dịch vụ DB managed). Compose local không mã hoá.
- Backup (production): phải mã hoá và tuân theo cùng thời hạn xoá.

## Việc cần con người quyết định trước pilot

- [ ] Độ tuổi tối thiểu và cơ chế thông báo/đồng ý **có thể xác minh** của phụ huynh/người giám hộ (thay placeholder `GUARDIAN_AWARE_UNVERIFIED`).
- [ ] Thời hạn lưu chat (đề xuất 180 ngày), tệp gốc (đề xuất ≤ 7 ngày), tài khoản không hoạt động.
- [ ] Có cung cấp chức năng xuất dữ liệu cho phụ huynh/học sinh hay không, và định dạng xuất.
- [ ] Điều khoản dữ liệu của OpenRouter và provider/model được chọn.
- [ ] Nội dung chính thức của trang Quyền riêng tư và Điều khoản sử dụng.
- [ ] Quy trình xử lý sự cố lộ dữ liệu và người chịu trách nhiệm.

## Quyết định đã duyệt

*(Chưa có. Ghi ngày, người duyệt và nội dung khi chốt.)*
