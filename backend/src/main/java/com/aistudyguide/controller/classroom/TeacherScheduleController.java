package com.aistudyguide.controller.classroom;

import com.aistudyguide.dto.request.ScheduleRequest;
import com.aistudyguide.dto.response.ScheduleResponse;
import com.aistudyguide.security.AppUserPrincipal;
import com.aistudyguide.services.classroom.TeacherScheduleService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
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
@RequestMapping("/api/v1/teacher")
public class TeacherScheduleController {

    private final TeacherScheduleService schedules;

    public TeacherScheduleController(TeacherScheduleService schedules) {
        this.schedules = schedules;
    }

    @GetMapping("/classes/{classId}/schedule")
    public List<ScheduleResponse> list(@AuthenticationPrincipal AppUserPrincipal principal, @PathVariable UUID classId) {
        return schedules.list(principal.getId(), classId);
    }

    @PostMapping("/classes/{classId}/schedule")
    @ResponseStatus(HttpStatus.CREATED)
    public ScheduleResponse create(@AuthenticationPrincipal AppUserPrincipal principal, @PathVariable UUID classId,
                                   @Valid @RequestBody ScheduleRequest request) {
        return schedules.create(principal.getId(), classId, request);
    }

    @PutMapping("/classes/{classId}/schedule/{id}")
    public ScheduleResponse update(@AuthenticationPrincipal AppUserPrincipal principal, @PathVariable UUID classId,
                                   @PathVariable UUID id, @Valid @RequestBody ScheduleRequest request) {
        return schedules.update(principal.getId(), classId, id, request);
    }

    @DeleteMapping("/classes/{classId}/schedule/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal AppUserPrincipal principal, @PathVariable UUID classId, @PathVariable UUID id) {
        schedules.delete(principal.getId(), classId, id);
    }

    /** Creates the Google events that are missing. {@code failed} is how many sessions are still not synced. */
    @PostMapping("/schedule/sync")
    public Map<String, Integer> sync(@AuthenticationPrincipal AppUserPrincipal principal) {
        return Map.of("failed", schedules.syncAll(principal.getId()));
    }
}
