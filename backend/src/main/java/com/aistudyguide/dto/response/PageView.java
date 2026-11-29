package com.aistudyguide.dto.response;

import com.aistudyguide.entity.attachment.AttachmentPage;

public record PageView(int pageNumber, AttachmentPage.Kind kind, AttachmentPage.TextMethod textMethod,
                       boolean hasFigures, int charCount) {
    public static PageView from(AttachmentPage p) {
        return new PageView(p.getPageNumber(), p.getKind(), p.getTextMethod(),
                p.getFigureDescription() != null && !p.getFigureDescription().isBlank(), p.getText().length());
    }
}
