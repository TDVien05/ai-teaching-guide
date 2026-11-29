package com.aistudyguide.common.lib;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/** Removes Vietnamese diacritics and lowercases, for accent-insensitive matching (equivalent to f_unaccent in SQL). */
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
