package com.aistudyguide.services.knowledge;

import com.aistudyguide.common.lib.Taxonomy;
import com.aistudyguide.common.lib.TextFolding;
import com.aistudyguide.repo.knowledge.KnowledgeEntry;
import com.aistudyguide.repo.knowledge.KnowledgeEntry.RelatedText;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Finds the graph entries a student is talking about, from three signals: the title of a reading text, the wording of an
 * exercise question, and references such as "bài 1 câu 2". Matching ignores diacritics and works on whole words.
 *
 * <p>Genres, authors and concepts can be the very thing an exercise asks for ("cho biết thể thơ"), so they are removed
 * unless the student's own text already contains them. The same goes for a lesson title that names a genre.
 */
final class KnowledgeMatcher {

    static final int MAX_CANDIDATES = 5;
    private static final double TITLE_NOW = 4;
    private static final double TITLE_BEFORE = 2;
    private static final double QUOTE_NOW = 6;
    private static final double QUOTE_BEFORE = 3;
    private static final double LESSON_NOW = 3;
    private static final double LESSON_BEFORE = 1.5;
    private static final double NUMBER_BONUS = 2;
    private static final double SECTION_BONUS = 1;
    private static final double TIE_MARGIN = 0.4;
    private static final double MIN_QUOTE_OVERLAP = 0.6;
    private static final int MIN_QUOTE_WORDS = 5;
    private static final int MIN_TITLE_CHARS = 6;
    private static final Pattern LESSON_REF = Pattern.compile(" bai (?:so )?(\\d{1,3}) ");
    private static final Pattern EXERCISE_REF = Pattern.compile(" (?:cau|bai tap) (?:so )?(\\d{1,2}) ");

    /**
     * @param current    the student's latest message
     * @param background other text of the student's: the assignment, or earlier messages
     */
    record Query(String current, List<String> background, Integer preferredGrade) {
    }

    private record Scored(KnowledgeEntry entry, double score) {
    }

    private final String rawCurrent;
    private final String rawAll;
    private final String current;
    private final List<String> background;
    private final Integer lessonNow;
    private final Integer lessonBefore;
    private final Integer exerciseNumber;
    private final Integer preferredGrade;

    private KnowledgeMatcher(Query query) {
        List<String> others = query.background().stream().filter(t -> t != null && !t.isBlank()).toList();
        rawCurrent = lower(query.current());
        rawAll = rawCurrent + "\n" + others.stream().map(KnowledgeMatcher::lower).collect(Collectors.joining("\n"));
        current = words(query.current());
        background = others.stream().map(KnowledgeMatcher::words).toList();
        lessonNow = reference(LESSON_REF, current);
        lessonBefore = background.stream().map(t -> reference(LESSON_REF, t)).filter(Objects::nonNull).findFirst()
                .orElse(null);
        exerciseNumber = reference(EXERCISE_REF, current);
        preferredGrade = query.preferredGrade();
    }

    static KnowledgeMatch match(List<KnowledgeEntry> catalog, Query query) {
        return new KnowledgeMatcher(query).run(catalog);
    }

    private KnowledgeMatch run(List<KnowledgeEntry> catalog) {
        List<KnowledgeEntry> exercises = catalog.stream().filter(KnowledgeEntry::isExercise).toList();
        boolean aboutAnExercise = exerciseNumber != null || exercises.stream().anyMatch(e -> quoteScore(e) > 0);
        List<Scored> found = aboutAnExercise ? score(exercises) : List.of();
        if (found.isEmpty()) {
            // No particular exercise: answer at the level of the reading text, or of the lesson that was named.
            found = score(catalog.stream().filter(e -> !e.isExercise()).filter(e -> titleScore(e) > 0).toList());
        }
        if (found.isEmpty()) {
            found = score(lessons(catalog));
        }
        if (found.isEmpty()) {
            return KnowledgeMatch.NONE;
        }
        double best = found.stream().mapToDouble(Scored::score).max().orElseThrow();
        List<KnowledgeEntry> top = found.stream().filter(s -> s.score() >= best - TIE_MARGIN).map(Scored::entry)
                .sorted(Comparator.comparing((KnowledgeEntry e) -> !isPreferred(e))
                        .thenComparingInt(KnowledgeEntry::grade).thenComparingInt(KnowledgeEntry::lesson))
                .toList();
        if (top.size() > 1 && top.stream().filter(this::isPreferred).count() == 1) {
            top = top.subList(0, 1);
        }
        KnowledgeMatch.Status status = top.size() == 1 ? KnowledgeMatch.Status.MATCH : KnowledgeMatch.Status.AMBIGUOUS;
        return new KnowledgeMatch(status,
                top.stream().map(this::redact).distinct().limit(MAX_CANDIDATES).toList());
    }

    /** Entries with at least one real signal. A bare "câu 2" scores nothing: it could be any exercise in any book. */
    private List<Scored> score(List<KnowledgeEntry> entries) {
        List<Scored> scored = new ArrayList<>();
        for (KnowledgeEntry entry : entries) {
            double score = titleScore(entry) + quoteScore(entry) + lessonScore(entry);
            if (score <= 0) {
                continue;
            }
            if (entry.isExercise()) {
                if (entry.number().equals(exerciseNumber)) {
                    score += NUMBER_BONUS;
                }
                if (current.contains(" phan " + words(entry.section()).strip() + " ")) {
                    score += SECTION_BONUS;
                }
            }
            scored.add(new Scored(entry, score));
        }
        return scored;
    }

