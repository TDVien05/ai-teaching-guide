package com.aistudyguide.services.attachment;

import com.aistudyguide.common.exception.ApiException;
import com.aistudyguide.services.storage.StorageCleanup;
import com.aistudyguide.services.storage.StorageService;
import java.io.IOException;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

/**
 * The only way an uploaded file reaches storage: size -> real file type (magic bytes) -> safety scan -> PDF or image
 * checks -> private storage. Storing needs a transaction; the stored file is removed if it rolls back.
 */
@Component
public class FileIntake {

    private static final Logger log = LoggerFactory.getLogger(FileIntake.class);

    public static final Set<FileTypeSniffer.Kind> ANY_KIND = EnumSet.allOf(FileTypeSniffer.Kind.class);

    public record Limits(long maxBytes, int maxMb, int maxPdfPages) {
    }

    public record StoredFile(String storageKey, String mediaType, long sizeBytes, int pageCount) {
    }

    private final StorageService storage;
    private final StorageCleanup cleanup;
    private final MalwareScanner scanner;

    public FileIntake(StorageService storage, StorageCleanup cleanup, MalwareScanner scanner) {
        this.storage = storage;
        this.cleanup = cleanup;
        this.scanner = scanner;
    }

    /** Runs every stage at once. */
    public StoredFile accept(MultipartFile file, Limits limits, Set<FileTypeSniffer.Kind> allowed) {
        return store(inspect(scan(detect(read(file, limits), allowed)), limits.maxPdfPages()));
    }

    /** A file whose real type is known and allowed. */
    public static final class TypedFile {
        private final byte[] content;
        private final FileTypeSniffer.DetectedType type;

        private TypedFile(byte[] content, FileTypeSniffer.DetectedType type) {
            this.content = content;
            this.type = type;
        }
    }

    /** A file that passed the safety scan. */
    public static final class ScannedFile {
        private final TypedFile file;

        private ScannedFile(TypedFile file) {
            this.file = file;
        }
    }

    /** A file that passed every check and may be stored. */
    public static final class CheckedFile {
        private final TypedFile file;
        private final int pageCount;

        private CheckedFile(TypedFile file, int pageCount) {
            this.file = file;
            this.pageCount = pageCount;
        }
    }

    public byte[] read(MultipartFile file, Limits limits) {
        if (file == null || file.isEmpty()) {
            throw ApiException.badRequest("EMPTY_FILE", "Tệp rỗng. Em hãy chọn tệp khác nhé.");
        }
        if (file.getSize() > limits.maxBytes()) {
            throw new ApiException(HttpStatus.PAYLOAD_TOO_LARGE, "PAYLOAD_TOO_LARGE",
                    "Tệp quá lớn (tối đa " + limits.maxMb() + " MB). Em hãy chọn tệp nhỏ hơn nhé.");
        }
        try {
            return file.getBytes();
        } catch (IOException e) {
            throw ApiException.badRequest("UPLOAD_FAILED", "Tải tệp chưa thành công. Em thử lại nhé.");
        }
    }

