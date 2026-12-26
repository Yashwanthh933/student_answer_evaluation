package com.answerscripts.admin;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.model-credentials")
public record ModelCredentialProperties(String masterKey) {}