    private double titleScore(KnowledgeEntry entry) {
        double best = 0;
        for (RelatedText text : entry.texts()) {
            String title = words(text.title());
            if (title.strip().contains(" ") && title.strip().length() >= MIN_TITLE_CHARS) {
                if (current.contains(title)) {
                    return TITLE_NOW;
                }
                if (background.stream().anyMatch(t -> t.contains(title))) {
                    best = TITLE_BEFORE;
                }
            } else if (quoted(rawCurrent, text.title())) {
                // A one-word title is an ordinary word, so it only counts inside quotation marks.
                return TITLE_NOW;
            } else if (quoted(rawAll, text.title())) {
                best = TITLE_BEFORE;
            }
        }
        return best;
    }

    private double quoteScore(KnowledgeEntry entry) {
        if (entry.quote() == null) {
            return 0;
        }
        String[] quote = words(entry.quote()).strip().split(" ");
        if (quote.length < MIN_QUOTE_WORDS) {
            return 0;
        }
        if (overlap(quote, current) >= MIN_QUOTE_OVERLAP) {
            return QUOTE_NOW;
        }
        return background.stream().anyMatch(t -> overlap(quote, t) >= MIN_QUOTE_OVERLAP) ? QUOTE_BEFORE : 0;
    }

    /** Share of the quote's word pairs that occur in the text. */
    private static double overlap(String[] quote, String text) {
        int found = 0;
        for (int i = 0; i + 1 < quote.length; i++) {
            if (text.contains(" " + quote[i] + " " + quote[i + 1] + " ")) {
                found++;
            }
        }
        return (double) found / (quote.length - 1);
    }

    private double lessonScore(KnowledgeEntry entry) {
        if (lessonNow != null) {
            return entry.lesson() == lessonNow ? LESSON_NOW : 0;
        }
        return lessonBefore != null && entry.lesson() == lessonBefore ? LESSON_BEFORE : 0;
    }

    /** One entry per lesson, carrying the titles of its texts. */
    private static List<KnowledgeEntry> lessons(List<KnowledgeEntry> catalog) {
        Map<String, List<KnowledgeEntry>> grouped = catalog.stream().collect(Collectors.groupingBy(
                e -> e.grade() + "|" + e.lesson() + "|" + e.lessonTitle(), LinkedHashMap::new, Collectors.toList()));
        return grouped.values().stream().map(group -> {
            KnowledgeEntry first = group.get(0);
            List<RelatedText> texts = List.copyOf(group.stream().flatMap(e -> e.texts().stream())
                    .collect(Collectors.toCollection(LinkedHashSet::new)));
            return new KnowledgeEntry(first.grade(), first.lesson(), first.lessonTitle(), null, null, null, texts,
                    List.of(), List.of());
        }).toList();
    }

    private boolean isPreferred(KnowledgeEntry entry) {
        return preferredGrade != null && entry.grade() == preferredGrade;
    }

    private KnowledgeEntry redact(KnowledgeEntry entry) {
        List<RelatedText> texts = entry.texts().stream()
                .map(t -> new RelatedText(t.title(), mentioned(t.author()), mentioned(t.genre()))).toList();
        return new KnowledgeEntry(entry.grade(), entry.lesson(), safeTitle(entry.lessonTitle()), entry.section(),
                entry.number(), entry.quote(), texts, entry.skills(),
                entry.concepts().stream().filter(c -> mentioned(c) != null).toList());
    }

    /** Some books name a lesson after its genre: such a title is dropped unless the student already said the genre. */
    private String safeTitle(String title) {
        String folded = words(title);
        boolean revealsGenre = Taxonomy.GENRES.stream().filter(g -> !"Khác".equals(g))
                .anyMatch(g -> folded.contains(words(g)) && mentioned(g) == null);
        return revealsGenre ? "" : title;
    }

    /** The value itself when the student's own text already says it (diacritics included), otherwise {@code null}. */
    private String mentioned(String value) {
        if (value == null) {
            return null;
        }
        Pattern whole = Pattern.compile("(?<![\\p{L}\\p{N}])" + Pattern.quote(lower(value)) + "(?![\\p{L}\\p{N}])");
        return whole.matcher(rawAll).find() ? value : null;
    }

    private static boolean quoted(String raw, String title) {
        return Pattern.compile("[\"'“‘«]\\s*" + Pattern.quote(lower(title)) + "\\s*[\"'”’»]").matcher(raw).find();
    }

    private static Integer reference(Pattern pattern, String text) {
        Matcher matcher = pattern.matcher(text);
        return matcher.find() ? Integer.valueOf(matcher.group(1)) : null;
    }

    private static String lower(String text) {
        return text == null ? "" : Normalizer.normalize(text, Normalizer.Form.NFC).toLowerCase(Locale.ROOT);
    }

    /** Folded words separated and surrounded by single spaces, so {@code contains} only matches whole words. */
    private static String words(String text) {
        return Arrays.stream(TextFolding.fold(text).split("[^\\p{L}\\p{N}]+")).filter(w -> !w.isEmpty())
                .collect(Collectors.joining(" ", " ", " "));
    }
}
