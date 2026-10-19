package com.aistudyguide.common;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class TextNormalizerTest {

    // Dựng ký tự đặc biệt từ code point để test không phụ thuộc cách lưu file nguồn.
    private static String cp(int... codePoints) {
        return new String(codePoints, 0, codePoints.length);
    }

    @Test
    void composesVietnameseToNfc() {
        String decomposed = "Ho" + cp(0x0301) + "a ho" + cp(0x0323) + "c"; // "Hóa học" dạng NFD
        String composed = "H" + cp(0x00F3) + "a h" + cp(0x1ECD) + "c";
        assertThat(decomposed).isNotEqualTo(composed);
        assertThat(TextNormalizer.normalize(decomposed)).isEqualTo(composed);
    }

    @Test
    void keepsLineStructureButDropsControlCharacters() {
        String input = "  Câu 1:\r\n\ta = 2" + cp(0x07) + cp(0x200B) + "\r\nCâu 2  ";
        assertThat(TextNormalizer.normalize(input)).isEqualTo("Câu 1:\n\ta = 2\nCâu 2");
    }

    @Test
    void blankBecomesNull() {
        assertThat(TextNormalizer.normalizeOrNull(" \n\t ")).isNull();
        assertThat(TextNormalizer.normalizeOrNull(null)).isNull();
    }
}
