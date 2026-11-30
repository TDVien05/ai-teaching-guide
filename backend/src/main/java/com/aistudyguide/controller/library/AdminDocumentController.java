package com.aistudyguide.controller.library;

import com.aistudyguide.dto.response.LibraryDocumentResponse;
import com.aistudyguide.security.AppUserPrincipal;
import com.aistudyguide.services.library.LibraryDocumentService;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Admin document library (ROLE_ADMIN, see SecurityConfig). There is no endpoint to download originals. */
@RestController
@RequestMapping("/api/v1/admin/documents")
public class AdminDocumentController {

    private final LibraryDocumentService service;

    public AdminDocumentController(LibraryDocumentService service) {
        this.service = service;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    // 202: the file was received; it is checked and stored in the background. Progress is in the document list.
    @ResponseStatus(HttpStatus.ACCEPTED)
    public LibraryDocumentResponse upload(@AuthenticationPrincipal AppUserPrincipal principal,
                                          @RequestParam(required = false) String title,
                                          @RequestParam(required = false) Integer grade,
                                          @RequestPart("file") MultipartFile file) {
        return service.upload(principal.getId(), title, grade, file);
    }

    /** Starts or retries the knowledge graph of a stored document. */
    @PostMapping("/{documentId}/knowledge-graph")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public LibraryDocumentResponse buildGraph(@PathVariable UUID documentId) {
        return service.buildGraph(documentId);
    }

    @GetMapping
    public List<LibraryDocumentResponse> list() {
        return service.list();
    }

    @DeleteMapping("/{documentId}")
    public ResponseEntity<Void> delete(@PathVariable UUID documentId) {
        service.delete(documentId);
        return ResponseEntity.noContent().build();
    }
}
