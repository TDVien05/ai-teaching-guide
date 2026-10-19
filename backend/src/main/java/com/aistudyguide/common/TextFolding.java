package com.aistudyguide.common;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/** Bỏ dấu tiếng Việt + chữ thường, dùng để so khớp không phân biệt dấu (tương đương f_unaccent trong SQL). */
public final class TextFolding {

    private static final Pattern MARKS = Pattern.compile("\\p{M}+");

    private TextFolding() {
    }

    public static String fold(String text) {
        if (text == null) {
            return "";
        }
        String decomposed = Normalizer.normalize(text, Normalizer.Form.NFD);
        return MARKS.matcher(decomposed).replaceAll("")
                .replace('đ', 'd').replace('Đ', 'D')
                .toLowerCase(Locale.ROOT);
    }
}
