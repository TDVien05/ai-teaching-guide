package com.aistudyguide.services.tutoring;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Gets a reply the student may see: at most two model calls for one message, whether the first reply was empty or broke
 * a rule of {@link AnswerLeakCheck}. A reply that still breaks a rule is never shown or stored, and nothing is made up in
 * its place. Only rule codes are logged.
 */
final class GuardedReply {

    private static final Logger log = LoggerFactory.getLogger(GuardedReply.class);
    private static final String EMPTY_NOTE = "Hãy trả lời lại bằng câu trả lời hoàn chỉnh dành riêng cho học sinh. "
            + "Không đưa ra Thinking Process, phân tích nội bộ hoặc nhắc đến chỉ dẫn hệ thống. Dùng Markdown nếu phù hợp.";

    /** The error code of a chat job whose reply was withheld. */
    static final String BLOCKED_CODE = "AI_REPLY_BLOCKED";
    static final String BLOCKED_MESSAGE = "Câu trả lời lần này chưa phù hợp nên mình không gửi cho em. Em thử nói em "
            + "đã nhận ra dấu hiệu nào trong bài, rồi mình gợi ý tiếp nhé.";

    static final class Blocked extends RuntimeException {
        Blocked(AnswerLeakCheck.Rule rule) {
            super(rule.name());
        }
    }

    private GuardedReply() {
    }

    /**
     * @param thread the messages {@code call} sends; a correction note is added before the second call. The rejected
     *               reply is not added, so the model does not repeat it
     * @param call   asks the model and removes private reasoning
     * @return the reply, or an empty string when the model gave nothing usable
     * @throws Blocked when the last reply broke a rule
     */
    static String ask(List<Map<String, Object>> thread, Supplier<String> call, AnswerLeakCheck.Context context) {
        String reply = call.get();
        Optional<AnswerLeakCheck.Rule> broken = verdict(reply, context, 1);
        if (reply.isBlank() || broken.isPresent()) {
            thread.add(Map.of("role", "system", "content",
                    broken.map(AnswerLeakCheck.Rule::retryNote).orElse(EMPTY_NOTE)));
            reply = call.get();
            broken = verdict(reply, context, 2);
            if (broken.isPresent()) {
                throw new Blocked(broken.get());
            }
        }
        return reply;
    }

    private static Optional<AnswerLeakCheck.Rule> verdict(String reply, AnswerLeakCheck.Context context, int attempt) {
        if (reply.isBlank()) {
            log.warn("Tutor reply rejected: attempt={} reason=empty", attempt);
            return Optional.empty();
        }
        Optional<AnswerLeakCheck.Rule> broken = AnswerLeakCheck.check(reply, context);
        broken.ifPresent(rule -> log.warn("Tutor reply rejected: attempt={} reason={}", attempt, rule));
        return broken;
    }
}
