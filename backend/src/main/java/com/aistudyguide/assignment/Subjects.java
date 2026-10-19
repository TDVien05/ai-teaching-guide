package com.aistudyguide.assignment;

import com.aistudyguide.common.ApiException;
import com.aistudyguide.common.TextNormalizer;
import java.util.List;

/**
 * Danh sách môn THCS được chấp nhận. {@code null} nghĩa là "Chưa rõ" — AI sẽ đề xuất ở Phase 2.
 * Phải giữ đồng bộ với {@code frontend/src/lib/constants.ts}.
 */
public final class Subjects {

    public static final List<String> ALL = List.of(
            "Toán", "Ngữ văn", "Tiếng Anh", "Khoa học tự nhiên", "Vật lý", "Hóa học", "Sinh học",
            "Lịch sử và Địa lý", "Giáo dục công dân", "Tin học", "Công nghệ", "Nghệ thuật",
            "Giáo dục thể chất", "Hoạt động trải nghiệm", "Khác");

    private Subjects() {
    }

    /** Trả về tên môn chuẩn hoặc null nếu chưa chọn; ném lỗi nếu không nằm trong danh sách. */
    public static String normalize(String subject) {
        String value = TextNormalizer.normalizeOrNull(subject);
        if (value == null || value.equals("Chưa rõ")) {
            return null;
        }
        if (!ALL.contains(value)) {
            throw ApiException.badRequest("UNKNOWN_SUBJECT", "Môn học chưa có trong danh sách.");
        }
        return value;
    }
}
