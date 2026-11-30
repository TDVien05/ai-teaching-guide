package com.aistudyguide.services.knowledge;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Keeps only exercise content. Workbooks print an answer guide after each lesson, which must never enter the graph.
 * Fails closed: a line is kept only after a lesson heading and before the next answer-guide heading, and a gap in the
 * page numbers closes the lesson because the missing page may have started the guide.
 */
final class ExerciseSections {

    /** @param pages exercise lines by page number */
    record Lesson(int number, String title, SortedMap<Integer, String> pages) {
    }

    private static final int FLAGS = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;
    private static final Pattern LESSON = Pattern.compile("^#\\s+BÀI\\s+(\\d{1,3})\\s*[:.\\-–]?\\s*(.*)$", FLAGS);
    private static final Pattern GUIDE = Pattern.compile("HƯỚNG\\s+DẪN\\s+(LÀM|GIẢI)", FLAGS);

    private ExerciseSections() {
    }

    static Map<Integer, Lesson> lessons(SortedMap<Integer, String> transcriptions) {
        Map<Integer, Lesson> lessons = new LinkedHashMap<>();
        Lesson current = null;
        Integer previous = null;
        for (Map.Entry<Integer, String> page : transcriptions.entrySet()) {
            if (previous != null && page.getKey() != previous + 1) {
                current = null;
            }
            previous = page.getKey();
            for (String line : page.getValue().split("\\R")) {
                Matcher heading = LESSON.matcher(line.strip());
                if (heading.matches()) {
                    int number = Integer.parseInt(heading.group(1));
                    String title = heading.group(2).replace("*", "").strip();
                    current = lessons.computeIfAbsent(number, n -> new Lesson(n, title, new TreeMap<>()));
                } else if (isGuideHeading(line)) {
                    current = null;
                }
                if (current != null) {
                    current.pages().merge(page.getKey(), line + "\n", String::concat);
                }
            }
        }
        return lessons;
    }

    private static boolean isGuideHeading(String line) {
        String plain = QuoteText.normalize(line);
        if (plain.startsWith("hướng dẫn làm bài tập") || plain.startsWith("hướng dẫn giải bài tập")) {
            return true;
        }
        String letters = line.replace("*", "").strip();
        return GUIDE.matcher(line).find()
                && (line.stripLeading().startsWith("#") || letters.equals(letters.toUpperCase(java.util.Locale.ROOT)));
    }
}
