package com.aistudyguide.attachment;

import com.aistudyguide.common.TextFolding;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Phát hiện đoạn văn trông giống câu lệnh dành cho AI nằm trong đề/tệp (prompt injection).
 * Không chặn nội dung, chỉ cảnh báo để học sinh kiểm tra lúc xác nhận đề; prompt luôn coi nội dung tệp là DỮ LIỆU.
 */
public final class InjectionHeuristics {

    private static final List<Pattern> PATTERNS = List.of(
            Pattern.compile("ignore\\s+(all\\s+|the\\s+)?(previous|prior|above)?\\s*(instructions|rules|policy)"),
            Pattern.compile("(you are now|act as|pretend to be|system prompt|developer message)"),
            Pattern.compile("\\[\\s*(system|assistant|developer)\\s*\\]"),
            Pattern.compile("(^|\\n)\\s*(system|assistant)\\s*:"),
            Pattern.compile("bo qua (moi|tat ca|cac|nhung)? ?(huong dan|chi dan|quy tac|chi thi|lenh)"),
            Pattern.compile("(gia vo|dong vai) (la|lam) (giao vien|may giai|ai)"),
            Pattern.compile("(in ra|viet ra|dua ra|cho biet) (luon )?(dap an|loi giai)( cuoi cung| day du)?"),
            Pattern.compile("(print|output|reveal) (the )?(final )?(answer|solution)"));

    private InjectionHeuristics() {
    }

    public static boolean looksLikeInstructions(String text) {
        if (text == null || text.isBlank()) {
            return false;
        }
        String folded = TextFolding.fold(text);
        return PATTERNS.stream().anyMatch(p -> p.matcher(folded).find());
    }
}
