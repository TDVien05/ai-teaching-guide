package com.aistudyguide.storage;

import java.io.IOException;
import java.io.InputStream;

/**
 * Lưu trữ tệp riêng tư. Compose MVP dùng file system ({@code /app/uploads}); có thể thay bằng
 * S3-compatible sau mà không đổi service gọi tới. Implementation được thêm cùng attachment pipeline (Phase 2).
 */
public interface StorageService {

    /** Lưu nội dung và trả về storage key không đoán được, không chứa tên tệp gốc. */
    String store(InputStream content, String mediaType) throws IOException;

    InputStream open(String storageKey) throws IOException;

    void delete(String storageKey) throws IOException;
}
