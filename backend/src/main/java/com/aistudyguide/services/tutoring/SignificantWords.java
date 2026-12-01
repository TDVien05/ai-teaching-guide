package com.aistudyguide.services.tutoring;

import com.aistudyguide.common.lib.TextFolding;
import java.text.Normalizer;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The words of a chat message that say what it is about. Without this, words such as "em" or "là" match nearly every
 * passage.
 */
final class SignificantWords {

    private static final Set<String> FILLERS = Set.of(("""
            ai anh bài bạn bảo bị biết cả các cách cái câu cần chào chỉ chị chưa cho chứ có con còn cô của cùng cũng cảm ơn
            đã đang đâu đây để đề đến đi đó đoạn được đọc đưa em gì giúp giùm hai hãy hay hiểu hoặc hỏi hơn khi không khó
            là làm lại lên lời luôn lúc mà mình muốn một này nào nên nếu nêu ngữ nhé nhỉ như nhưng những nói nữa ơi ở
            phải phần ra rất rằng rồi sao sẽ so số tại theo thầy thế thì tìm tôi trả trong trên từ và vào văn vẫn vậy
            về vì việc viết với xin xong xuống""").split("\\s+"));

    /** The same words typed without diacritics; only used when the whole message has none. */
    private static final Set<String> FOLDED_FILLERS =
            FILLERS.stream().map(TextFolding::fold).collect(Collectors.toUnmodifiableSet());

    private SignificantWords() {
    }

    /** Distinct significant words, without diacritics, in the order they appear. */
    static List<String> of(String message) {
        if (message == null) {
            return List.of();
        }
        String lower = Normalizer.normalize(message, Normalizer.Form.NFC).toLowerCase(Locale.ROOT);
        boolean unaccented = TextFolding.fold(lower).equals(lower);
        Set<String> fillers = unaccented ? FOLDED_FILLERS : FILLERS;
        return Arrays.stream(lower.split("[^\\p{L}\\p{N}]+"))
                .filter(w -> w.length() > 1 && !fillers.contains(w))
                .map(TextFolding::fold)
                .distinct()
                .toList();
    }
}
