package com.aistudyguide.controller.retrieval;

import com.aistudyguide.common.exception.ApiException;
import com.aistudyguide.security.AppUserPrincipal;
import com.aistudyguide.services.retrieval.SearchService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/search")
public class SearchController {

    private final SearchService search;

    public SearchController(SearchService search) {
        this.search = search;
    }

    @GetMapping
    public SearchService.SearchResponse search(@AuthenticationPrincipal AppUserPrincipal principal,
                                               @RequestParam(defaultValue = "") String q,
                                               @RequestParam(defaultValue = "10") int limit) {
        if (q.length() > 200) {
            throw ApiException.badRequest("QUERY_TOO_LONG", "Từ khoá tối đa 200 ký tự.");
        }
        return search.search(principal.getId(), q, limit);
    }
}
