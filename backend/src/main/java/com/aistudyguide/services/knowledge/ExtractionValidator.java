package com.aistudyguide.services.knowledge;

import com.aistudyguide.common.lib.Taxonomy;
import com.aistudyguide.repo.knowledge.GraphDocument.ExerciseNode;
import com.aistudyguide.repo.knowledge.GraphDocument.Quote;
import com.aistudyguide.repo.knowledge.GraphDocument.TextNode;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SortedMap;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Keeps only what the page text supports, so the model cannot add content (or an answer) of its own. Every text and
 * exercise needs a quote found on a page; titles, authors and concepts must occur in the lesson; skills, genres and
 * sections come from {@link Taxonomy}. The model's reply has no free-text field that is stored without such a check.
 */
final class ExtractionValidator {

    /** @param dropped how many items or labels were removed because they could not be verified */
    record Result(List<TextNode> texts, List<ExerciseNode> exercises, int dropped) {
    }

    static final int MAX_QUOTE_CHARS = 240;
    private static final int MAX_NAME_CHARS = 200;
    private static final Pattern NUMBER = Pattern.compile("\\d{1,2}");

    private final SortedMap<Integer, String> pages = new java.util.TreeMap<>();
    private final String lesson;
    private int dropped;

    private ExtractionValidator(SortedMap<Integer, String> lessonPages) {
        lessonPages.forEach((number, text) -> pages.put(number, QuoteText.normalize(text)));
        lesson = String.join(" ", pages.values());
    }

    static Result validate(JsonNode reply, SortedMap<Integer, String> lessonPages) {
        return new ExtractionValidator(lessonPages).run(reply);
    }

    private Result run(JsonNode reply) {
        Map<String, TextNode> texts = new LinkedHashMap<>();
        for (JsonNode item : reply.path("texts")) {
            String key = item.path("key").asText("");
            String title = item.path("title").asText("").strip();
            Quote quote = key.isEmpty() || texts.containsKey(key) || !inLesson(title) ? null : quote(item);
            if (quote == null) {
                dropped++;
                continue;
            }
            texts.put(key, new TextNode(key, title, optional(item, "author", this::inLesson),
                    optional(item, "genre", Taxonomy.GENRES::contains), quote));
        }

        Map<String, ExerciseNode> exercises = new LinkedHashMap<>();
        for (JsonNode item : reply.path("exercises")) {
            String section = item.path("section").asText("");
            // An exercise without a printed number is number 1.
            String raw = item.path("number").asText("").strip();
            String number = raw.isEmpty() || "null".equals(raw) ? "1" : raw;
            Quote quote = Taxonomy.SECTIONS.containsKey(section) && NUMBER.matcher(number).matches()
                    ? quote(item) : null;
            if (quote == null) {
                dropped++;
                continue;
            }
            ExerciseNode exercise = new ExerciseNode(section, Integer.parseInt(number), quote,
                    keep(item.path("skills"), Taxonomy.SKILLS::containsKey),
                    keep(item.path("about_texts"), texts::containsKey),
                    keep(item.path("concepts"), this::inLesson));
            // The model sometimes returns the sub-questions (a, b, c) of one exercise separately: merge their labels.
            exercises.merge(section + "/" + exercise.number(), exercise, ExtractionValidator::merge);
        }
        return new Result(List.copyOf(texts.values()), List.copyOf(exercises.values()), dropped);
    }

    private Quote quote(JsonNode item) {
        String quote = item.path("quote").asText("").strip();
        if (quote.length() > MAX_QUOTE_CHARS) {
            // A shorter beginning of a real quote is still a real quote.
            String cut = quote.substring(0, MAX_QUOTE_CHARS);
            quote = cut.substring(0, Math.max(cut.lastIndexOf(' '), 1));
        }
        String wanted = QuoteText.normalize(quote);
        if (wanted.isEmpty()) {
            return null;
        }
        int stated = item.path("page").asInt(-1);
        if (pages.getOrDefault(stated, "").contains(wanted)) {
            return new Quote(stated, quote);
        }
        // A wrong page number is corrected only when the quote is verbatim on exactly one page of the lesson.
        List<Integer> found = pages.entrySet().stream().filter(p -> p.getValue().contains(wanted))
                .map(Map.Entry::getKey).toList();
        return found.size() == 1 ? new Quote(found.get(0), quote) : null;
    }

    private boolean inLesson(String value) {
        String wanted = QuoteText.normalize(value);
        return !wanted.isEmpty() && value.length() <= MAX_NAME_CHARS && lesson.contains(wanted);
    }

    private String optional(JsonNode item, String field, java.util.function.Predicate<String> supported) {
        JsonNode value = item.path(field);
        if (!value.isTextual() || value.asText().isBlank()) {
            return null;
        }
        if (supported.test(value.asText().strip())) {
            return value.asText().strip();
        }
        dropped++;
        return null;
    }

    private List<String> keep(JsonNode values, java.util.function.Predicate<String> supported) {
        Set<String> kept = new LinkedHashSet<>();
        for (JsonNode value : values) {
            String text = value.asText("").strip();
            if (supported.test(text)) {
                kept.add(text);
            } else {
                dropped++;
            }
        }
        return List.copyOf(kept);
    }

    private static ExerciseNode merge(ExerciseNode first, ExerciseNode other) {
        return new ExerciseNode(first.section(), first.number(), first.quote(), union(first.skills(), other.skills()),
                union(first.aboutTexts(), other.aboutTexts()), union(first.concepts(), other.concepts()));
    }

    private static List<String> union(List<String> a, List<String> b) {
        return java.util.stream.Stream.concat(a.stream(), b.stream()).distinct().collect(Collectors.toCollection(ArrayList::new));
    }
}
