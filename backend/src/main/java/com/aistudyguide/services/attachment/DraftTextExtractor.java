package com.aistudyguide.services.attachment;

import com.aistudyguide.common.exception.ApiException;
import com.aistudyguide.common.lib.TextNormalizer;
import com.aistudyguide.dto.response.DraftTextResponse;
import com.aistudyguide.entity.attachment.AttachmentPage.Kind;
import com.aistudyguide.services.llm.LlmException;
import com.aistudyguide.services.llm.ModelCapabilities;
import com.aistudyguide.services.llm.OpenRouterChatClient;
import com.aistudyguide.services.storage.UploadProperties;
import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

/**
 * Turns a teacher's Word, PDF or image file into editable text, while the request waits. The file passes the intake
 * checks and is never stored. Images and scanned pages are transcribed by the vision model (counted against the
 * teacher's daily AI quota); unreadable parts are left out with a warning, never invented.
 */
@Service
public class DraftTextExtractor {

    private static final Logger log = LoggerFactory.getLogger(DraftTextExtractor.class);
    /** Stops starting new AI calls, so the answer arrives before the proxy gives up (120 s). */
    static final Duration VISION_BUDGET = Duration.ofSeconds(60);
    static final int MAX_TEXT_CHARS = 20_000;

    static final String MSG_NOT_CONFIGURED =
            "Tệp có phần dạng ảnh nhưng tính năng AI đọc ảnh chưa được cấu hình. Hãy gõ lại phần đó.";
    static final String MSG_UNREADABLE = "Không đọc được chữ ở trang %d. Hãy kiểm tra và gõ bổ sung.";
    static final String MSG_QUOTA = "Đã hết lượt AI hôm nay nên một số trang chưa được đọc.";
    static final String MSG_PROVIDER = "Dịch vụ AI đang gặp sự cố nên một số trang chưa được đọc.";
    static final String MSG_SLOW = "Xử lý quá lâu nên các trang từ trang %d chưa được đọc.";
    static final String MSG_FIGURES = "Trang %d có hình hoặc bảng, phần đó không được chép vào đề.";
    static final String MSG_INJECTION =
            "Tệp có đoạn chữ giống câu lệnh dành cho AI. Hãy kiểm tra lại nội dung trước khi giao.";
    static final String MSG_TRUNCATED = "Nội dung quá dài nên đã được cắt bớt.";

    private final FileIntake intake;
    private final VisionExtractor vision;
    private final OpenRouterChatClient chat;
    private final ModelCapabilities capabilities;
    private final UploadProperties uploads;

    public DraftTextExtractor(FileIntake intake, VisionExtractor vision, OpenRouterChatClient chat,
                              ModelCapabilities capabilities, UploadProperties uploads) {
        this.intake = intake;
        this.vision = vision;
        this.chat = chat;
        this.capabilities = capabilities;
        this.uploads = uploads;
    }

    public DraftTextResponse extract(UUID teacherId, MultipartFile file) {
        FileIntake.Limits limits =
                new FileIntake.Limits(uploads.maxFileBytes(), uploads.maxFileMb(), uploads.maxPdfPages());
        byte[] content = intake.read(file, limits);
        List<String> warnings = new ArrayList<>();
        String text;
        if (DocxText.looksLikeZip(content)) {
            text = intake.docxText(content);
        } else {
            FileTypeSniffer.DetectedType type = FileTypeSniffer.detect(content).orElse(null);
            intake.inspect(intake.scan(intake.detect(content, FileIntake.ANY_KIND)), limits.maxPdfPages());
            Reader reader = new Reader(teacherId, warnings);
            text = type != null && type.kind() == FileTypeSniffer.Kind.PDF
                    ? reader.pdf(content)
                    : reader.image(content, type == null ? null : type.mediaType());
        }
        String normalized = TextNormalizer.normalizeOrNull(text);
        text = normalized == null ? "" : normalized;
        if (text.length() > MAX_TEXT_CHARS) {
            text = text.substring(0, MAX_TEXT_CHARS);
            warnings.add(MSG_TRUNCATED);
        }
        if (InjectionHeuristics.looksLikeInstructions(text)) {
            warnings.add(MSG_INJECTION);
        }
        log.info("Draft text extracted: bytes={} textChars={} warnings={}", content.length, text.length(),
                warnings.size());
        return new DraftTextResponse(text, warnings);
    }

