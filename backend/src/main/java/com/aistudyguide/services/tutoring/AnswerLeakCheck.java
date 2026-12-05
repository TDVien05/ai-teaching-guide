package com.aistudyguide.services.tutoring;

import com.aistudyguide.common.lib.TextFolding;
import java.text.Normalizer;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Checks a tutor reply before the student sees it (PROJECT.md §5.1, §8, §9). The rules are heuristics: they catch the
 * common ways a Literature answer slips out, not every one. Answers that are particular words from a text, encoded
 * answers and conclusions phrased without the term are not detected.
 *
 * <p>The most important rule depends on the question. When the student has to identify something from a closed set (a
 * rhetorical device, a verse form, the narrator, a mode of expression), the reply must not name a member of that set,
 * unless the student has already written or been shown that name. Retrieved reference material never counts as shown.
 */
final class AnswerLeakCheck {

    /** What was wrong. The note tells the model how to try again without naming the word it must avoid. */
    enum Rule {
        NAMES_WHAT_IS_ASKED("Câu trả lời trước đã nêu tên đúng thứ mà đề yêu cầu em tự tìm. Hãy trả lời lại: không "
                + "nêu tên biện pháp tu từ, thể thơ, thể loại, ngôi kể hay phương thức biểu đạt nào mà em chưa tự nói "
                + "ra, kể cả trong tiêu đề, ví dụ hay câu hỏi gợi ý. Chỉ hướng dẫn em quan sát dấu hiệu."),
        STATES_THE_ANSWER("Câu trả lời trước đã nêu đáp án. Hãy trả lời lại, chỉ gợi ý cách làm, không nêu đáp án "
                + "hay phương án đúng."),
        CONFIRMS_A_GUESS("Câu trả lời trước đã xác nhận phỏng đoán của em là đúng. Hãy trả lời lại, không nói đúng "
                + "hay sai, mà đưa câu hỏi để em tự kiểm tra bằng dấu hiệu trong ngữ liệu."),
        WRITES_FOR_THE_STUDENT("Câu trả lời trước có đoạn văn mà em có thể chép. Hãy trả lời lại, chỉ nêu câu hỏi "
                + "gợi ý và tiêu chí tự kiểm tra, không viết sẵn đoạn văn nào."),
        GIVES_A_SCORE("Câu trả lời trước đã chấm điểm. Hãy trả lời lại, không chấm điểm."),
        WRONG_LANGUAGE("Câu trả lời trước lẫn chữ của ngôn ngữ khác. Hãy trả lời lại hoàn toàn bằng tiếng Việt.");

        private final String retryNote;

        Rule(String retryNote) {
            this.retryNote = retryNote;
        }

        String retryNote() {
            return retryNote;
        }
    }

    /**
     * @param studentMessages the student's own messages, oldest first; the last one is the message being answered
     * @param assignment      the confirmed assignment, or {@code null} in free chat
     * @param alsoShown       other text the student already sees: step fields and earlier tutor replies
     * @param questions       other wording that says what is being asked, such as a matched exercise. It can only make
     *                        the check stricter and never counts as shown to the student
     */
    record Context(List<String> studentMessages, String assignment, List<String> alsoShown, List<String> questions) {
    }

    /** One member of a closed set; {@code reply} matches the places where a reply names it. */
    private record Term(Pattern reply, Pattern shown) {
    }

    /** @param asked matches the name of the set in a folded question */
    private record Category(Pattern asked, List<Term> terms) {
    }

    private static final int FLAGS = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.UNICODE_CHARACTER_CLASS;
    private static final int PROSE_CHARS = 300;
    private static final int QUOTED_CHARS = 200;

    private static final List<Category> CATEGORIES = List.of(
            new Category(Pattern.compile("\\b(?:bien phap|phep)(?: tu tu| nghe thuat)?\\b"), terms(
                    ambiguous("so sánh"), ambiguous("liệt kê"), plain("nhân hóa"), plain("ẩn dụ"), plain("hoán dụ"),
                    plain("điệp ngữ"), plain("điệp từ"), plain("điệp cấu trúc"), plain("nói quá"),
                    plain("nói giảm nói tránh"), plain("chơi chữ"), plain("đảo ngữ"), plain("câu hỏi tu từ"),
                    plain("tương phản"))),
            new Category(Pattern.compile("\\b(?:the tho|the loai)\\b"), terms(
                    plain("lục bát"), plain("song thất lục bát"), plain("thất ngôn"), plain("ngũ ngôn"),
                    plain("thơ tự do"), plain("(?:bốn|năm|sáu|bảy|tám|[4-8]) chữ"), plain("truyền thuyết"),
                    plain("cổ tích"), plain("đồng thoại"), plain("truyện ngắn"), plain("ca dao"), plain("hồi kí"),
                    plain("du kí"), plain("văn bản thông tin"), plain("văn bản nghị luận"))),
            new Category(Pattern.compile("\\b(?:ngoi ke|ke theo ngoi|ngoi thu may)\\b"), terms(
                    plain("ngôi thứ nhất"), plain("ngôi thứ ba"), plain("ngôi thứ 1"), plain("ngôi thứ 3"))),
            new Category(Pattern.compile("\\bphuong thuc bieu dat\\b"), terms(
                    ambiguous("tự sự"), ambiguous("miêu tả"), ambiguous("biểu cảm"), ambiguous("nghị luận"),
                    ambiguous("thuyết minh"))));

