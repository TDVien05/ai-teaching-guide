package com.aistudyguide.controller.classroom;

import com.aistudyguide.dto.request.ChangeClassPasswordRequest;
import com.aistudyguide.dto.request.CreateClassRequest;
import com.aistudyguide.dto.request.RenameClassRequest;
import com.aistudyguide.dto.response.ClassMemberResponse;
import com.aistudyguide.dto.response.TeacherClassResponse;
import com.aistudyguide.security.AppUserPrincipal;
import com.aistudyguide.services.classroom.TeacherClassService;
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
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/teacher/classes")
public class TeacherClassController {

    private final TeacherClassService classes;

    public TeacherClassController(TeacherClassService classes) {
        this.classes = classes;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TeacherClassResponse create(@AuthenticationPrincipal AppUserPrincipal principal,
                                       @Valid @RequestBody CreateClassRequest request) {
        return classes.create(principal.getId(), request);
    }

    @GetMapping
    public List<TeacherClassResponse> list(@AuthenticationPrincipal AppUserPrincipal principal) {
        return classes.list(principal.getId());
    }

    @GetMapping("/{id}/members")
    public List<ClassMemberResponse> members(@AuthenticationPrincipal AppUserPrincipal principal,
                                             @PathVariable UUID id) {
        return classes.members(principal.getId(), id);
    }

    @PutMapping("/{id}/name")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void rename(@AuthenticationPrincipal AppUserPrincipal principal, @PathVariable UUID id,
                       @Valid @RequestBody RenameClassRequest request) {
        classes.rename(principal.getId(), id, request.name());
    }

    @PutMapping("/{id}/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changePassword(@AuthenticationPrincipal AppUserPrincipal principal, @PathVariable UUID id,
                               @Valid @RequestBody ChangeClassPasswordRequest request) {
        classes.changePassword(principal.getId(), id, request.joinPassword());
    }

    @DeleteMapping("/{id}/members/{memberId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeMember(@AuthenticationPrincipal AppUserPrincipal principal, @PathVariable UUID id,
                             @PathVariable UUID memberId) {
        classes.removeMember(principal.getId(), id, memberId);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal AppUserPrincipal principal, @PathVariable UUID id) {
        classes.delete(principal.getId(), id);
    }
}
