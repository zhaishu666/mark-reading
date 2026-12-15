package com.mark.reader.web;

import com.mark.reader.service.SummaryService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/summaries")
public class SummaryController {

    private final SummaryService summaryService;

    public SummaryController(SummaryService summaryService) {
        this.summaryService = summaryService;
    }

    @PostMapping
    public SummaryResponse summarize(@RequestBody SummaryRequest request){
        return new SummaryResponse(summaryService.summarizeBook(request.bookId()));
    }

    public record SummaryRequest(long bookId) {}
    public record SummaryResponse(String summary) {}
}
