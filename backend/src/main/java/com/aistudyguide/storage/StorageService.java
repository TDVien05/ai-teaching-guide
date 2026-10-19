package com.aistudyguide.storage;

import java.io.IOException;
import java.time.Instant;
import java.util.List;

/**
 * Lưu trữ tệp riêng tư. Compose MVP dùng file system ({@code /app/uploads}, named volume); có thể thay bằng
 * S3-compatible sau mà không đổi service gọi tới. Key là UUID ngẫu nhiên, không chứa tên tệp gốc.
 */
public interface StorageService {

    /** Lưu nội dung và trả về storage key không đoán được. */
    String store(byte[] content) throws IOException;

    byte[] read(String storageKey) throws IOException;

    /** Xoá nếu tồn tại; không lỗi khi tệp đã bị xoá trước đó. */
    void delete(String storageKey) throws IOException;

    /** Các key có thời điểm sửa đổi trước {@code olderThan}, dùng để dọn tệp mồ côi. */
    List<String> listKeys(Instant olderThan) throws IOException;
}
