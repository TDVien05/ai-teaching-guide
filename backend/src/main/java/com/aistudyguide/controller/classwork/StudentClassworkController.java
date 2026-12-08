package com.aistudyguide.controller.classwork;

import com.aistudyguide.dto.request.SubmitClassworkRequest;
import com.aistudyguide.dto.response.StudentClassworkItem;
import com.aistudyguide.dto.response.StudentClassworkResponse;
import com.aistudyguide.security.AppUserPrincipal;
import com.aistudyguide.services.classwork.StudentClassworkService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/classwork")
public class StudentClassworkController {

    private final StudentClassworkService classwork;

    public StudentClassworkController(StudentClassworkService classwork) {
        this.classwork = classwork;
    }

    @GetMapping
    public List<StudentClassworkItem> list(@AuthenticationPrincipal AppUserPrincipal principal) {
        return classwork.list(principal.getId());
    }

    @GetMapping("/{id}")
    public StudentClassworkResponse get(@AuthenticationPrincipal AppUserPrincipal principal, @PathVariable UUID id) {
        return classwork.get(principal.getId(), id);
    }

    @PutMapping("/{id}/submission")
    public StudentClassworkResponse submit(@AuthenticationPrincipal AppUserPrincipal principal, @PathVariable UUID id,
                                           @Valid @RequestBody SubmitClassworkRequest request) {
        return classwork.submit(principal.getId(), id, request.content());
    }
}
