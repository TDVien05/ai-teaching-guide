package com.aistudyguide.attachment;

import com.aistudyguide.attachment.AttachmentDtos.AttachmentView;
import com.aistudyguide.security.AppUserPrincipal;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Tệp đính kèm của bài. Không có endpoint tải file gốc về: file chỉ dùng nội bộ để trích xuất. */
@RestController
@RequestMapping("/api/v1/assignments/{assignmentId}/attachments")
public class AttachmentController {

    private final AttachmentService service;

    public AttachmentController(AttachmentService service) {
        this.service = service;
    }

    /** 202: tệp đã được nhận, việc đọc chữ/mô tả hình chạy nền. Theo dõi qua GET .../extraction. */
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<AttachmentView> upload(@AuthenticationPrincipal AppUserPrincipal principal,
                                                 @PathVariable UUID assignmentId,
                                                 @RequestPart("file") MultipartFile file) {
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(service.upload(principal.getId(), assignmentId, file));
    }

    @GetMapping
    public List<AttachmentView> list(@AuthenticationPrincipal AppUserPrincipal principal,
                                     @PathVariable UUID assignmentId) {
        return service.list(principal.getId(), assignmentId);
    }

    @DeleteMapping("/{attachmentId}")
    public ResponseEntity<Void> delete(@AuthenticationPrincipal AppUserPrincipal principal,
                                       @PathVariable UUID assignmentId, @PathVariable UUID attachmentId) {
        service.delete(principal.getId(), assignmentId, attachmentId);
        return ResponseEntity.noContent().build();
    }
}
