package com.answerscripts.exam;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(RollCallSettings.class)
class RollCallConfiguration {}
