package com.aistudyguide.services.retrieval;

import java.util.ArrayList;
import java.util.List;

/**
 * Splits text into chunks of ~{@value #TARGET_CHARS} characters, preferring paragraph then sentence boundaries, with a
 * {@value #OVERLAP_CHARS}-character overlap so no context is lost at boundaries. Lower-secondary assignments are
 * usually short, so most produce a single chunk.
 */
public final class TextChunker {

    static final int TARGET_CHARS = 900;
    static final int MAX_CHARS = 1_200;
    static final int OVERLAP_CHARS = 150;

    private TextChunker() {
    }

    public static List<String> chunk(String text) {
        List<String> chunks = new ArrayList<>();
        if (text == null || text.isBlank()) {
            return chunks;
        }
        String normalized = text.strip();
        if (normalized.length() <= MAX_CHARS) {
            chunks.add(normalized);
            return chunks;
        }
        List<String> units = new ArrayList<>();
        for (String paragraph : normalized.split("\\n\\s*\\n")) {
            if (paragraph.length() <= MAX_CHARS) {
                units.add(paragraph.strip());
            } else {
                units.addAll(splitLong(paragraph.strip()));
            }
        }
        StringBuilder current = new StringBuilder();
        for (String unit : units) {
            if (unit.isEmpty()) {
                continue;
            }
            if (current.length() > 0 && current.length() + unit.length() + 2 > TARGET_CHARS) {
                chunks.add(current.toString().strip());
                String tail = overlapTail(current.toString());
                current = new StringBuilder(tail);
            }
            if (current.length() > 0) {
                current.append("\n\n");
            }
            current.append(unit);
        }
        if (!current.toString().isBlank()) {
            chunks.add(current.toString().strip());
        }
        return chunks;
    }

    private static List<String> splitLong(String paragraph) {
        List<String> parts = new ArrayList<>();
        StringBuilder sb = new StringBuilder();
        for (String sentence : paragraph.split("(?<=[.!?;:])\\s+")) {
            if (sentence.length() > MAX_CHARS) {
                for (int i = 0; i < sentence.length(); i += TARGET_CHARS) {
                    parts.add(sentence.substring(i, Math.min(sentence.length(), i + TARGET_CHARS)));
                }
                continue;
            }
            if (sb.length() + sentence.length() + 1 > TARGET_CHARS && sb.length() > 0) {
                parts.add(sb.toString().strip());
                sb.setLength(0);
            }
            sb.append(sentence).append(' ');
        }
        if (!sb.toString().isBlank()) {
            parts.add(sb.toString().strip());
        }
        return parts;
    }

    private static String overlapTail(String text) {
        if (text.length() <= OVERLAP_CHARS) {
            return "";
        }
        String tail = text.substring(text.length() - OVERLAP_CHARS);
        int space = tail.indexOf(' ');
        return space >= 0 ? tail.substring(space + 1) : tail;
    }
}
