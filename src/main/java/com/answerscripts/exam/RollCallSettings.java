package com.answerscripts.exam;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties("app.roll-call")
public record RollCallSettings(@DefaultValue("50") int pageSize) {

    private static final int MAXIMUM_PAGE_SIZE = 100;

    public RollCallSettings {
        if (pageSize < 1 || pageSize > MAXIMUM_PAGE_SIZE) {
            throw new IllegalArgumentException("Roll-call page size must be between 1 and "
                    + MAXIMUM_PAGE_SIZE + ".");
        }
    }
}
