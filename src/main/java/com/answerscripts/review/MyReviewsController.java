package com.answerscripts.review;

import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/my-reviews")
public class MyReviewsController {

    private final ReviewAssignmentService service;

    public MyReviewsController(ReviewAssignmentService service) {
        this.service = service;
    }

    @GetMapping
    ReviewAssignmentService.ReviewPage<ReviewAssignmentService.MyReviewItem> list(
            Authentication authentication, @RequestParam(defaultValue = "0") int page) {
        return service.myReviews(authentication.getName(), page);
    }
}
