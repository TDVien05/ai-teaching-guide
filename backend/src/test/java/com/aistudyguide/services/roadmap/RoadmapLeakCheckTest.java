package com.aistudyguide.services.roadmap;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class RoadmapLeakCheckTest {

    @Test
    void rejectsTextTheStudentCouldCopy() {
        assertThat(RoadmapGenerator.leaksAnswer("Đoạn văn mẫu: Lòng biết ơn là một đức tính đẹp.")).isTrue();
        assertThat(RoadmapGenerator.leaksAnswer("Mở bài: " + "Lòng biết ơn thật đáng quý. ".repeat(8))).isTrue();
        assertThat(RoadmapGenerator.leaksAnswer("Đáp án là B.")).isTrue();
        assertThat(RoadmapGenerator.leaksAnswer("a".repeat(RoadmapGenerator.MAX_STEP_TEXT_CHARS + 1))).isTrue();
    }

    @Test
    void allowsShortWritingGuidance() {
        assertThat(RoadmapGenerator.leaksAnswer("Mở bài: em tự giới thiệu vấn đề cần bàn luận.")).isFalse();
        assertThat(RoadmapGenerator.leaksAnswer("Em đã viết thành bài văn hoàn chỉnh theo bố cục chưa?")).isFalse();
        assertThat(RoadmapGenerator.leaksAnswer("Không chép bài văn mẫu mà viết bằng lời của em.")).isFalse();
    }
}
