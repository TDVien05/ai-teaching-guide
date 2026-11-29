package com.aistudyguide.common.lib;

import java.text.Normalizer;

/** Normalizes input text: Unicode NFC, LF line breaks, control characters removed, assignment structure preserved. */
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
