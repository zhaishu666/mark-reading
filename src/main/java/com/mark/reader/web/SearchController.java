package com.mark.reader.web;

import com.mark.reader.service.SemanticSearchService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/search")
public class SearchController {

    private final SemanticSearchService semanticSearchService;

    public SearchController(SemanticSearchService semanticSearchService) {
        this.semanticSearchService = semanticSearchService;
    }

    @GetMapping
    public List<SemanticSearchService.SearchHit> search(
            @RequestParam String q,
            @RequestParam(defaultValue = "5") int topK) {
        return semanticSearchService.search(q, topK);
    }
}