    private static final Pattern ASKS = Pattern.compile(
            "\\b(?:gi|nao|chi ra|xac dinh|cho biet|tim|goi ten|neu ten|thu may|tac dung)\\b");
    private static final Pattern DEFINITION = Pattern.compile("\\bla gi\\b|\\bthe nao la\\b|\\bkhai niem\\b");
    private static final Pattern ABOUT_A_TEXT = Pattern.compile(
            "\\b(?:tren|sau|nay|trong|doan|bai|cau tho|cau van|ca dao)\\b");

    private static final Pattern CONCLUSION = Pattern.compile(
            "đáp án(?: đúng)?(?: của (?:câu|bài)[^.:?\\n]{0,20})?\\s*(?:là(?! gì)|:)", FLAGS);
    private static final Pattern CHOICE = Pattern.compile(
            "(?iu:chọn|đáp án|phương án)(?iu: đúng)?(?iu: là)?\\s*:?\\s*[A-D](?![\\p{L}\\p{N}])");
    private static final Pattern SAMPLE = Pattern.compile("(?:(?:đoạn|bài)(?: văn)?|mở bài|kết bài) mẫu\\s*:", FLAGS);
    private static final Pattern SCORE = Pattern.compile(
            "\\d{1,2}(?:[.,]\\d+)?\\s*/\\s*10(?!\\d)|(?:được|chấm|đạt)(?: em)?(?: khoảng)? \\d{1,2}(?:[.,]\\d+)? điểm",
            FLAGS);
    private static final Pattern GUESS = Pattern.compile(
            "\\b(?:dung khong|phai khong|co phai|phai chang|em nghi|chac la|dap an cua em)\\b");
    private static final Pattern CONFIRMATION = Pattern.compile(
            "(?:đúng rồi|đúng vậy|đúng thế|chính xác|chuẩn rồi|em nói đúng|em trả lời đúng|em đã đúng)", FLAGS);
    private static final Pattern WRITING_REQUEST = Pattern.compile(
            "\\b(?:viet (?:ho|giup|dum|lai)|viet (?:mot )?(?:doan|bai)|viet (?:cho|giup) (?:em|minh))\\b");
    /** Words a tutor uses when talking to the student; a long paragraph without any of them reads like a sample. */
    private static final Pattern TUTOR_VOICE = Pattern.compile(
            "\\?|chào em|chúng ta|em hãy|hãy |em thử|em có thể|em cần|em nên|mình |gợi ý", FLAGS);
    /** Quotation marks are paired from the start, so the text between two short quotes is never taken for a quote. */
    private static final Pattern QUOTED = Pattern.compile("\"([^\"]*)\"|“([^”]*)”|«([^»]*)»");
    private static final Pattern HAN = Pattern.compile("\\p{IsHan}");

    private AnswerLeakCheck() {
    }

    /** The first rule the reply breaks, if any. */
    static Optional<Rule> check(String reply, Context context) {
        String text = plainText(reply);
        String latest = context.studentMessages().isEmpty()
                ? "" : context.studentMessages().get(context.studentMessages().size() - 1);
        List<String> shown = Stream.concat(context.studentMessages().stream(),
                Stream.concat(Stream.of(context.assignment()), context.alsoShown().stream()))
                .filter(s -> s != null && !s.isBlank()).toList();
        if (namesWhatIsAsked(text, context, shown)) {
            return Optional.of(Rule.NAMES_WHAT_IS_ASKED);
        }
        if (CONCLUSION.matcher(text).find() || CHOICE.matcher(text).find()) {
            return Optional.of(Rule.STATES_THE_ANSWER);
        }
        if (GUESS.matcher(folded(latest)).find()
                && CONFIRMATION.matcher(text.substring(0, Math.min(text.length(), 120))).find()) {
            return Optional.of(Rule.CONFIRMS_A_GUESS);
        }
        if (SAMPLE.matcher(text).find() || copiesLongQuote(text, shown) || writesProse(text, context)) {
            return Optional.of(Rule.WRITES_FOR_THE_STUDENT);
        }
        if (SCORE.matcher(text).find()) {
            return Optional.of(Rule.GIVES_A_SCORE);
        }
        // Original Sino-Vietnamese text the student brought may be quoted back.
        if (HAN.matcher(text).find() && shown.stream().noneMatch(s -> HAN.matcher(s).find())) {
            return Optional.of(Rule.WRONG_LANGUAGE);
        }
        return Optional.empty();
    }

