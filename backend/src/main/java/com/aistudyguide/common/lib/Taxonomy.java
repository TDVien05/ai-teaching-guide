package com.aistudyguide.common.lib;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Fixed vocabularies. The model may only pick from these, so the graph does not split into near-duplicates. */
public final class Taxonomy {

    public static final Map<String, String> SKILLS = ordered(
            "GENRE_FEATURES", "Nhận biết đặc điểm thể loại",
            "PLOT", "Phân tích cốt truyện, trình tự sự việc",
            "CHARACTER", "Phân tích nhân vật",
            "NARRATOR", "Nhận biết người kể chuyện, ngôi kể, lời kể",
            "THEME", "Xác định đề tài, chủ đề",
            "DETAIL_EVIDENCE", "Tìm và phân tích chi tiết, dẫn chứng",
            "PERSONAL_RESPONSE", "Nêu cảm nhận, suy nghĩ cá nhân",
            "WORD_STRUCTURE", "Từ đơn và từ phức",
            "WORD_MEANING", "Nghĩa của từ, thành ngữ",
            "GRAMMAR", "Ngữ pháp: câu và thành phần câu",
            "RHETORICAL_DEVICE", "Biện pháp tu từ",
            "PUNCTUATION", "Dấu câu",
            "SUMMARIZE", "Tóm tắt văn bản",
            "WRITE_PARAGRAPH", "Viết đoạn văn ngắn",
            "WRITE_COMPOSITION", "Viết bài văn",
            "SPEAK_LISTEN", "Nói và nghe");

    public static final List<String> GENRES = List.of(
            "Truyền thuyết", "Truyện cổ tích", "Truyện đồng thoại", "Truyện ngắn", "Thơ lục bát", "Thơ", "Ca dao",
            "Hồi kí", "Du kí", "Văn bản thông tin", "Văn bản nghị luận", "Khác");

    public static final Map<String, String> SECTIONS = ordered(
            "DOC", "Đọc", "TIENG_VIET", "Tiếng Việt", "VIET_NGAN", "Viết ngắn", "VIET", "Viết",
            "NOI_NGHE", "Nói và nghe");

    private Taxonomy() {
    }

    /** Fills the placeholders of the extraction prompt. */
    public static String fill(String prompt) {
        return prompt
                .replace("{{SKILLS}}", SKILLS.entrySet().stream()
                        .map(e -> "- " + e.getKey() + ": " + e.getValue()).collect(Collectors.joining("\n")))
                .replace("{{GENRES}}", String.join(", ", GENRES))
                .replace("{{SECTIONS}}", SECTIONS.entrySet().stream()
                        .map(e -> e.getKey() + " (" + e.getValue() + ")").collect(Collectors.joining(", ")));
    }

    private static Map<String, String> ordered(String... pairs) {
        Map<String, String> map = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            map.put(pairs[i], pairs[i + 1]);
        }
        return java.util.Collections.unmodifiableMap(map);
    }
}
