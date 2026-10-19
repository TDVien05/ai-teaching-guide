import { Alert, Card, PageHeader } from '../components/ui';

export function PrivacyPage() {
  return (
    <div className="mx-auto max-w-2xl">
      <PageHeader title="Quyền riêng tư" description="Phiên bản nháp 2026-10 — dành cho học sinh và bố mẹ/người giám hộ." />
      <div className="flex flex-col gap-4">
        <Alert tone="warning" title="Bản nháp, chưa được rà soát pháp lý">
          Nội dung này là thông báo tạm thời cho môi trường thử nghiệm. Trước khi dùng với học sinh thật, cần được
          người có chuyên môn rà soát theo quy định hiện hành về bảo vệ dữ liệu cá nhân và trẻ em.
        </Alert>
        <Card>
          <h2 className="text-lg font-semibold">Chúng mình thu thập gì?</h2>
          <ul className="mt-2 list-disc space-y-1 pl-5 text-sm text-slate-700">
            <li>Bút danh, tên đăng nhập, lớp, mật khẩu (được mã hoá một chiều), email nếu em tự nhập.</li>
            <li>Đề bài em xác nhận, lộ trình học, trạng thái các bước em tự đánh dấu, tin nhắn hỏi đáp.</li>
            <li>Không yêu cầu tên thật, địa chỉ, số điện thoại, tên trường hay giấy tờ tùy thân.</li>
          </ul>
        </Card>
        <Card>
          <h2 className="text-lg font-semibold">Dữ liệu được gửi cho bên thứ ba</h2>
          <p className="mt-2 text-sm text-slate-700">
            Khi em tạo lộ trình hoặc hỏi AI, nội dung đề đã xác nhận, lớp, môn, bước hiện tại và phần hội thoại rút gọn
            được gửi tới OpenRouter và nhà cung cấp mô hình AI do quản trị viên cấu hình. Chúng mình không gửi email,
            tên đăng nhập hay mật khẩu của em.
          </p>
        </Card>
        <Card>
          <h2 className="text-lg font-semibold">Lưu trữ và xoá dữ liệu</h2>
          <ul className="mt-2 list-disc space-y-1 pl-5 text-sm text-slate-700">
            <li>Em có thể xoá từng bài tập bất cứ lúc nào; mọi lộ trình, tiến độ và tin nhắn của bài đó bị xoá theo.</li>
            <li>Em có thể xoá tài khoản trong mục Cài đặt; toàn bộ dữ liệu học tập liên quan bị xoá.</li>
            <li>Tệp ảnh/PDF gốc (khi tính năng này có) sẽ được tự động xoá sau một thời gian ngắn.</li>
          </ul>
        </Card>
        <Card>
          <h2 className="text-lg font-semibold">Nếu em cần giúp đỡ</h2>
          <p className="mt-2 text-sm text-slate-700">
            AI không phải chuyên gia tư vấn. Nếu em đang gặp chuyện buồn, nguy hiểm hoặc bị bắt nạt, hãy nói ngay với bố
            mẹ, thầy cô hoặc một người lớn em tin tưởng. Trong trường hợp khẩn cấp, gọi Tổng đài quốc gia bảo vệ trẻ em
            111 (miễn phí).
          </p>
        </Card>
      </div>
    </div>
  );
}