    /** State of one file: after a failure that would repeat, no further AI calls are made. */
    private final class Reader {
        private final UUID teacherId;
        private final List<String> warnings;
        private final long deadline = System.nanoTime() + VISION_BUDGET.toNanos();
        private String blocked;

        Reader(UUID teacherId, List<String> warnings) {
            this.teacherId = teacherId;
            this.warnings = warnings;
            if (!chat.isConfigured() || capabilities.supportsImageInput().filter(v -> !v).isPresent()) {
                blocked = MSG_NOT_CONFIGURED;
            }
        }

        String image(byte[] bytes, String mediaType) {
            try {
                ImagePreparer.PreparedImage image = ImagePreparer.prepareForVision(bytes, mediaType);
                return transcribe(image.bytes(), image.mediaType(), 1);
            } catch (ImagePreparer.InvalidImageException e) {
                throw corrupted();
            }
        }

        String pdf(byte[] bytes) {
            StringBuilder out = new StringBuilder();
            try (PdfInspector pdf = PdfInspector.open(bytes)) {
                for (int i = 0; i < pdf.pageCount(); i++) {
                    final int index = i;
                    PdfInspector.PageAnalysis page = pdf.analyze(i);
                    Kind kind = PageClassifier.classify(page, () -> pdf.inkRatio(index));
                    String text = switch (kind) {
                        case TEXT, MIXED -> page.text();
                        case SCANNED -> blocked != null ? transcribe(null, null, i + 1)
                                : transcribe(pdf.renderPng(i, AttachmentProcessor.RENDER_DPI,
                                        ImagePreparer.MAX_DIMENSION_FOR_VISION), "image/png", i + 1);
                        default -> "";
                    };
                    if (kind == Kind.MIXED) {
                        warnings.add(MSG_FIGURES.formatted(i + 1));
                    }
                    if (!text.isBlank()) {
                        out.append(text.strip()).append("\n\n");
                    }
                }
            } catch (PdfInspector.InvalidPdfException | IOException e) {
                throw corrupted();
            }
            return out.toString();
        }

        private String transcribe(byte[] image, String mediaType, int pageNo) {
            if (blocked == null && System.nanoTime() > deadline) {
                blocked = MSG_SLOW.formatted(pageNo);
            }
            if (blocked != null) {
                if (!warnings.contains(blocked)) {
                    warnings.add(blocked);
                }
                return "";
            }
            try {
                VisionExtractor.VisionResult result =
                        vision.extract(VisionExtractor.Mode.TRANSCRIBE, teacherId, null, image, mediaType);
                if (!result.readable() || result.text().isBlank()) {
                    warnings.add(MSG_UNREADABLE.formatted(pageNo));
                    return "";
                }
                return result.text();
            } catch (LlmException e) {
                log.warn("Draft page not read by vision: page={} kind={}", pageNo, e.getKind());
                switch (e.getKind()) {
                    case QUOTA_EXCEEDED -> blocked = MSG_QUOTA;
                    case AUTH_ERROR, INSUFFICIENT_CREDITS, MODEL_UNAVAILABLE, NOT_CONFIGURED -> blocked = MSG_PROVIDER;
                    default -> warnings.add(MSG_UNREADABLE.formatted(pageNo));
                }
                if (blocked != null) {
                    warnings.add(blocked);
                }
                return "";
            }
        }
    }

    private static ApiException corrupted() {
        return ApiException.badRequest("FILE_CORRUPTED", "Không mở được tệp này. Hãy thử tệp khác.");
    }
}
