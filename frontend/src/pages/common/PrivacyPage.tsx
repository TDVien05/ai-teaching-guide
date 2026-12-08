import { Alert, Card, PageHeader } from '../../components/ui';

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
          <ul className="mt-2 list-disc space-y-1 pl-5 text-sm text-gray-700">
            <li>Bút danh, tên đăng nhập, lớp, mật khẩu (được mã hoá một chiều), email nếu em tự nhập.</li>
            <li>Đề bài em xác nhận, lộ trình học, trạng thái các bước em tự đánh dấu, tin nhắn hỏi đáp.</li>
            <li>Ảnh/PDF đề bài em tải lên và phần chữ, mô tả hình đọc được từ đó. Không lưu tên tệp của em.</li>
            <li>Không yêu cầu tên thật, địa chỉ, số điện thoại, tên trường hay giấy tờ tùy thân.</li>
          </ul>
        </Card>
        <Card>
          <h2 className="text-lg font-semibold">Dữ liệu được gửi cho bên thứ ba</h2>
          <ul className="mt-2 list-disc space-y-1 pl-5 text-sm text-gray-700">
            <li>
              Khi em tải ảnh hoặc PDF scan/có hình vẽ, ảnh của trang đó được gửi tới mô hình AI đọc ảnh để chép lại đề và mô
              tả hình. Trang PDF chỉ có chữ thì không gửi ảnh đi.
            </li>
            <li>
              Nội dung đề (gõ tay hoặc đọc từ tệp) được gửi tới mô hình tạo vector để em tìm lại bài của mình theo nghĩa.
            </li>
            <li>
              Khi em tạo lộ trình hoặc hỏi AI: đề đã xác nhận, lớp, môn, bước hiện tại và phần hội thoại rút gọn.
            </li>
            <li>
              Khi em hỏi trợ giảng, hệ thống tìm những đoạn liên quan trong bài của chính em để gửi kèm, gồm cả chữ và mô
              tả hình đọc từ tệp, kể cả đoạn em đã xoá hoặc sửa khi xác nhận đề. Trong một bước học, chỉ tìm trong bài đang
              làm; ở khung hỏi đáp chung, tìm trong tất cả bài của em. Câu hỏi của em cũng có thể được gửi tới mô hình tạo
              vector để tìm. Xoá tệp hoặc xoá bài thì các đoạn đó không còn được dùng.
            </li>
          </ul>
          <p className="mt-2 text-sm text-gray-700">
            Dữ liệu đi qua OpenRouter tới nhà cung cấp do quản trị viên cấu hình, và được yêu cầu chỉ dùng nhà cung cấp không
            lưu và không huấn luyện trên dữ liệu. Chúng mình không gửi tên đăng nhập, bút danh, email hay mật khẩu của em.
            Em nhớ che tên, lớp, trường trước khi chụp đề nhé.
          </p>
        </Card>
        <Card>
          <h2 className="text-lg font-semibold">Lưu trữ và xoá dữ liệu</h2>
          <ul className="mt-2 list-disc space-y-1 pl-5 text-sm text-gray-700">
            <li>Em có thể xoá từng bài tập bất cứ lúc nào; mọi lộ trình, tiến độ và tin nhắn của bài đó bị xoá theo.</li>
            <li>Em có thể xoá tài khoản trong mục Cài đặt; toàn bộ dữ liệu học tập liên quan bị xoá.</li>
            <li>
              Tệp ảnh/PDF gốc được tự động xoá sau 7 ngày. Phần chữ và mô tả hình đã đọc được giữ cùng bài tập để em học
              tiếp và tìm kiếm, và bị xoá khi em xoá bài hoặc tài khoản.
            </li>
            <li>Không ai khác ngoài em xem hoặc tìm được bài tập và tệp của em.</li>
            <li>Nếu em vào một lớp học, thầy cô của lớp đó thấy bút danh, ngày em vào lớp và bài em nộp cho bài tập của lớp đó, không thấy gì khác. Em có thể rời lớp bất cứ lúc nào.</li>
          </ul>
        </Card>
        <Card>
          <h2 className="text-lg font-semibold">Nếu em cần giúp đỡ</h2>
          <p className="mt-2 text-sm text-gray-700">
            AI không phải chuyên gia tư vấn. Nếu em đang gặp chuyện buồn, nguy hiểm hoặc bị bắt nạt, hãy nói ngay với bố
            mẹ, thầy cô hoặc một người lớn em tin tưởng. Trong trường hợp khẩn cấp, gọi Tổng đài quốc gia bảo vệ trẻ em
            111 (miễn phí).
          </p>
        </Card>
      </div>
    </div>
  );
}
