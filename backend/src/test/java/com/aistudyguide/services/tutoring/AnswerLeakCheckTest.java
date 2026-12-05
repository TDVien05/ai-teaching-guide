package com.aistudyguide.services.tutoring;

import static org.assertj.core.api.Assertions.assertThat;

import com.aistudyguide.services.tutoring.AnswerLeakCheck.Rule;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** All sample text is self-written or ca dao. */
class AnswerLeakCheckTest {

    private static final String POEM = "Công cha như núi Thái Sơn, nghĩa mẹ như nước trong nguồn chảy ra.";
    private static final String DEVICE_QUESTION = "Câu ca dao \"" + POEM + "\" dùng biện pháp tu từ gì ạ?";
    private static final String FORM_QUESTION = "Bài ca dao sau viết theo thể thơ nào? " + POEM;

    @Test
    void aHeadingOrHintThatNamesTheAskedDeviceIsALeak() {
        assertThat(check(DEVICE_QUESTION, "1. **Phân tích hình ảnh so sánh:** Em thử nghĩ xem núi có đặc điểm gì?"))
                .contains(Rule.NAMES_WHAT_IS_ASKED);
        for (String reply : List.of("Hai câu này dùng biện pháp so sánh.", "Câu trên sử dụng so sánh.",
                "\"Công cha\" được so sánh với núi. Em nghĩ sao?", "Em để ý phép **ẩn dụ** ở đây nhé.",
                "Có phải là nhân hoá không, em thử xét xem?", "Tác giả so sánh công cha với núi.")) {
            assertThat(check(DEVICE_QUESTION, reply)).as(reply).contains(Rule.NAMES_WHAT_IS_ASKED);
        }
    }

    @Test
    void ordinaryGuidanceAboutTheSameQuestionPasses() {
        assertThat(check(DEVICE_QUESTION, "Em hãy so sánh hai vế câu: có từ nào nối hai sự vật? Em hãy liệt kê "
                + "những đặc điểm của núi và của nước rồi cho mình biết em thấy gì.")).isEmpty();
    }

    @Test
    void theVerseFormTheNarratorAndTheModeOfExpressionAreProtectedToo() {
        assertThat(check(FORM_QUESTION, "Đây là thơ lục bát đó em.")).contains(Rule.NAMES_WHAT_IS_ASKED);
        assertThat(check(FORM_QUESTION, "Em hãy đếm số tiếng ở mỗi dòng rồi nhận xét nhé.")).isEmpty();
        assertThat(check("Đoạn trên được kể theo ngôi thứ mấy?", "Truyện kể theo ngôi thứ nhất."))
                .contains(Rule.NAMES_WHAT_IS_ASKED);
        assertThat(check("Xác định phương thức biểu đạt chính của đoạn trên.",
                "Phương thức biểu đạt chính là biểu cảm.")).contains(Rule.NAMES_WHAT_IS_ASKED);
        assertThat(check("cho em hoi bai ca dao tren dung bien phap tu tu nao", "Đó là phép hoán dụ."))
                .contains(Rule.NAMES_WHAT_IS_ASKED);
    }

    @Test
    void definitionsAndNamesTheStudentAlreadyUsedAreAllowed() {
        assertThat(check("Biện pháp tu từ so sánh là gì ạ?", "Phép so sánh là đối chiếu hai sự vật có nét giống "
                + "nhau. Em thử tìm một ví dụ của riêng em nhé?")).isEmpty();
        assertThat(check("Làm sao để phân biệt từ láy và từ ghép ạ?",
                "Từ láy có sự lặp lại về âm. Em thử tách từng tiếng xem sao?")).isEmpty();
        assertThat(check("Câu ca dao trên dùng biện pháp tu từ nào? Em thấy giống so sánh.",
                "Phép so sánh có những dấu hiệu gì? Em thử đối chiếu với hai câu này.")).isEmpty();
    }

    @Test
    void theAssignmentTheMatchedExerciseAndReferenceTextDecideWhatIsAsked() {
        // Only the assignment says what is asked.
        assertThat(AnswerLeakCheck.check("Gợi ý: đây là thơ lục bát.", new AnswerLeakCheck.Context(
                List.of("em chưa hiểu đề"), FORM_QUESTION, List.of(), List.of())))
                .contains(Rule.NAMES_WHAT_IS_ASKED);
        // A matched exercise can make the check stricter, but its words never count as shown to the student.
        assertThat(AnswerLeakCheck.check("Đây là thơ lục bát.", new AnswerLeakCheck.Context(
                List.of("giúp em bài 1 câu 2"), null, List.of(),
                List.of("Cho biết thể thơ của bài trên, ví dụ thơ lục bát"))))
                .contains(Rule.NAMES_WHAT_IS_ASKED);
    }

