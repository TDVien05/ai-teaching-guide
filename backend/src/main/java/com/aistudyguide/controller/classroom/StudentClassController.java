package com.aistudyguide.controller.classroom;

import com.aistudyguide.dto.request.JoinClassRequest;
import com.aistudyguide.dto.response.JoinedClassResponse;
import com.aistudyguide.security.AppUserPrincipal;
import com.aistudyguide.services.classroom.StudentClassService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/classes")
public class StudentClassController {

    private final StudentClassService classes;

    public StudentClassController(StudentClassService classes) {
        this.classes = classes;
    }

    @PostMapping("/join")
    public JoinedClassResponse join(@AuthenticationPrincipal AppUserPrincipal principal,
                                    @Valid @RequestBody JoinClassRequest request) {
        return classes.join(principal.getId(), request);
    }

    @GetMapping
    public List<JoinedClassResponse> list(@AuthenticationPrincipal AppUserPrincipal principal) {
        return classes.list(principal.getId());
    }

    @DeleteMapping("/{id}/membership")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void leave(@AuthenticationPrincipal AppUserPrincipal principal, @PathVariable UUID id) {
        classes.leave(principal.getId(), id);
    }
}
