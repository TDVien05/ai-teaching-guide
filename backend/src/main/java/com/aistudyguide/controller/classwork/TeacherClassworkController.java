package com.aistudyguide.controller.classwork;

import com.aistudyguide.dto.request.CreateClassworkRequest;
import com.aistudyguide.dto.response.ClassSubmissionResponse;
import com.aistudyguide.dto.response.DraftTextResponse;
import com.aistudyguide.dto.response.SubmissionStatusResponse;
import com.aistudyguide.dto.response.TeacherClassworkResponse;
import com.aistudyguide.security.AppUserPrincipal;
import com.aistudyguide.services.attachment.DraftTextExtractor;
import com.aistudyguide.services.classwork.TeacherClassworkService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/teacher")
public class TeacherClassworkController {

    private final TeacherClassworkService classwork;
    private final DraftTextExtractor extractor;

    public TeacherClassworkController(TeacherClassworkService classwork, DraftTextExtractor extractor) {
        this.classwork = classwork;
        this.extractor = extractor;
    }

    @PostMapping("/assignment-drafts/extract")
    public DraftTextResponse extract(@AuthenticationPrincipal AppUserPrincipal principal,
                                     @RequestPart("file") MultipartFile file) {
        return extractor.extract(principal.getId(), file);
    }

    @PostMapping("/classes/{classId}/assignments")
    @ResponseStatus(HttpStatus.CREATED)
    public TeacherClassworkResponse create(@AuthenticationPrincipal AppUserPrincipal principal,
                                           @PathVariable UUID classId,
                                           @Valid @RequestBody CreateClassworkRequest request) {
        return classwork.create(principal.getId(), classId, request);
    }

    @GetMapping("/classes/{classId}/assignments")
    public List<TeacherClassworkResponse> list(@AuthenticationPrincipal AppUserPrincipal principal,
                                               @PathVariable UUID classId) {
        return classwork.list(principal.getId(), classId);
    }

    @GetMapping("/classes/{classId}/assignments/{id}/submissions")
    public List<ClassSubmissionResponse> submissions(@AuthenticationPrincipal AppUserPrincipal principal,
                                                     @PathVariable UUID classId, @PathVariable UUID id) {
        return classwork.submissions(principal.getId(), classId, id);
    }

    /** Every current member with their submission status: who has and has not submitted. */
    @GetMapping("/classes/{classId}/assignments/{id}/status")
    public List<SubmissionStatusResponse> status(@AuthenticationPrincipal AppUserPrincipal principal,
                                                 @PathVariable UUID classId, @PathVariable UUID id) {
        return classwork.status(principal.getId(), classId, id);
    }

    @PutMapping("/classes/{classId}/assignments/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void update(@AuthenticationPrincipal AppUserPrincipal principal, @PathVariable UUID classId,
                       @PathVariable UUID id, @Valid @RequestBody CreateClassworkRequest request) {
        classwork.update(principal.getId(), classId, id, request);
    }

    @DeleteMapping("/classes/{classId}/assignments/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal AppUserPrincipal principal, @PathVariable UUID classId,
                       @PathVariable UUID id) {
        classwork.delete(principal.getId(), classId, id);
    }
}
