package com.aistudyguide.common;

import java.text.Normalizer;

/** Chuẩn hoá văn bản đầu vào: Unicode NFC, xuống dòng LF, bỏ ký tự điều khiển, giữ nguyên cấu trúc đề. */
public final class TextNormalizer {

    private TextNormalizer() {
    }

    public static String normalize(String input) {
        if (input == null) {
            return null;
        }
        String text = Normalizer.normalize(input, Normalizer.Form.NFC)
                .replace("\r\n", "\n")
                .replace('\r', '\n');
        StringBuilder out = new StringBuilder(text.length());
        text.codePoints()
                .filter(cp -> cp == '\n' || cp == '\t' || !Character.isISOControl(cp))
                .filter(cp -> cp != 0x200B && cp != 0xFEFF) // zero-width space, BOM
                .forEach(out::appendCodePoint);
        return out.toString().strip();
    }

    public static String normalizeOrNull(String input) {
        String normalized = normalize(input);
        return normalized == null || normalized.isEmpty() ? null : normalized;
    }
}