    public TypedFile detect(byte[] content, Set<FileTypeSniffer.Kind> allowed) {
        FileTypeSniffer.DetectedType type = FileTypeSniffer.detect(content)
                .filter(t -> allowed.contains(t.kind()))
                .orElseThrow(() -> {
                    log.info("File rejected: code=UNSUPPORTED_FILE_TYPE bytes={}", content.length);
                    return new ApiException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "UNSUPPORTED_FILE_TYPE",
                            allowed.contains(FileTypeSniffer.Kind.IMAGE)
                                    ? "Chỉ hỗ trợ ảnh JPG, PNG, WEBP hoặc tệp PDF."
                                    : "Chỉ hỗ trợ tệp PDF.");
                });
        return new TypedFile(content, type);
    }

    public ScannedFile scan(TypedFile file) {
        MalwareScanner.Verdict verdict = scanner.scan(file.content, file.type);
        if (!verdict.clean()) {
            log.warn("File rejected by safety scan: reason={} mediaType={} bytes={}", verdict.reason(),
                    file.type.mediaType(), file.content.length);
            throw unprocessable("FILE_REJECTED",
                    "Tệp có thành phần không an toàn (ví dụ mã chạy tự động) nên không được tải lên.");
        }
        return new ScannedFile(file);
    }

    public CheckedFile inspect(ScannedFile scanned, int maxPdfPages) {
        TypedFile file = scanned.file;
        int pageCount;
        try {
            pageCount = file.type.kind() == FileTypeSniffer.Kind.PDF
                    ? checkPdf(file.content, maxPdfPages)
                    : checkImage(file.content);
        } catch (ApiException e) {
            log.info("File rejected: code={} mediaType={} bytes={}", e.getCode(), file.type.mediaType(),
                    file.content.length);
            throw e;
        }
        return new CheckedFile(file, pageCount);
    }

    /**
     * Word documents are only ever turned into text and never stored: safety scan, then {@link DocxText}. They are not
     * a {@link FileTypeSniffer.Kind}, so no upload that stores files accepts them.
     */
    public String docxText(byte[] content) {
        scan(new TypedFile(content, new FileTypeSniffer.DetectedType(
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document", null)));
        try {
            return DocxText.read(content);
        } catch (DocxText.InvalidDocxException e) {
            log.info("File rejected: code={} bytes={}", e.getCode(), content.length);
            throw switch (e.getCode()) {
                case "FILE_REJECTED" -> unprocessable("FILE_REJECTED",
                        "Tệp có thành phần không an toàn (ví dụ macro) hoặc quá lớn khi giải nén.");
                case "UNSUPPORTED_FILE_TYPE" -> new ApiException(HttpStatus.UNSUPPORTED_MEDIA_TYPE,
                        "UNSUPPORTED_FILE_TYPE", "Chỉ hỗ trợ tệp Word (.docx), PDF hoặc ảnh JPG, PNG, WEBP.");
                default -> unprocessable("FILE_CORRUPTED", "Không mở được tệp này. Hãy thử tệp khác.");
            };
        }
    }

    /** Must be called inside a transaction. */
    public StoredFile store(CheckedFile checked) {
        TypedFile file = checked.file;
        String key;
        try {
            key = storage.store(file.content);
        } catch (IOException e) {
            // The type tells a permission problem (AccessDeniedException) from other I/O failures; the message holds paths.
            log.error("File storage failed: {}", e.getClass().getSimpleName());
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "STORAGE_UNAVAILABLE",
                    "Hệ thống chưa lưu được tệp. Em thử lại sau ít phút nhé.");
        }
        // On rollback, delete the file just written so no orphan is left behind.
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status != STATUS_COMMITTED) {
                    cleanup.deleteNow(List.of(key));
                }
            }
        });
        log.info("File stored: mediaType={} bytes={} pages={}", file.type.mediaType(), file.content.length,
                checked.pageCount);
        return new StoredFile(key, file.type.mediaType(), file.content.length, checked.pageCount);
    }

    private static int checkPdf(byte[] bytes, int maxPages) {
        try (PdfInspector pdf = PdfInspector.open(bytes)) {
            if (pdf.hasActiveContent()) {
                throw unprocessable("FILE_REJECTED",
                        "Tệp có thành phần không an toàn (ví dụ mã chạy tự động) nên không được tải lên.");
            }
            int count = pdf.pageCount();
            if (count == 0) {
                throw unprocessable("FILE_CORRUPTED", "Không mở được tệp này. Em thử tệp khác nhé.");
            }
            if (count > maxPages) {
                throw unprocessable("PDF_TOO_MANY_PAGES",
                        "PDF có " + count + " trang, tối đa " + maxPages + " trang. Em hãy tách bớt nhé.");
            }
            return count;
        } catch (PdfInspector.InvalidPdfException e) {
            throw "PDF_ENCRYPTED".equals(e.getCode())
                    ? unprocessable("PDF_ENCRYPTED", "PDF đang đặt mật khẩu. Em hãy dùng bản không có mật khẩu nhé.")
                    : unprocessable("FILE_CORRUPTED", "Không mở được tệp này. Em thử tệp khác nhé.");
        } catch (IOException e) {
            throw unprocessable("FILE_CORRUPTED", "Không mở được tệp này. Em thử tệp khác nhé.");
        }
    }

    private static int checkImage(byte[] bytes) {
        try {
            ImagePreparer.validate(bytes);
            return 1;
        } catch (ImagePreparer.InvalidImageException e) {
            throw switch (e.getCode()) {
                case "IMAGE_TOO_LARGE" -> unprocessable("IMAGE_TOO_LARGE", "Ảnh có độ phân giải quá lớn. Em hãy chụp lại hoặc thu nhỏ ảnh nhé.");
                case "IMAGE_TOO_SMALL" -> unprocessable("IMAGE_TOO_SMALL", "Ảnh quá nhỏ để đọc được chữ.");
                default -> unprocessable("FILE_CORRUPTED", "Không mở được ảnh này. Em thử ảnh khác nhé.");
            };
        }
    }

    private static ApiException unprocessable(String code, String message) {
        return new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, code, message);
    }
}