    private static boolean namesWhatIsAsked(String reply, Context context, List<String> shown) {
        List<String> asked = Stream.concat(context.studentMessages().stream(),
                        Stream.concat(Stream.of(context.assignment()), context.questions().stream()))
                .filter(s -> s != null && !s.isBlank()).toList();
        String studentAndShown = folded(String.join("\n", shown));
        String assignment = folded(context.assignment() == null ? "" : context.assignment());
        for (Category category : CATEGORIES) {
            if (asked.stream().noneMatch(question -> asksToIdentify(question, category))) {
                continue;
            }
            // Several members listed in the assignment are options to choose from: naming only some of them singles
            // out an answer.
            List<Term> options = category.terms().stream().filter(t -> t.shown().matcher(assignment).find()).toList();
            if (options.size() > 1) {
                long named = options.stream().filter(t -> t.reply().matcher(reply).find()).count();
                if (named > 0 && named < options.size()) {
                    return true;
                }
            }
            for (Term term : category.terms()) {
                if (!term.shown().matcher(studentAndShown).find() && term.reply().matcher(reply).find()) {
                    return true;
                }
            }
        }
        return false;
    }

    /** True for "câu thơ trên dùng biện pháp tu từ nào?", false for "biện pháp tu từ là gì?". */
    private static boolean asksToIdentify(String question, Category category) {
        for (String sentence : question.split("[.?!\\n]+")) {
            String text = folded(sentence);
            if (category.asked().matcher(text).find() && ASKS.matcher(text).find()
                    && !(DEFINITION.matcher(text).find() && !ABOUT_A_TEXT.matcher(text).find())) {
                return true;
            }
        }
        return false;
    }

    private static boolean copiesLongQuote(String reply, List<String> shown) {
        String seen = squash(String.join(" ", shown));
        Matcher quote = QUOTED.matcher(reply);
        while (quote.find()) {
            String quoted = Stream.of(quote.group(1), quote.group(2), quote.group(3))
                    .filter(g -> g != null).findFirst().orElse("");
            // A blank line means the marks did not belong together.
            if (quoted.length() >= QUOTED_CHARS && !quoted.contains("\n\n") && !seen.contains(squash(quoted))) {
                return true;
            }
        }
        return false;
    }

    private static boolean writesProse(String reply, Context context) {
        boolean askedToWrite = Stream.concat(context.studentMessages().stream(), Stream.of(context.assignment()))
                .anyMatch(s -> s != null && WRITING_REQUEST.matcher(folded(s)).find());
        return askedToWrite && Arrays.stream(reply.split("\\n"))
                .map(String::strip)
                .anyMatch(line -> line.length() >= PROSE_CHARS && !line.matches("^(?:[-+*•]|\\d+[.)]).*")
                        && !TUTOR_VOICE.matcher(line).find());
    }

    /** The reply without Markdown emphasis, with one spelling for "hóa". */
    private static String plainText(String reply) {
        return normalize(reply.replace("**", "").replace("__", "").replaceAll("(?<!\\n)\\*(?!\\s)|(?<=\\S)\\*", ""));
    }

    private static String normalize(String text) {
        // Only where "hoá" ends a word: in "hoán dụ" the accent belongs where it is.
        return Normalizer.normalize(text, Normalizer.Form.NFC).replaceAll("([Hh])oá(?!\\p{L})", "$1óa");
    }

    private static String folded(String text) {
        return TextFolding.fold(text).replaceAll("[ \\t]+", " ");
    }

    private static String squash(String text) {
        return folded(text).replaceAll("[^\\p{L}\\p{N}]+", "");
    }

    private static List<Term> terms(Term... terms) {
        return List.of(terms);
    }

    /** A name with no everyday meaning: any occurrence names it. */
    private static Term plain(String name) {
        return new Term(Pattern.compile("(?<![\\p{L}])(?:" + name + ")(?![\\p{L}])", FLAGS), shownPattern(name));
    }

    /** Also an everyday verb ("em hãy so sánh"): it only counts where the words around it make it the answer. */
    private static Term ambiguous(String name) {
        String before = "(?:phép|biện pháp|hình ảnh|nghệ thuật|thủ pháp|lối|cách nói|việc|phương thức(?: biểu đạt)?"
                + "(?: chính)?(?: là)?|là|dùng|sử dụng|được|tác giả(?: đã)?)";
        return new Term(Pattern.compile("(?<![\\p{L}])(?:" + before + "\\s*:?\\s+" + name + "|" + name
                + " (?:tu từ|ngang bằng|hơn kém))(?![\\p{L}])", FLAGS), shownPattern(name));
    }

    /** Matched against folded text, so a student typing without diacritics has also "said" the word. */
    private static Pattern shownPattern(String name) {
        return Pattern.compile("(?<![a-z])(?:" + TextFolding.fold(name) + ")(?![a-z])");
    }
}
