package com.aistudyguide.attachment;

import com.aistudyguide.attachment.AttachmentPage.Kind;
import java.io.IOException;

/**
 * Phân loại trang PDF để quyết định có cần model vision hay không:
 * <ul>
 *   <li>{@code SCANNED}: (gần như) không có text layer nhưng có ảnh hoặc có "mực" (chữ đã chuyển thành nét vẽ)
 *       -> render cả trang, nhờ vision chép lại đề + mô tả hình.</li>
 *   <li>{@code MIXED}: có text layer và có hình đáng kể (ảnh nhúng chiếm ≥ 4% trang, hoặc nhiều nét vẽ vector
 *       như hình học/đồ thị) -> giữ text layer, nhờ vision chỉ mô tả hình/sơ đồ/bảng.</li>
 *   <li>{@code TEXT}: chỉ có chữ -> dùng text layer, không gọi AI.</li>
 *   <li>{@code EMPTY}: trang trắng.</li>
 * </ul>
 */
public final class PageClassifier {

    static final int MIN_TEXT_CHARS = 25;
    static final double MIN_FIGURE_IMAGE_COVERAGE = 0.04;
    static final int MIN_FIGURE_CURVES = 4;
    static final int MIN_FIGURE_LINES = 12;
    static final double MIN_INK_RATIO = 0.003;

    @FunctionalInterface
    public interface InkProbe {
        double inkRatio() throws IOException;
    }

    private PageClassifier() {
    }

    public static Kind classify(PdfInspector.PageAnalysis page, InkProbe ink) throws IOException {
        if (page.nonWhitespaceChars() < MIN_TEXT_CHARS) {
            if (page.imageCount() > 0) {
                return Kind.SCANNED;
            }
            // Không ảnh, không chữ: trang trắng, hoặc chữ đã bị chuyển thành nét vẽ.
            return ink.inkRatio() >= MIN_INK_RATIO ? Kind.SCANNED : Kind.EMPTY;
        }
        boolean hasImageFigure = page.imageCount() > 0 && page.imageCoverage() >= MIN_FIGURE_IMAGE_COVERAGE;
        boolean hasVectorFigure = page.curveOps() >= MIN_FIGURE_CURVES || page.lineOps() >= MIN_FIGURE_LINES;
        return hasImageFigure || hasVectorFigure ? Kind.MIXED : Kind.TEXT;
    }
}
