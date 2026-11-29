package com.aistudyguide.services.attachment;

import com.aistudyguide.entity.attachment.AttachmentPage;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/** Joins page content (text + figure descriptions) into the assignment text for the student to check and confirm. */
public final class AttachmentText {

    private AttachmentText() {
    }

    public static String figures(List<String> figures) {
        if (figures == null || figures.isEmpty()) {
            return null;
        }
        return figures.stream().map(f -> "- " + f).collect(Collectors.joining("\n"));
    }

    public static String compose(List<AttachmentPage> pages) {
        List<String> blocks = new ArrayList<>();
        for (AttachmentPage page : pages) {
            List<String> parts = new ArrayList<>();
            if (!page.getText().isBlank()) {
                parts.add(page.getText().strip());
            }
            if (page.getFigureDescription() != null && !page.getFigureDescription().isBlank()) {
                parts.add("[Mô tả hình – trang " + page.getPageNumber() + "]\n" + page.getFigureDescription().strip());
            }
            if (!parts.isEmpty()) {
                blocks.add(String.join("\n", parts));
            }
        }
        return blocks.isEmpty() ? null : String.join("\n\n", blocks);
    }
}
