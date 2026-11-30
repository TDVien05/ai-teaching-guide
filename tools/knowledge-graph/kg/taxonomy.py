"""Fixed vocabularies. The model may only pick from these, so the graph does not split into near-duplicates."""

SKILLS = {
    "GENRE_FEATURES": "Nhận biết đặc điểm thể loại",
    "PLOT": "Phân tích cốt truyện, trình tự sự việc",
    "CHARACTER": "Phân tích nhân vật",
    "NARRATOR": "Nhận biết người kể chuyện, ngôi kể, lời kể",
    "THEME": "Xác định đề tài, chủ đề",
    "DETAIL_EVIDENCE": "Tìm và phân tích chi tiết, dẫn chứng",
    "PERSONAL_RESPONSE": "Nêu cảm nhận, suy nghĩ cá nhân",
    "WORD_STRUCTURE": "Từ đơn và từ phức",
    "WORD_MEANING": "Nghĩa của từ, thành ngữ",
    "GRAMMAR": "Ngữ pháp: câu và thành phần câu",
    "RHETORICAL_DEVICE": "Biện pháp tu từ",
    "PUNCTUATION": "Dấu câu",
    "SUMMARIZE": "Tóm tắt văn bản",
    "WRITE_PARAGRAPH": "Viết đoạn văn ngắn",
    "WRITE_COMPOSITION": "Viết bài văn",
    "SPEAK_LISTEN": "Nói và nghe",
}

GENRES = [
    "Truyền thuyết", "Truyện cổ tích", "Truyện đồng thoại", "Truyện ngắn", "Thơ lục bát", "Thơ", "Ca dao",
    "Hồi kí", "Du kí", "Văn bản thông tin", "Văn bản nghị luận", "Khác",
]

SECTIONS = {"DOC": "Đọc", "TIENG_VIET": "Tiếng Việt", "VIET_NGAN": "Viết ngắn", "VIET": "Viết",
            "NOI_NGHE": "Nói và nghe"}