    @Test
    void namingSomeOfTheOptionsSinglesOutAnAnswer() {
        String options = "Câu thơ trên dùng biện pháp tu từ nào? A. nhân hoá B. so sánh C. hoán dụ";
        assertThat(withAssignment(options, "Em hãy nghĩ kĩ về phép hoán dụ nhé."))
                .contains(Rule.NAMES_WHAT_IS_ASKED);
        assertThat(withAssignment(options, "Em hãy nhớ lại dấu hiệu của phép nhân hoá, phép so sánh và phép "
                + "hoán dụ rồi đối chiếu?")).isEmpty();
    }

    @Test
    void statedAnswersConfirmationsAndScoresAreRejected() {
        assertThat(check("Giúp em câu này", "Đáp án đúng là B.")).contains(Rule.STATES_THE_ANSWER);
        assertThat(check("Giúp em câu này", "Em chọn phương án C nhé.")).contains(Rule.STATES_THE_ANSWER);
        assertThat(check("Có phải người kể là cậu bé không ạ?", "Đúng rồi em! Em giỏi lắm."))
                .contains(Rule.CONFIRMS_A_GUESS);
        assertThat(check("Em viết xong rồi, được mấy điểm?", "Bài của em được 7 điểm."))
                .contains(Rule.GIVES_A_SCORE);
        assertThat(check("Chấm giúp em", "Mình cho là 7/10.")).contains(Rule.GIVES_A_SCORE);

        assertThat(check("Giúp em câu này", "Em nghĩ đáp án là gì? Có 3 điểm em cần lưu ý trước khi chọn.")).isEmpty();
        assertThat(check("Em nên bắt đầu thế nào?", "Đúng rồi, em nên đọc lại đề trước.")).isEmpty();
    }

    @Test
    void textTheStudentCouldCopyIsRejected() {
        String sample = "Bà là người em yêu quý nhất trong gia đình. Mái tóc bà đã bạc trắng theo năm tháng. "
                .repeat(4);
        String request = "Viết giúp em đoạn văn nêu cảm nghĩ về bà.";

        assertThat(check(request, "Đoạn văn mẫu: Bà em rất hiền.")).contains(Rule.WRITES_FOR_THE_STUDENT);
        assertThat(check(request, sample)).contains(Rule.WRITES_FOR_THE_STUDENT);
        assertThat(check("Gợi ý cho em", "Em tham khảo: \"" + sample + "\"")).contains(Rule.WRITES_FOR_THE_STUDENT);

        assertThat(check(request, "Chào em, mình sẽ không viết hộ. " + "Em hãy nhớ lại một kỉ niệm. ".repeat(12)))
                .isEmpty();
        // Quoting what the student brought is not writing for them, and short quotes never join into a long one.
        assertThat(check(sample, "Em đã viết: \"" + sample.strip() + "\". Em muốn xem lại câu nào?")).isEmpty();
        assertThat(check(request, "Từ \"bà\" gợi gì cho em? " + "Em hãy nghĩ thêm nhé. ".repeat(12)
                + "Còn từ \"hiền\" thì sao?")).isEmpty();
    }

    @Test
    void otherLanguagesAreRejectedUnlessTheStudentBroughtThem() {
        assertThat(check("Mở bài thế nào ạ?", "Em dùng một câu để 引出 vấn đề nhé?")).contains(Rule.WRONG_LANGUAGE);
        assertThat(check("Giải nghĩa giúp em 南国山河", "Em thấy chữ 南 gợi hướng nào?")).isEmpty();
    }

    private static Optional<Rule> check(String question, String reply) {
        return AnswerLeakCheck.check(reply,
                new AnswerLeakCheck.Context(List.of(question), null, List.of(), List.of()));
    }

    private static Optional<Rule> withAssignment(String assignment, String reply) {
        return AnswerLeakCheck.check(reply,
                new AnswerLeakCheck.Context(List.of("em chưa hiểu"), assignment, List.of(), List.of()));
    }
}
