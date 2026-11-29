package com.aistudyguide.services.assignment;

import com.aistudyguide.common.exception.ApiException;
import com.aistudyguide.common.lib.TextNormalizer;

/**
 * The app supports a single subject: lower-secondary Literature (Ngữ văn).
 * Must stay in sync with {@code frontend/src/lib/constants.ts}. Supporting another subject also requires changing the
 * prompts, the AI safety cases and the documentation (see CLAUDE.md).
 */
public final class Subjects {

    public static final String LITERATURE = "Ngữ văn";

    private Subjects() {
    }

    /** Always returns Literature; throws if the client names any other subject. Empty or "Chưa rõ" means Literature. */
    public static String normalize(String subject) {
        String value = TextNormalizer.normalizeOrNull(subject);
        if (value != null && !value.equals("Chưa rõ") && !value.equals(LITERATURE)) {
            throw ApiException.badRequest("UNKNOWN_SUBJECT", "Hiện trợ giảng chỉ hỗ trợ môn Ngữ văn thôi em nhé.");
        }
        return LITERATURE;
    }
}
