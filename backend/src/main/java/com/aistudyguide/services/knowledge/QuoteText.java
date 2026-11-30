package com.aistudyguide.services.knowledge;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

final class QuoteText {

    private static final Pattern MARKDOWN = Pattern.compile("[*_#|`]");
    private static final Pattern SPACE = Pattern.compile("\\s+", Pattern.UNICODE_CHARACTER_CLASS);

    private QuoteText() {
    }

    /** Form used to check that a quote occurs in a page: ignores layout, case and Markdown, keeps diacritics. */
    static String normalize(String text) {
        if (text == null) {
            return "";
        }
        String nfc = Normalizer.normalize(text, Normalizer.Form.NFC);
        return SPACE.matcher(MARKDOWN.matcher(nfc).replaceAll("")).replaceAll(" ").strip().toLowerCase(Locale.ROOT);
    }
}
