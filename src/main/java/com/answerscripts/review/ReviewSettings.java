package com.answerscripts.review;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties("app.review")
public record ReviewSettings(@DefaultValue("50") int pageSize) {

    private static final int MAXIMUM_PAGE_SIZE = 100;

    public ReviewSettings {
        if (pageSize < 1 || pageSize > MAXIMUM_PAGE_SIZE) {
            throw new IllegalArgumentException("Review page size must be between 1 and " + MAXIMUM_PAGE_SIZE + ".");
        }
    }
}
